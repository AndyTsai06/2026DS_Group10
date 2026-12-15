package com.example.boogle.model;

/** 關鍵字分類：決定它在計分時是加分還是扣分。 */
public enum KeywordCategory {
    /** 使用者自己輸入的搜尋詞 */
    QUERY,
    /** 固定背景關鍵字：日本相關（日本、北海道、Japan…） */
    JAPAN,
    /** 固定背景關鍵字：自然旅遊相關（自然景觀、旅遊景點、National Park…） */
    THEME,
    /** 權威度加分：日本官方觀光或政府自然公園網域（.go.jp、japan.travel 等） */
    AUTHORITY,
    /** 扣分關鍵字：其他國家或其他類型內容（台灣、法國、相機、博物館…） */
    NEGATIVE
}
