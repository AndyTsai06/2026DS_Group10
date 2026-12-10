package com.example.boogle.model;

/**
 * 一個網頁中命中的關鍵字資訊：名稱、出現次數（已依欄位加權）、權重、分類。
 */
public class Keyword {

    private final String name;
    private final KeywordCategory category;
    private final double weight;
    private final int count;

    public Keyword(String name, KeywordCategory category, double weight, int count) {
        this.name = name;
        this.category = category;
        this.weight = weight;
        this.count = count;
    }

    public String getName() {
        return name;
    }

    public KeywordCategory getCategory() {
        return category;
    }

    public double getWeight() {
        return weight;
    }

    public int getCount() {
        return count;
    }

    /** 此關鍵字的分數 = 權重 × 出現次數（扣分關鍵字的權重為負數） */
    public double getScore() {
        return weight * count;
    }
}
