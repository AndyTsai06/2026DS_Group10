package com.example.boogle.ranking;

import java.net.URI;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.example.boogle.model.Keyword;
import com.example.boogle.model.KeywordCategory;
import com.example.boogle.model.Node;
import com.example.boogle.model.Tier;
import com.example.boogle.ranking.KeywordDictionary.Term;

/**
 * 負責分析每個網頁與搜尋詞的相關程度：
 *   1. 找出命中的關鍵字（使用者搜尋詞 + 日本地名 + 核心自然證據 + 輔助旅遊 + 官方權威 + 扣分詞）
 *   2. 主客體消歧：避免台灣旅遊部落格介紹日本景點時被「台灣」誤扣分
 *   3. OFF_TOPIC 僅檢視標題與摘要，避免旅遊網站內文側欄的「機票／歷史／免稅店」誤殺自然攻略
 *   4. 百科／問答／電商網站降權且不得進入 Tier 1
 *   5. 以「權重 × 出現次數」計算分數並分 Tier 1 ~ Tier 4，支援子網頁加權後重新排序
 */
public class Ranker {

    /** 標題、摘要出現一次，分別算 3 次、2 次；內文最多算 5 次。 */
    private static final int TITLE_MULTIPLIER = 3;
    private static final int SNIPPET_MULTIPLIER = 2;
    private static final int BODY_CAP = 5;
    /** 單一關鍵字的有效次數上限，避免關鍵字堆砌。 */
    private static final int COUNT_CAP = 10;
    /** 扣分總額達到這個值，視為「明顯離題」。 */
    private static final double HEAVY_PENALTY = 6.0;
    /**
     * 「有明確證據」的門檻：標題或摘要有出現，或內文出現次數夠多。
     * 只在內文零星出現一兩次（例如 YouTube 側邊欄的推薦影片），不算證據。
     */
    private static final int JAPAN_BODY_MIN = 6;
    private static final int NATURE_BODY_MIN = 5;
    private static final int TOURISM_BODY_MIN = 4;
    /** 影音與非景點導覽網站（百科／問答／電商）的輕微扣分（次數 × 權重 = -4）。 */
    private static final int SITE_PENALTY_COUNT = 2;
    private static final double SITE_PENALTY_WEIGHT = -2.0;

    /** 每個分類的總分上限（QUERY 不設上限）。 */
    private static final Map<KeywordCategory, Double> CATEGORY_CAP = new EnumMap<>(Map.of(
            KeywordCategory.JAPAN, 15.0,
            KeywordCategory.THEME, 14.0,
            KeywordCategory.AUTHORITY, 4.0,
            KeywordCategory.NEGATIVE, -12.0));

    /** 對一組搜尋結果評分並排序，回傳排序後的新 List。 */
    public List<Node> rank(List<Node> nodes, String query) {
        List<String> tokens = tokenize(query);
        String queryLower = query == null ? "" : query.toLowerCase(Locale.ROOT);

        for (Node node : nodes) {
            analyze(node, tokens, queryLower);
        }

        return sortAndAssignRanks(nodes);
    }

    /** 對單一父節點底下的所有子節點（含多層）進行評分，供 Tree.computeSubpageScores() 累加使用。 */
    public void analyzeChildren(Node root, String query) {
        List<String> tokens = tokenize(query);
        String queryLower = query == null ? "" : query.toLowerCase(Locale.ROOT);
        analyzeChildrenRecursive(root, tokens, queryLower);
    }

    private void analyzeChildrenRecursive(Node parent, List<String> tokens, String queryLower) {
        for (Node child : parent.getChildren()) {
            analyze(child, tokens, queryLower);
            analyzeChildrenRecursive(child, tokens, queryLower);
        }
    }

    /** 依 Tier → 總分 → 原始名次排序，並重新編號 rank（從 1 開始）。 */
    public List<Node> sortAndAssignRanks(List<Node> nodes) {
        List<Node> sorted = new ArrayList<>(nodes);
        sorted.sort(Comparator
                .comparing((Node n) -> n.getTier().getLevel())
                .thenComparing(Comparator.comparingDouble(Node::getScore).reversed())
                .thenComparingInt(Node::getOriginalRank));

        for (int i = 0; i < sorted.size(); i++) {
            sorted.get(i).setRank(i + 1);
        }
        return sorted;
    }

