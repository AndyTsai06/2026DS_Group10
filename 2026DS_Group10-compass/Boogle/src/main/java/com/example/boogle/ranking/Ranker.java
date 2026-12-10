package com.example.boogle.ranking;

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
 *   1. 找出命中的關鍵字（使用者搜尋詞 + 固定背景關鍵字 + 扣分關鍵字）
 *   2. 以「權重 × 出現次數」計算分數
 *   3. 依規則分成 Tier 1 ~ Tier 4
 *   4. 先依 Tier、再依分數排序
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
    private static final int THEME_BODY_MIN = 4;
    /** 影音平台的輕微扣分（次數 × 權重 = -4，不會單獨達到明顯離題）。 */
    private static final int VIDEO_COUNT = 2;
    private static final double VIDEO_WEIGHT = -2.0;

    /** 每個分類的總分上限（QUERY 不設上限）。 */
    private static final Map<KeywordCategory, Double> CATEGORY_CAP = new EnumMap<>(Map.of(
            KeywordCategory.JAPAN, 15.0,
            KeywordCategory.THEME, 12.0,
            KeywordCategory.NEGATIVE, -12.0));

    /** 對一組搜尋結果評分並排序，回傳排序後的新 List。 */
    public List<Node> rank(List<Node> nodes, String query) {
        List<String> tokens = tokenize(query);
        String queryLower = query == null ? "" : query.toLowerCase(Locale.ROOT);

        for (Node node : nodes) {
            analyze(node, tokens, queryLower);
        }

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

    /** 分析單一網頁：建立 Keyword 清單、計算分數、決定 Tier。 */
    private void analyze(Node node, List<String> tokens, String queryLower) {
        String title = lower(node.getTitle());
        String snippet = lower(node.getSnippet());
        String body = lower(node.getContent());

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

        // 2. 固定背景關鍵字與扣分關鍵字
        addDictionaryKeywords(keywords, KeywordDictionary.JAPAN, queryLower, title, snippet, body);
        addDictionaryKeywords(keywords, KeywordDictionary.THEME, queryLower, title, snippet, body);
        addDictionaryKeywords(keywords, KeywordDictionary.OTHER_PLACES, queryLower, title, snippet, body);
        addDictionaryKeywords(keywords, KeywordDictionary.OFF_TOPIC, queryLower, title, snippet, body);

        // 3. 影音平台輕微扣分
        if (isVideoSite(node.getUrl())) {
            keywords.add(new Keyword("影音平台", KeywordCategory.NEGATIVE, VIDEO_WEIGHT, VIDEO_COUNT));
        }

        node.setKeywords(keywords);

        // 4. 判斷「明確證據」：標題／摘要有出現，或內文出現夠多次
        String header = title + " " + snippet;
        Evidence evidence = new Evidence(
                hasStrongEvidence(KeywordDictionary.JAPAN, header, body, JAPAN_BODY_MIN),
                hasStrongEvidence(KeywordDictionary.JAPAN, header, "", Integer.MAX_VALUE),
                hasStrongEvidence(KeywordDictionary.THEME, header, body, THEME_BODY_MIN),
                queryInHeader(tokens, header));

        double coverage = tokens.isEmpty() ? 0 : (double) matchedQueryTokens / tokens.size();
        node.setScore(round1(calculateScore(keywords)));
        node.setTier(classifyTier(keywords, coverage, node.getScore(), evidence));
    }

    /** 各項「是否有明確證據」的結果。 */
    public record Evidence(boolean japan, boolean japanInHeader, boolean theme, boolean queryInHeader) {
    }

    private boolean hasStrongEvidence(List<Term> terms, String header, String body, int bodyMin) {
        int bodyTotal = 0;
        for (Term term : terms) {
            for (String variant : term.variants()) {
                if (header.contains(variant)) {
                    return true;
                }
                bodyTotal += occurrences(body, variant);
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

    private void addDictionaryKeywords(List<Keyword> out, List<Term> terms, String queryLower,
                                       String title, String snippet, String body) {
        for (Term term : terms) {
            // 使用者自己就是要搜這個詞（例如搜「滑雪場」），就不扣分
            if (term.category() == KeywordCategory.NEGATIVE && queryMentions(queryLower, term)) {
                continue;
            }
            int count = effectiveCount(term.variants(), title, snippet, body);
            if (count > 0) {
                out.add(new Keyword(term.name(), term.category(), term.weight(), count));
            }
        }
    }

    private boolean queryMentions(String queryLower, Term term) {
        for (String variant : term.variants()) {
            if (queryLower.contains(variant)) {
                return true;
            }
        }
        return false;
    }

    /** 總分 = 各分類分數相加（JAPAN、THEME、NEGATIVE 有上限）。 */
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
     * Tier 分類規則（「明確證據」= 標題或摘要有出現，或內文出現夠多次）：
     *   明顯離題（扣分過多）→ 標題或摘要有日本證據最多 Tier 3，否則 Tier 4
     *   符合全部搜尋詞 + 搜尋詞出現在標題／摘要 + 明確日本證據 + 明確自然旅遊證據 → Tier 1
     *   明確日本證據 + （明確自然旅遊證據或有符合搜尋詞）                       → Tier 2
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
            // 明顯離題時，只有「標題或摘要」就看得出是日本，才保留在 Tier 3
            return evidence.japanInHeader() ? Tier.TIER_3 : Tier.TIER_4;
        }
        if (queryCoverage >= 1.0 && evidence.queryInHeader() && evidence.japan() && evidence.theme()) {
            return Tier.TIER_1;
        }
        if (evidence.japan() && (evidence.theme() || queryCoverage > 0)) {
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
            b += occurrences(body, v);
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