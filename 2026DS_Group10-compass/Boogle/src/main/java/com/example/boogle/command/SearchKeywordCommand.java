package com.example.boogle.command;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.example.boogle.model.Node;
import com.example.boogle.model.Tree;
import com.example.boogle.ranking.Ranker;
import com.example.boogle.service.SearchAgent;

/**
 * 實際執行「關鍵字搜尋」（雙重搜尋）：
 *   1. 用使用者輸入的原詞搜尋一次 → 「原始搜尋順序」（對照組）
 *   2. 再加上「日本 自然景點 旅遊」搜尋一次 → 額外的日本候選網頁
 *   3. 兩批結果合併（網址相同只留一筆），放進 Tree
 *   4. 交給 Ranker 分析並排名
 *
 * originalRank：在「原始搜尋」裡的名次；0 代表原始搜尋沒有出現（是第 2 次搜尋新找到的）。
 */
@Component
public class SearchKeywordCommand extends AbstractCommand {

    public static final String SIGNAL = "SEARCH_KEYWORD";

    private final SearchAgent searchAgent;
    private final Ranker ranker = new Ranker();

    /** true：做第 2 次（加上日本關鍵字）的搜尋；false：只做原詞搜尋。 */
    @Value("${compass.augmentQuery:true}")
    private boolean dualSearch;

    public SearchKeywordCommand(SearchAgent searchAgent) {
        this.searchAgent = searchAgent;
    }

    @Override
    public String getSignal() {
        return SIGNAL;
    }

    /** 回傳「合併後、已排名」的全部結果（不過濾）。 */
    @Override
    public List<Node> execute(String query) {
        List<Node> baseline = searchAgent.search(query, false);

        List<Node> pool = new ArrayList<>(baseline);
        if (dualSearch) {
            Set<String> seen = new HashSet<>();
            for (Node node : baseline) {
                seen.add(normalizeUrl(node.getUrl()));
            }
            for (Node node : searchAgent.search(query, true)) {
                if (seen.add(normalizeUrl(node.getUrl()))) {
                    // originalRank = 0：原始搜尋沒有出現
                    pool.add(new Node(node.getTitle(), node.getUrl(), node.getSnippet(), node.getContent(), 0));
                }
            }
        }

        Tree tree = new Tree();
        pool.forEach(tree::addNode);

        return ranker.rank(tree.toList(), query);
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