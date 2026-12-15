package com.example.boogle.command;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.example.boogle.model.Node;
import com.example.boogle.model.Tier;
import com.example.boogle.model.Tree;
import com.example.boogle.ranking.Ranker;
import com.example.boogle.service.SearchAgent;
import com.example.boogle.service.SubpageCrawler;

/**
 * 實際執行「關鍵字搜尋」（並行雙重搜尋 + HW6 WebTree 子網頁計分）：
 *   1. 並行呼叫 Tavily：原詞搜尋（對照組）＋ 補強關鍵字搜尋（多語言自動切換）
 *   2. 用 HashSet + normalizeUrl 合併去重，建構 Tree
 *   3. 先對主網頁初評分，再針對 Top N 非 Tier 4 候選頁並行爬取子網頁
 *   4. 以 HW6 Postorder Traversal 累加子網頁加權分數並最終排序
 */
@Component
public class SearchKeywordCommand extends AbstractCommand {

    public static final String SIGNAL = "SEARCH_KEYWORD";

    private static final double SUBPAGE_WEIGHT = 0.25;
    private static final double SUBPAGE_SCORE_CAP = 8.0;

    private final SearchAgent searchAgent;
    private final SubpageCrawler subpageCrawler;
    private final Ranker ranker = new Ranker();

    /** true：並行做第 2 次（加上日本自然旅遊背景詞）的搜尋；false：只做原詞搜尋。 */
    @Value("${compass.augmentQuery:true}")
    private boolean dualSearch;

    /** true：針對 Top N 候選頁爬取同網域子網頁並用 Postorder Traversal 加權計分。 */
    @Value("${compass.crawlSubpages:true}")
    private boolean crawlSubpages;

    @Value("${compass.subpageTopN:5}")
    private int subpageTopN;

    @Value("${compass.subpageMaxPerNode:2}")
    private int subpageMaxPerNode;

    public SearchKeywordCommand(SearchAgent searchAgent, SubpageCrawler subpageCrawler) {
        this.searchAgent = searchAgent;
        this.subpageCrawler = subpageCrawler;
    }

    @Override
    public String getSignal() {
        return SIGNAL;
    }

    /** 回傳「合併後、含子網頁加權並已排名」的全部根節點結果（不過濾）。 */
    @Override
    public List<Node> execute(String query) {
        List<Node> baseline;
        List<Node> augmented = List.of();

        if (dualSearch) {
            CompletableFuture<List<Node>> baseFuture =
                    CompletableFuture.supplyAsync(() -> searchAgent.search(query, false));
            CompletableFuture<List<Node>> augFuture =
                    CompletableFuture.supplyAsync(() -> searchAgent.search(query, true));
            try {
                baseline = baseFuture.join();
                augmented = augFuture.join();
            } catch (CompletionException e) {
                if (e.getCause() instanceof RuntimeException re) {
                    throw re;
                }
                throw e;
            }
        } else {
            baseline = searchAgent.search(query, false);
        }

        List<Node> pool = new ArrayList<>(baseline);
        if (dualSearch) {
            Set<String> seen = new HashSet<>();
            for (Node node : baseline) {
                seen.add(normalizeUrl(node.getUrl()));
            }
            for (Node node : augmented) {
                if (seen.add(normalizeUrl(node.getUrl()))) {
                    // originalRank = 0：原始搜尋沒有出現
                    pool.add(new Node(
                            node.getTitle(),
                            node.getUrl(),
                            node.getSnippet(),
                            node.getContent(),
                            0,
                            node.getRawContent()));
                }
            }
        }

        Tree tree = new Tree();
        pool.forEach(tree::addNode);

        // 第一輪：先評分主網頁，挑出值得深入爬子網頁的 Top N 非 Tier 4 候選頁
        List<Node> initialRanked = ranker.rank(tree.getRootNodes(), query);

        if (crawlSubpages && subpageTopN > 0 && subpageMaxPerNode > 0) {
            List<Node> targets = new ArrayList<>();
            for (Node node : initialRanked) {
                if (node.getTier() != Tier.TIER_4) {
                    targets.add(node);
                    if (targets.size() >= subpageTopN) {
                        break;
                    }
                }
            }
            if (!targets.isEmpty()) {
                subpageCrawler.crawl(targets, subpageMaxPerNode);
                for (Node target : targets) {
                    ranker.analyzeChildren(target, query);
                }
                // HW6 Postorder Traversal：將子網頁分數加權累加回父節點
                tree.computeSubpageScores(SUBPAGE_WEIGHT, SUBPAGE_SCORE_CAP);
                return ranker.sortAndAssignRanks(tree.getRootNodes());
            }
        }

        return initialRanked;
    }

    /** 用來判斷兩個網址是不是同一頁：忽略大小寫、www、#片段、結尾斜線。 */
    private String normalizeUrl(String url) {
        String u = url.toLowerCase().trim();
        int hash = u.indexOf('#');
        if (hash >= 0) {
            u = u.substring(0, hash);
        }
        u = u.replace("://www.", "://");
        while (u.endsWith("/")) {
            u = u.substring(0, u.length() - 1);
        }
        return u;
    }
}
