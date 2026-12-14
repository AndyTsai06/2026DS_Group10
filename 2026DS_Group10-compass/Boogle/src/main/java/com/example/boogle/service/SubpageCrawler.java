package com.example.boogle.service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.example.boogle.model.Node;

/**
 * 輕量並行子網頁爬蟲（對應課程 HW6 WebTree）：
 * 從 Top 候選網頁的 rawContent 抽出同網域子連結，以短超時並行抓取並掛載為 Node.addChild(...)。
 * 任何單一網站失敗或逾時都會安全略過，絕不拖慢或中斷主搜尋流程。
 */
@Service
public class SubpageCrawler {

    private static final Logger log = LoggerFactory.getLogger(SubpageCrawler.class);
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(2);
    private static final Duration REQUEST_TIMEOUT = Duration.ofMillis(2500);
    private static final long OVERALL_TIMEOUT_MS = 3500;
    private static final int MAX_HTML_CHARS = 150_000;

    private final HttpClient httpClient;
    private final HtmlHandler htmlHandler = new HtmlHandler();

    public SubpageCrawler() {
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(CONNECT_TIMEOUT)
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
    }

    /**
     * 針對傳入的候選父節點，並行抓取每個父節點最多 maxPerNode 個同網域子網頁，並直接掛上父節點。
     */
    public void crawl(List<Node> roots, int maxPerNode) {
        if (roots == null || roots.isEmpty() || maxPerNode <= 0) {
            return;
        }

        List<CompletableFuture<Void>> tasks = new ArrayList<>();
        for (Node root : roots) {
            List<String> subLinks = htmlHandler.extractSameDomainLinks(root.getRawContent(), root.getUrl(), maxPerNode);
            for (String link : subLinks) {
                CompletableFuture<Void> task = CompletableFuture.runAsync(() -> {
                    Node child = fetchSubpage(link);
                    if (child != null) {
                        synchronized (root) {
                            root.addChild(child);
                        }
                    }
                });
                tasks.add(task);
            }
        }

        if (tasks.isEmpty()) {
            return;
        }

        try {
            CompletableFuture.allOf(tasks.toArray(new CompletableFuture[0]))
                    .orTimeout(OVERALL_TIMEOUT_MS, TimeUnit.MILLISECONDS)
                    .join();
        } catch (Exception e) {
            // 超過整體時限時直接沿用已經抓回來的子網頁，不影響使用者體驗
            log.debug("Subpage crawl reached timeout or partial completion: {}", e.getMessage());
        }
    }

    private Node fetchSubpage(String url) {
        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(REQUEST_TIMEOUT)
                    .header("User-Agent", "Mozilla/5.0 (compatible; CompassJP-Bot/1.0)")
                    .header("Accept", "text/html,application/xhtml+xml;q=0.9,*/*;q=0.1")
                    .GET()
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                return null;
            }
            String contentType = response.headers().firstValue("content-type").orElse("");
            if (!contentType.isEmpty() && !contentType.toLowerCase().contains("text/html")
                    && !contentType.toLowerCase().contains("xhtml")) {
                return null;
            }
            String body = response.body();
            if (body == null || body.isBlank()) {
                return null;
            }
            if (body.length() > MAX_HTML_CHARS) {
                body = body.substring(0, MAX_HTML_CHARS);
            }
            String title = htmlHandler.extractTitle(body);
            if (title.isBlank()) {
                title = url;
            }
            String cleanText = htmlHandler.extractText(body);
            if (cleanText.isBlank()) {
                return null;
            }
            return new Node(title, url, "", cleanText, 0);
        } catch (Exception e) {
            log.debug("Skip subpage {}: {}", url, e.getMessage());
            return null;
        }
    }
}
