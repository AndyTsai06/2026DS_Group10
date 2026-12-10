package com.example.boogle.service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 處理網頁內容：把 HTML（或 Markdown）整理成純文字，並擷取連結，
 * 提供後續關鍵字分析與排名使用。
 *
 * 第一版不另外連到每個網頁抓 HTML，而是直接使用 Tavily 回傳的 raw_content，
 * 這樣速度較快，也不需要處理各網站的連線問題。
 */
public class HtmlHandler {

    private static final Pattern SCRIPT_STYLE =
            Pattern.compile("(?is)<(script|style|noscript)[^>]*>.*?</\\1>");
    private static final Pattern TAG = Pattern.compile("(?s)<[^>]+>");
    private static final Pattern MD_IMAGE = Pattern.compile("!\\[[^\\]]*]\\([^)]*\\)");
    private static final Pattern MD_LINK = Pattern.compile("\\[([^\\]]*)]\\([^)]*\\)");
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");
    private static final Pattern HREF =
            Pattern.compile("(?i)href\\s*=\\s*[\"']([^\"'#]+)[\"']");

    /** 內容太長時只保留前面一段，避免拖慢分析。 */
    private static final int MAX_LENGTH = 20000;

    /**
     * 判斷是不是 RSS / Atom 訂閱檔或 XML 資料（這些不是給人閱讀的網頁，不應該出現在搜尋結果）。
     * 例如 https://example.com/category/xxx/feed/、https://example.com/rss.xml
     */
    public boolean isFeedOrXml(String url, String rawContent) {
        if (url != null) {
            String path = url.toLowerCase();
            int q = path.indexOf('?');
            if (q >= 0) {
                path = path.substring(0, q);
            }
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

    /** 擷取 HTML 中所有 href 連結（去除重複）。供未來「子網頁爬取」使用。 */
    public List<String> extractLinks(String html) {
        Set<String> links = new LinkedHashSet<>();
        if (html != null) {
            Matcher m = HREF.matcher(html);
            while (m.find()) {
                links.add(m.group(1));
            }
        }
        return new ArrayList<>(links);
    }
}