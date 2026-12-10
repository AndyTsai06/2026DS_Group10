package com.example.boogle.model;

/**
 * 搜尋結果的相關性層級（Enum）。
 * TIER_1 最符合使用者需求，TIER_4 最不相關。
 */
public enum Tier {

    TIER_1("Tier 1", "完全符合：日本、自然旅遊主題，且包含你的所有關鍵字"),
    TIER_2("Tier 2", "高度相關：確定是日本，且與自然旅遊或你的關鍵字有關"),
    TIER_3("Tier 3", "部分相關：有一些符合，但缺少日本或主題的明確證據"),
    TIER_4("Tier 4", "不相關：主題不符，或明顯屬於其他國家／其他類型的內容");

    private final String label;
    private final String description;

    Tier(String label, String description) {
        this.label = label;
        this.description = description;
    }

    public String getLabel() {
        return label;
    }

    public String getDescription() {
        return description;
    }

    /** 1 ~ 4 */
    public int getLevel() {
        return ordinal() + 1;
    }
}