    /** 分析單一網頁：建立 Keyword 清單、計算自身分數、決定 Tier。 */
    private void analyze(Node node, List<String> tokens, String queryLower) {
        String title = lower(node.getTitle());
        String snippet = lower(node.getSnippet());
        String body = lower(node.getContent());
        String header = title + " " + snippet;

        List<Keyword> keywords = new ArrayList<>();
        int matchedQueryTokens = 0;

        // 1. 使用者搜尋詞
        for (String token : tokens) {
            List<String> variants = new ArrayList<>();
            variants.add(token);
            variants.addAll(KeywordDictionary.QUERY_ALIASES.getOrDefault(token, List.of()));
            int count = effectiveCount(variants, title, snippet, body);
            if (count > 0) {
                matchedQueryTokens++;
                keywords.add(new Keyword(token, KeywordCategory.QUERY, KeywordDictionary.QUERY_WEIGHT, count));
            }
        }

        // 先判斷標題／摘要是否已明確指向日本，供後續「其他國家」主客體消歧使用
        boolean japanInHeader = hasStrongEvidence(KeywordDictionary.JAPAN, header, "", Integer.MAX_VALUE);
        boolean exemptedOffTopic = hasExemptedOffTopicQuery(queryLower);

        // 2. 固定背景關鍵字（日本、核心自然景觀、輔助旅遊）
        addDictionaryKeywords(keywords, KeywordDictionary.JAPAN, queryLower, title, snippet, body, false, false);
        addDictionaryKeywords(keywords, KeywordDictionary.NATURE, queryLower, title, snippet, body, false, false);
        addDictionaryKeywords(keywords, KeywordDictionary.TOURISM, queryLower, title, snippet, body, false, false);

        // 3. 扣分關鍵字：
        //    - OTHER_PLACES：有主客體消歧，避免台灣部落格寫日本攻略被誤扣
        //    - OFF_TOPIC：只檢視標題與摘要（headerOnly = true），避免 20,000 字內文側欄的「機票／歷史／免稅店」誤殺自然景點攻略
        addDictionaryKeywords(keywords, KeywordDictionary.OTHER_PLACES, queryLower, title, snippet, body, japanInHeader, false);
        addDictionaryKeywords(keywords, KeywordDictionary.OFF_TOPIC, queryLower, title, snippet, body, false, true);

        // 4. 官方旅遊／政府自然網站權威度加分
        boolean official = isAuthoritySite(node.getUrl());
        node.setOfficial(official);
        if (official) {
            keywords.add(new Keyword("官方網站", KeywordCategory.AUTHORITY, KeywordDictionary.AUTHORITY_WEIGHT, 1));
        }

        // 5. 影音平台或百科／問答／電商平台降權
        boolean nonGuideSite = isNonGuideSite(node.getUrl());
        if (nonGuideSite) {
            keywords.add(new Keyword("百科/非導覽站", KeywordCategory.NEGATIVE, SITE_PENALTY_WEIGHT, SITE_PENALTY_COUNT));
        } else if (isVideoSite(node.getUrl())) {
            keywords.add(new Keyword("影音平台", KeywordCategory.NEGATIVE, SITE_PENALTY_WEIGHT, SITE_PENALTY_COUNT));
        }

        node.setKeywords(keywords);

        // 6. 判斷「明確證據」：區分核心自然證據（NATURE）與輔助旅遊證據（TOURISM）
        boolean hasNature = hasStrongEvidence(KeywordDictionary.NATURE, header, body, NATURE_BODY_MIN);
        boolean hasTourism = hasStrongEvidence(KeywordDictionary.TOURISM, header, body, TOURISM_BODY_MIN);
        boolean themeForTier1 = hasNature || (exemptedOffTopic && hasTourism);

        Evidence evidence = new Evidence(
                hasStrongEvidence(KeywordDictionary.JAPAN, header, body, JAPAN_BODY_MIN),
                japanInHeader,
                themeForTier1,
                hasTourism,
                queryInHeader(tokens, header),
                nonGuideSite);

        double coverage = tokens.isEmpty() ? 0 : (double) matchedQueryTokens / tokens.size();
        double ownScore = round1(calculateScore(keywords));
        node.setOwnScore(ownScore);
        node.setScore(round1(ownScore + node.getSubpageScore()));
        node.setTier(classifyTier(keywords, coverage, node.getScore(), evidence));
    }

