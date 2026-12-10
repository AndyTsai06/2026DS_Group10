package com.example.boogle.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 代表一筆搜尋結果（也是 Tree 的節點）。
 * 儲存網頁標題、網址、摘要、內容，以及排名後的 Tier、分數與關鍵字資訊。
 */
public class Node {

    private final String title;
    private final String url;
    private final String snippet;
    private final String content;
    /** 外部搜尋 API 回傳的原始順序（從 1 開始） */
    private final int originalRank;

    private Tier tier = Tier.TIER_4;
    private double score;
    /** Compass JP 重新排序後的名次（從 1 開始） */
    private int rank;

    private Node parent;
    private final List<Node> children = new ArrayList<>();
    private List<Keyword> keywords = new ArrayList<>();

    public Node(String title, String url, String snippet, String content, int originalRank) {
        this.title = title;
        this.url = url;
        this.snippet = snippet == null ? "" : snippet;
        this.content = content == null ? "" : content;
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

    public int getOriginalRank() {
        return originalRank;
    }

    public Tier getTier() {
        return tier;
    }

    public void setTier(Tier tier) {
        this.tier = tier;
    }

    public double getScore() {
        return score;
    }

    public void setScore(double score) {
        this.score = score;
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
