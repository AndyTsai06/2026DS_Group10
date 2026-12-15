package com.example.boogle.controller;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClientException;

import com.example.boogle.command.Facade;
import com.example.boogle.command.SearchKeywordCommand;
import com.example.boogle.model.Keyword;
import com.example.boogle.model.Node;
import com.example.boogle.model.Tier;
import com.example.boogle.ranking.LcsSuggester;

@RestController
@RequestMapping("/api")
public class SearchController {

    private static final Logger log = LoggerFactory.getLogger(SearchController.class);
    private static final int SNIPPET_MAX = 280;

    private final Facade facade;
    private final LcsSuggester lcsSuggester = new LcsSuggester();

    /** 是否在 Compass JP 排名中隱藏沒有日本證據的結果（Tier 4）。 */
    @Value("${compass.japanOnly:true}")
    private boolean japanOnly;

    public SearchController(Facade facade) {
        this.facade = facade;
    }

    /**
     * GET /api/search?query=登山步道
     * results     ：Compass JP 重新排名後的結果（含官方權威與 WebTree 子網頁加權）
     * original    ：原始搜尋（只用使用者輸入的原詞）的順序，供前端對照
     * suggestions ：HW10 LCS 演算法算出的相關／相似日本自然景點推薦詞
     */
    @GetMapping("/search")
    public ResponseEntity<Map<String, Object>> search(@RequestParam String query) {

        String q = query == null ? "" : query.trim();
        if (q.isEmpty()) {
            return error(HttpStatus.BAD_REQUEST, "請輸入搜尋關鍵字。");
        }

        long start = System.currentTimeMillis();
        try {
            List<Node> pool = facade.execute(SearchKeywordCommand.SIGNAL, q);

            // 原始搜尋的順序（必須在調整 rank 之前取出，內容不受影響）
            List<Node> original = new ArrayList<>();
            for (Node node : pool) {
                if (node.getOriginalRank() > 0) {
                    original.add(node);
                }
            }
            original.sort(Comparator.comparingInt(Node::getOriginalRank));

            List<Node> shown = applyJapanFilter(pool);

            int newCount = 0;
            for (Node node : shown) {
                if (node.getOriginalRank() == 0) {
                    newCount++;
                }
            }

            List<String> suggestions = lcsSuggester.suggest(q, 4);

            Map<String, Object> body = new LinkedHashMap<>();
            body.put("success", true);
            body.put("query", q);
            body.put("total", shown.size());
            body.put("originalTotal", original.size());
            body.put("newCount", newCount);
            body.put("elapsedMs", System.currentTimeMillis() - start);
            body.put("suggestions", suggestions);
            body.put("results", toJsonList(shown));
            body.put("original", toJsonList(original));
            return ResponseEntity.ok(body);

        } catch (IllegalStateException e) {
            // 設定問題（沒有 API Key 等），訊息可以直接給開發者看
            log.warn("Search config error: {}", e.getMessage());
            return error(HttpStatus.SERVICE_UNAVAILABLE, e.getMessage());

        } catch (RestClientException e) {
            log.error("Tavily request failed", e);
            return error(HttpStatus.BAD_GATEWAY, "搜尋服務暫時無法使用，請稍後再試。");

        } catch (RuntimeException e) {
            log.error("Unexpected search error", e);
            return error(HttpStatus.INTERNAL_SERVER_ERROR, "搜尋時發生未預期的錯誤。");
        }
    }

    /**
     * 隱藏 Tier 4 並重新編號。被隱藏的結果 rank 設為 0（前端會顯示「已過濾」）。
     * 如果全部都是 Tier 4，就不過濾，避免畫面一片空白。
     */
    private List<Node> applyJapanFilter(List<Node> pool) {
        if (!japanOnly) {
            return pool;
        }
        List<Node> kept = new ArrayList<>();
        for (Node node : pool) {
            if (node.getTier() != Tier.TIER_4) {
                kept.add(node);
            }
        }
        if (kept.isEmpty()) {
            return pool;
        }
        for (Node node : pool) {
            node.setRank(0);
        }
        for (int i = 0; i < kept.size(); i++) {
            kept.get(i).setRank(i + 1);
        }
        return kept;
    }

    private List<Map<String, Object>> toJsonList(List<Node> nodes) {
        List<Map<String, Object>> list = new ArrayList<>();
        for (Node node : nodes) {
            list.add(toJson(node));
        }
        return list;
    }

    private Map<String, Object> toJson(Node node) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("rank", node.getRank());                  // Compass JP 名次；0 = 已被過濾
        m.put("originalRank", node.getOriginalRank());  // 原始搜尋名次；0 = 原始搜尋沒有出現
        m.put("tier", node.getTier().getLevel());
        m.put("tierLabel", node.getTier().getLabel());
        m.put("score", node.getScore());
        m.put("ownScore", node.getOwnScore());
        m.put("subpageScore", node.getSubpageScore());
        m.put("official", node.isOfficial());
        m.put("title", node.getTitle());
        m.put("url", node.getUrl());
        m.put("snippet", truncate(node.getSnippet()));

        List<Map<String, Object>> keywords = new ArrayList<>();
        for (Keyword k : node.getKeywords()) {
            Map<String, Object> km = new LinkedHashMap<>();
            km.put("name", k.getName());
            km.put("category", k.getCategory().name().toLowerCase());
            km.put("count", k.getCount());
            km.put("score", k.getScore());
            keywords.add(km);
        }
        m.put("keywords", keywords);

        List<Map<String, Object>> subpages = new ArrayList<>();
        for (Node child : node.getChildren()) {
            Map<String, Object> cm = new LinkedHashMap<>();
            cm.put("title", child.getTitle());
            cm.put("url", child.getUrl());
            cm.put("score", child.getScore());
            subpages.add(cm);
        }
        m.put("subpageCount", subpages.size());
        m.put("subpages", subpages);
        return m;
    }

    private String truncate(String s) {
        return s.length() <= SNIPPET_MAX ? s : s.substring(0, SNIPPET_MAX) + "…";
    }

    private ResponseEntity<Map<String, Object>> error(HttpStatus status, String message) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("success", false);
        body.put("message", message);
        body.put("suggestions", List.of());
        body.put("results", List.of());
        body.put("original", List.of());
        return ResponseEntity.status(status).body(body);
    }
}