    /** 各項「是否有明確證據」的結果。 */
    public record Evidence(
            boolean japan,
            boolean japanInHeader,
            boolean nature,
            boolean tourism,
            boolean queryInHeader,
            boolean nonGuideSite) {
        /** 相容舊版 4 參數建構子（供單元測試使用）。 */
        public Evidence(boolean japan, boolean japanInHeader, boolean theme, boolean queryInHeader) {
            this(japan, japanInHeader, theme, theme, queryInHeader, false);
        }
    }

    private boolean hasExemptedOffTopicQuery(String queryLower) {
        if (queryLower == null || queryLower.isBlank()) {
            return false;
        }
        for (Term term : KeywordDictionary.OFF_TOPIC) {
            if (queryMentions(queryLower, term)) {
                return true;
            }
        }
        return false;
    }

    private boolean hasStrongEvidence(List<Term> terms, String header, String body, int bodyMin) {
        int bodyTotal = 0;
        for (Term term : terms) {
            for (String variant : term.variants()) {
                if (header.contains(variant)) {
                    return true;
                }
                if (!body.isEmpty() && bodyMin < Integer.MAX_VALUE) {
                    bodyTotal += occurrences(body, variant);
                }
            }
        }
        return bodyTotal >= bodyMin;
    }

    private boolean queryInHeader(List<String> tokens, String header) {
        for (String token : tokens) {
            if (header.contains(token)) {
                return true;
            }
            for (String alias : KeywordDictionary.QUERY_ALIASES.getOrDefault(token, List.of())) {
                if (header.contains(alias)) {
                    return true;
                }
            }
        }
        return false;
    }

    public boolean isAuthoritySite(String url) {
        String host = extractHost(url);
        if (host.isEmpty()) {
            return false;
        }
        for (String domain : KeywordDictionary.AUTHORITY_HOSTS) {
            if (domain.startsWith(".")) {
                if (host.endsWith(domain)) {
                    return true;
                }
            } else if (host.equals(domain) || host.endsWith("." + domain)) {
                return true;
            }
        }
        return false;
    }

    public boolean isNonGuideSite(String url) {
        String host = extractHost(url);
        if (host.isEmpty()) {
            return false;
        }
        for (String domain : KeywordDictionary.NON_GUIDE_HOSTS) {
            if (host.equals(domain) || host.endsWith("." + domain)) {
                return true;
            }
        }
        return false;
    }

    private boolean isVideoSite(String url) {
        if (url == null) {
            return false;
        }
        String lower = url.toLowerCase(Locale.ROOT);
        for (String host : KeywordDictionary.VIDEO_HOSTS) {
            if (lower.contains(host)) {
                return true;
            }
        }
        return false;
    }

    private String extractHost(String url) {
        if (url == null || url.isBlank()) {
            return "";
        }
        try {
            String host = URI.create(url.trim()).getHost();
            return host == null ? "" : host.toLowerCase(Locale.ROOT);
        } catch (IllegalArgumentException e) {
            return "";
        }
    }

    private void addDictionaryKeywords(List<Keyword> out, List<Term> terms, String queryLower,
                                       String title, String snippet, String body,
                                       boolean relaxOtherPlace, boolean headerOnly) {
        for (Term term : terms) {
            // 使用者自己就是要搜這個詞（例如搜「滑雪場」），就不扣分
            if (term.category() == KeywordCategory.NEGATIVE && queryMentions(queryLower, term)) {
                continue;
            }
            // 主客體消歧：若標題或摘要已明確講日本，且其他國家詞（例如「台灣」）
            // 並未作為主標地名出現（僅出現在摘要／內文，或僅為「台灣旅客／從台灣出發」等讀者語境），就不誤扣分
            if (relaxOtherPlace && !isPrimaryPlaceInTitle(title, term)) {
                continue;
            }
            int count = effectiveCount(term.variants(), title, snippet, headerOnly ? "" : body);
            if (count > 0) {
                out.add(new Keyword(term.name(), term.category(), term.weight(), count));
            }
        }
    }

    /**
     * 判斷某個其他國家詞條是否真的作為「主標地名」出現在標題中。
     * 先去掉「台灣旅客 / 從台灣 / 台灣直飛」等出發地語境，再檢查標題是否仍命中該國家詞。
     */
    private boolean isPrimaryPlaceInTitle(String title, Term term) {
        String cleanedTitle = title;
        for (String phrase : KeywordDictionary.TRAVELER_ORIGIN_PHRASES) {
            cleanedTitle = cleanedTitle.replace(phrase.toLowerCase(Locale.ROOT), " ");
        }
        for (String variant : term.variants()) {
            if (cleanedTitle.contains(variant)) {
                return true;
            }
        }
        return false;
    }

