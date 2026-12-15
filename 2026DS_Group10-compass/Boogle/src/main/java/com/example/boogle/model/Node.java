package com.example.boogle.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 代表一筆搜尋結果（也是 Tree 的節點）。
 * 儲存網頁標題、網址、摘要、內容，以及排名後的 Tier、分數（含子網頁加權）、官方權威標記與關鍵字資訊。
 */
public class Node {

    private final String title;
    private final String url;
    private final String snippet;
    private final String content;
    /** 保留原始 HTML / Markdown 內容供子網頁連結擷取使用 */
    private final String rawContent;
    /** 外部搜尋 API 回傳的原始順序（從 1 開始；0 代表加強搜尋新發現） */
    private final int originalRank;

    private Tier tier = Tier.TIER_4;
    /** 網頁自身分數（不含子網頁加權） */
    private double ownScore;
    /** 子網頁透過 Postorder Traversal 累加回來的加權分數 */
    private double subpageScore;
    /** 最終總分 = ownScore + subpageScore */
    private double score;
    /** 是否為日本官方旅遊／環境省等權威網域 */
    private boolean official;
    /** Compass JP 重新排序後的名次（從 1 開始） */
    private int rank;

    private Node parent;
    private final List<Node> children = new ArrayList<>();
    private List<Keyword> keywords = new ArrayList<>();

    public Node(String title, String url, String snippet, String content, int originalRank) {
        this(title, url, snippet, content, originalRank, "");
    }

    public Node(String title, String url, String snippet, String content, int originalRank, String rawContent) {
        this.title = title;
        this.url = url;
        this.snippet = snippet == null ? "" : snippet;
        this.content = content == null ? "" : content;
        this.rawContent = rawContent == null ? "" : rawContent;
        this.originalRank = originalRank;
    }

    public void addChild(Node child) {
        child.parent = this;
        children.add(child);
    }

    public String getTitle() {
        return title;
    }

    public String getUrl() {
        return url;
    }

    public String getSnippet() {
        return snippet;
    }

    public String getContent() {
        return content;
    }

    public String getRawContent() {
        return rawContent;
    }

    public int getOriginalRank() {
        return originalRank;
    }

    public Tier getTier() {
        return tier;
    }

    public void setTier(Tier tier) {
        this.tier = tier;
    }

    public double getOwnScore() {
        return ownScore;
    }

    public void setOwnScore(double ownScore) {
        this.ownScore = ownScore;
    }

    public double getSubpageScore() {
        return subpageScore;
    }

    public void setSubpageScore(double subpageScore) {
        this.subpageScore = subpageScore;
    }

    public double getScore() {
        return score;
    }

    public void setScore(double score) {
        this.score = score;
    }

    public boolean isOfficial() {
        return official;
    }

    public void setOfficial(boolean official) {
        this.official = official;
    }

    public int getRank() {
        return rank;
    }

    public void setRank(int rank) {
        this.rank = rank;
    }

    public Node getParent() {
        return parent;
    }

    public List<Node> getChildren() {
        return Collections.unmodifiableList(children);
    }

    public List<Keyword> getKeywords() {
        return keywords;
    }

    public void setKeywords(List<Keyword> keywords) {
        this.keywords = keywords;
    }
}
