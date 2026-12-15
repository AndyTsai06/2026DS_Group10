package com.example.boogle.service;

import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 處理網頁內容：把 HTML（或 Markdown）整理成純文字、擷取標題與同網域子連結，
 * 提供後續關鍵字分析與 HW6 WebTree 子網頁爬取使用。
 */
public class HtmlHandler {

    private static final Pattern SCRIPT_STYLE =
            Pattern.compile("(?is)<(script|style|noscript)[^>]*>.*?</\\1>");
    private static final Pattern TITLE_TAG =
            Pattern.compile("(?is)<title[^>]*>(.*?)</title>");
    private static final Pattern TAG = Pattern.compile("(?s)<[^>]+>");
    private static final Pattern MD_IMAGE = Pattern.compile("!\\[[^\\]]*]\\([^)]*\\)");
    private static final Pattern MD_LINK = Pattern.compile("\\[([^\\]]*)]\\(([^)\\s]+)\\)");
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");
    private static final Pattern HREF =
            Pattern.compile("(?i)href\\s*=\\s*[\"']([^\"'#]+)[\"']");

    private static final List<String> SKIP_EXTENSIONS = List.of(
            ".jpg", ".jpeg", ".png", ".gif", ".webp", ".svg", ".ico",
            ".css", ".js", ".pdf", ".zip", ".mp4", ".mp3", ".xml", ".rss", ".atom");

    /** 內容太長時只保留前面一段，避免拖慢分析。 */
    private static final int MAX_LENGTH = 20000;

    /**
     * 判斷是不是 RSS / Atom 訂閱檔或 XML 資料（這些不是給人閱讀的網頁，不應該出現在搜尋結果）。
     */
    public boolean isFeedOrXml(String url, String rawContent) {
        if (url != null) {
            String path = stripQueryAndFragment(url.toLowerCase(Locale.ROOT));
            if (path.endsWith("/feed") || path.endsWith("/feed/") || path.endsWith("/rss") || path.endsWith("/rss/")
                    || path.endsWith(".xml") || path.endsWith(".rss") || path.endsWith(".atom")) {
                return true;
            }
        }
        if (rawContent != null) {
            String head = rawContent.stripLeading();
            head = head.length() > 200 ? head.substring(0, 200) : head;
            return head.startsWith("<?xml") || head.startsWith("<rss");
        }
        return false;
    }

    /** 擷取 HTML 的 <title> 內容，找不到時回傳空字串。 */
    public String extractTitle(String html) {
        if (html == null || html.isBlank()) {
            return "";
        }
        Matcher m = TITLE_TAG.matcher(html);
        if (m.find()) {
            return extractText(m.group(1));
        }
        return "";
    }

    /** 去除 script / style / 標籤 / Markdown 連結語法，回傳純文字。 */
    public String extractText(String html) {
        if (html == null || html.isBlank()) {
            return "";
        }
        String text = SCRIPT_STYLE.matcher(html).replaceAll(" ");
        text = TAG.matcher(text).replaceAll(" ");
        text = MD_IMAGE.matcher(text).replaceAll(" ");
        text = MD_LINK.matcher(text).replaceAll("$1");
        text = text.replace("&nbsp;", " ")
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"");
        text = WHITESPACE.matcher(text).replaceAll(" ").trim();
        return text.length() > MAX_LENGTH ? text.substring(0, MAX_LENGTH) : text;
    }

    /** 擷取 HTML 或 Markdown 中所有原始連結（去除重複）。 */
    public List<String> extractLinks(String raw) {
        Set<String> links = new LinkedHashSet<>();
        if (raw == null || raw.isBlank()) {
            return new ArrayList<>(links);
        }
        Matcher hrefMatcher = HREF.matcher(raw);
        while (hrefMatcher.find()) {
            links.add(hrefMatcher.group(1).trim());
        }
        Matcher mdMatcher = MD_LINK.matcher(raw);
        while (mdMatcher.find()) {
            links.add(mdMatcher.group(2).trim());
        }
        return new ArrayList<>(links);
    }

    /**
     * 擷取與 baseUrl 同網域、適合做子網頁分析的 HTTP(S) 連結。
     * 自動解析相對路徑、排除圖片／靜態資源／訂閱檔／與母頁相同的網址。
     */
    public List<String> extractSameDomainLinks(String raw, String baseUrl, int limit) {
        List<String> result = new ArrayList<>();
        if (raw == null || raw.isBlank() || baseUrl == null || baseUrl.isBlank() || limit <= 0) {
            return result;
        }
        URI baseUri;
        try {
            baseUri = URI.create(baseUrl.trim());
        } catch (IllegalArgumentException e) {
            return result;
        }
        String baseHost = normalizeHost(baseUri.getHost());
        if (baseHost.isEmpty()) {
            return result;
        }
        String normalizedBase = normalizeCompareUrl(baseUrl);

        Set<String> seen = new LinkedHashSet<>();
        seen.add(normalizedBase);

        for (String candidate : extractLinks(raw)) {
            if (candidate.startsWith("mailto:") || candidate.startsWith("javascript:") || candidate.startsWith("tel:")) {
                continue;
            }
            URI resolved;
            try {
                resolved = baseUri.resolve(candidate);
            } catch (IllegalArgumentException e) {
                continue;
            }
            String scheme = resolved.getScheme();
            if (scheme == null || (!scheme.equalsIgnoreCase("http") && !scheme.equalsIgnoreCase("https"))) {
                continue;
            }
            String host = normalizeHost(resolved.getHost());
            if (!host.equals(baseHost)) {
                continue;
            }
            String cleanUrl = stripFragment(resolved.toString());
            if (isSkippableAsset(cleanUrl) || isFeedOrXml(cleanUrl, null)) {
                continue;
            }
            String key = normalizeCompareUrl(cleanUrl);
            if (seen.add(key)) {
                result.add(cleanUrl);
                if (result.size() >= limit) {
                    break;
                }
            }
        }
        return result;
    }

    private boolean isSkippableAsset(String url) {
        String lowerPath = stripQueryAndFragment(url.toLowerCase(Locale.ROOT));
        for (String ext : SKIP_EXTENSIONS) {
            if (lowerPath.endsWith(ext)) {
                return true;
            }
        }
        return false;
    }

    private String normalizeHost(String host) {
        if (host == null) {
            return "";
        }
        String lower = host.toLowerCase(Locale.ROOT);
        return lower.startsWith("www.") ? lower.substring(4) : lower;
    }

    private String stripFragment(String url) {
        int hash = url.indexOf('#');
        return hash >= 0 ? url.substring(0, hash) : url;
    }

    private String stripQueryAndFragment(String url) {
        int q = url.indexOf('?');
        String s = q >= 0 ? url.substring(0, q) : url;
        return stripFragment(s);
    }

    private String normalizeCompareUrl(String url) {
        String u = stripFragment(url).toLowerCase(Locale.ROOT).trim().replace("://www.", "://");
        while (u.endsWith("/")) {
            u = u.substring(0, u.length() - 1);
        }
        return u;
    }
}