    private boolean queryMentions(String queryLower, Term term) {
        for (String variant : term.variants()) {
            if (queryLower.contains(variant)) {
                return true;
            }
        }
        return false;
    }

    /** 總分 = 各分類分數相加（JAPAN、THEME、AUTHORITY、NEGATIVE 有上限）。 */
    public double calculateScore(List<Keyword> keywords) {
        Map<KeywordCategory, Double> sums = new EnumMap<>(KeywordCategory.class);
        for (Keyword k : keywords) {
            sums.merge(k.getCategory(), k.getScore(), Double::sum);
        }
        double total = 0;
        for (Map.Entry<KeywordCategory, Double> e : sums.entrySet()) {
            double value = e.getValue();
            Double cap = CATEGORY_CAP.get(e.getKey());
            if (cap != null) {
                value = cap >= 0 ? Math.min(value, cap) : Math.max(value, cap);
            }
            total += value;
        }
        return total;
    }

    /**
     * Tier 分類規則：
     *   明顯離題（扣分過多）→ 同時具備標題／摘要日本證據且具備自然證據才留 Tier 3，否則 Tier 4
     *   百科／問答／電商平台 → 最多 Tier 3（若無日本證據則 Tier 4），避免擠掉自然景點攻略
     *   符合全部搜尋詞 + 搜尋詞出現在標題／摘要 + 明確日本證據 + 核心自然證據 → Tier 1
     *   明確日本證據 + （自然／旅遊證據或符合搜尋詞）                           → Tier 2
     *   其他分數為正                                                          → Tier 3
     *   其餘                                                                  → Tier 4
     */
    public Tier classifyTier(List<Keyword> keywords, double queryCoverage, double score, Evidence evidence) {
        double penalty = 0;
        for (Keyword k : keywords) {
            if (k.getCategory() == KeywordCategory.NEGATIVE) {
                penalty += Math.abs(k.getScore());
            }
        }

        if (penalty >= HEAVY_PENALTY) {
            // 明顯離題時，必須同時在標題／摘要看得出是日本、且具備核心自然證據，才勉強保留在 Tier 3
            return (evidence.japanInHeader() && evidence.nature()) ? Tier.TIER_3 : Tier.TIER_4;
        }
        if (evidence.nonGuideSite()) {
            return (evidence.japanInHeader() && score > 0) ? Tier.TIER_3 : Tier.TIER_4;
        }
        if (queryCoverage >= 1.0 && evidence.queryInHeader() && evidence.japan() && evidence.nature()) {
            return Tier.TIER_1;
        }
        if (evidence.japan() && (evidence.nature() || evidence.tourism() || queryCoverage > 0)) {
            return Tier.TIER_2;
        }
        if (score > 0) {
            return Tier.TIER_3;
        }
        return Tier.TIER_4;
    }

    // ===== 工具方法 =====

    /** 把搜尋字串切成關鍵字：以空白或常見標點分隔。 */
    static List<String> tokenize(String query) {
        List<String> tokens = new ArrayList<>();
        if (query == null) {
            return tokens;
        }
        for (String part : query.toLowerCase(Locale.ROOT).split("[\\s,，、;；+]+")) {
            if (!part.isBlank() && !tokens.contains(part)) {
                tokens.add(part);
            }
        }
        return tokens;
    }

    /** 標題 ×3、摘要 ×2、內文（最多 5 次）×1，再限制在上限內。 */
    private int effectiveCount(List<String> variants, String title, String snippet, String body) {
        int t = 0;
        int s = 0;
        int b = 0;
        for (String v : variants) {
            t += occurrences(title, v);
            s += occurrences(snippet, v);
            if (!body.isEmpty()) {
                b += occurrences(body, v);
            }
        }
        int effective = t * TITLE_MULTIPLIER + s * SNIPPET_MULTIPLIER + Math.min(b, BODY_CAP);
        return Math.min(effective, COUNT_CAP);
    }

    private int occurrences(String text, String word) {
        if (text.isEmpty() || word.isEmpty()) {
            return 0;
        }
        int count = 0;
        int from = 0;
        while ((from = text.indexOf(word, from)) != -1) {
            count++;
            from += word.length();
        }
        return count;
    }

    private String lower(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT);
    }

    private double round1(double v) {
        return Math.round(v * 10.0) / 10.0;
    }
}
