package com.example.boogle.service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import com.example.boogle.model.Node;

/**
 * 負責與外部搜尋 API（Tavily）溝通：
 * 把使用者的關鍵字轉成搜尋請求（支援中／英文自動切換補強詞），並把回傳的每筆網頁資料轉成 Node。
 */
@Service
public class SearchAgent {

    private static final String API_URL = "https://api.tavily.com/search";

    @Value("${tavily.enabled:false}")
    private boolean enabled;

    @Value("${tavily.apiKey:}")
    private String apiKey;

    @Value("${tavily.maxResults:15}")
    private int maxResults;

    private static final List<String> CJK_CONTEXT_WORDS = List.of("日本", "自然景點", "旅遊");
    private static final List<String> EN_CONTEXT_WORDS = List.of("Japan", "nature", "travel");

    private final RestTemplate restTemplate;
    private final HtmlHandler htmlHandler = new HtmlHandler();

    public SearchAgent() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(10));
        factory.setReadTimeout(Duration.ofSeconds(30));
        this.restTemplate = new RestTemplate(factory);
    }

    /**
     * 搜尋並回傳 Node 清單，順序即 Tavily 的原始順序（originalRank 從 1 開始）。
     *
     * @param augment true 時在搜尋詞後面補上對應語言的日本自然旅遊背景詞，false 時只搜使用者輸入的原詞
     * @throws IllegalStateException 設定錯誤（API 被停用或沒有 API Key）
     */
    public List<Node> search(String query, boolean augment) {

        if (!enabled) {
            throw new IllegalStateException("Tavily API 已被停用（tavily.enabled=false）。");
        }
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("尚未設定 TAVILY_API_KEY 環境變數（或 application-local.properties）。");
        }

        List<Node> nodes = new ArrayList<>();
        if (query == null || query.isBlank()) {
            return nodes;
        }

        String searchQuery = augment ? buildSearchQuery(query) : query.trim();

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(apiKey.trim());

        // include_raw_content：連同網頁內文一起回傳，供 Ranker 分析與子網頁連結擷取
        Map<String, Object> body = Map.of(
                "query", searchQuery,
                "max_results", maxResults,
                "search_depth", "basic",
                "include_raw_content", true);

        ResponseEntity<Map<String, Object>> response = restTemplate.exchange(
                API_URL,
                HttpMethod.POST,
                new HttpEntity<>(body, headers),
                new ParameterizedTypeReference<Map<String, Object>>() { });

        Map<String, Object> responseBody = response.getBody();
        if (responseBody == null || !(responseBody.get("results") instanceof List<?> items)) {
            return nodes;
        }

        int originalRank = 0;
        for (Object itemObject : items) {
            if (!(itemObject instanceof Map<?, ?> item)) {
                continue;
            }
            String title = asString(item.get("title"));
            String url = asString(item.get("url"));
            if (title.isBlank() || url.isBlank()) {
                continue;
            }
            String snippet = asString(item.get("content"));
            String rawContent = asString(item.get("raw_content"));

            // 略過 RSS / XML 訂閱檔，只保留一般網頁
            if (htmlHandler.isFeedOrXml(url, rawContent)) {
                continue;
            }
            String content = htmlHandler.extractText(rawContent);

            originalRank++;
            nodes.add(new Node(title, url, snippet, content, originalRank, rawContent));
        }
        return nodes;
    }

    /**
     * 送給 Tavily 的搜尋詞（支援多語言自動補強）：
     * - 含中日韓文字時：補上「日本 自然景點 旅遊」
     * - 純英文查詢時：補上「Japan nature travel」（例如 "Mount Fuji" → "Mount Fuji Japan nature travel"）
     * 注意：排名時仍然使用使用者原本輸入的詞。
     */
    public String buildSearchQuery(String query) {
        String trimmed = query == null ? "" : query.trim();
        String lower = trimmed.toLowerCase();
        List<String> contextWords = containsCjk(trimmed) ? CJK_CONTEXT_WORDS : EN_CONTEXT_WORDS;

        StringBuilder sb = new StringBuilder(trimmed);
        for (String word : contextWords) {
            if (!lower.contains(word.toLowerCase())) {
                sb.append(' ').append(word);
            }
        }
        return sb.toString();
    }

    static boolean containsCjk(String text) {
        for (int i = 0; i < text.length(); i++) {
            Character.UnicodeBlock block = Character.UnicodeBlock.of(text.charAt(i));
            if (block == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS
                    || block == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS_EXTENSION_A
                    || block == Character.UnicodeBlock.HIRAGANA
                    || block == Character.UnicodeBlock.KATAKANA) {
                return true;
            }
        }
        return false;
    }

    private String asString(Object o) {
        return o == null ? "" : o.toString();
    }
}
