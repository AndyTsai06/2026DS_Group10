package com.example.boogle.ranking;

import java.util.List;
import java.util.Map;

import com.example.boogle.model.KeywordCategory;

/**
 * 固定背景關鍵字（Hidden Keywords）與扣分關鍵字。
 * 想調整排名結果，只要改這個檔案的詞表即可。
 *
 * 英文詞一律用小寫，並盡量用「詞幹」（例如 travel 可同時命中 traveling）。
 */
public final class KeywordDictionary {

    private KeywordDictionary() {
    }

    /** 一個關鍵字詞條：顯示名稱 + 所有會算作命中的寫法。 */
    public record Term(String name, KeywordCategory category, double weight, List<String> variants) {
    }

    // ===== 權重 =====
    public static final double QUERY_WEIGHT = 4.0;
    public static final double JAPAN_WEIGHT = 3.0;
    public static final double THEME_WEIGHT = 2.0;
    public static final double NEGATIVE_WEIGHT = -3.0;   // 其他國家
    public static final double OFFTOPIC_WEIGHT = -2.0;   // 其他類型（相機、博物館…）

    /** 使用者搜尋詞的同義寫法（中文 ↔ 英文），讓英文網頁也能被辨識。 */
    public static final Map<String, List<String>> QUERY_ALIASES = Map.ofEntries(
            Map.entry("北海道", List.of("hokkaido")),
            Map.entry("花海", List.of("flower field", "flower fields", "花田", "花畑")),
            Map.entry("花田", List.of("flower field", "花海", "花畑")),
            Map.entry("富士山", List.of("mt. fuji", "mount fuji", "fujisan")),
            Map.entry("富良野", List.of("furano")),
            Map.entry("美瑛", List.of("biei")),
            Map.entry("薰衣草", List.of("lavender")),
            Map.entry("登山", List.of("hiking", "trekking")),
            Map.entry("步道", List.of("trail")),
            Map.entry("湖", List.of("lake")),
            Map.entry("溫泉", List.of("onsen", "hot spring")),
            Map.entry("楓葉", List.of("autumn leaves", "momiji", "紅葉")),
            Map.entry("櫻花", List.of("cherry blossom", "sakura")),
            Map.entry("沖繩", List.of("okinawa")),
            Map.entry("京都", List.of("kyoto")),
            Map.entry("東京", List.of("tokyo")));

    /** 日本相關：確認這個網頁真的在講日本。（含簡體、日文漢字寫法） */
    public static final List<Term> JAPAN = List.of(
            term("日本", KeywordCategory.JAPAN, JAPAN_WEIGHT, "日本", "japan", "nippon"),
            term("北海道", KeywordCategory.JAPAN, JAPAN_WEIGHT, "北海道", "hokkaido"),
            term("日本地名", KeywordCategory.JAPAN, JAPAN_WEIGHT,
                    "富良野", "furano", "美瑛", "biei", "札幌", "sapporo", "富士山", "mt. fuji", "mount fuji",
                    "東京", "东京", "tokyo", "京都", "kyoto", "大阪", "osaka", "沖繩", "冲绳", "沖縄", "okinawa",
                    "九州", "kyushu", "長野", "长野", "nagano", "青森", "aomori", "日本アルプス"));

    /**
     * 自然旅遊相關：確認這個網頁是旅遊／自然景觀類內容。
     * 注意：這裡刻意不放「花海、花田」等會被使用者搜尋詞直接命中的字，
     * 否則只要網頁有出現搜尋詞，就會自動被當成「有自然旅遊主題」。
     */
    public static final List<Term> THEME = List.of(
            term("自然景觀", KeywordCategory.THEME, THEME_WEIGHT,
                    "自然", "景觀", "景观", "景観", "風景", "风景", "景色", "絶景", "nature", "scenic", "landscape"),
            term("旅遊景點", KeywordCategory.THEME, THEME_WEIGHT,
                    "旅遊", "旅游", "旅行", "景點", "景点", "觀光", "观光", "観光", "自由行", "行程",
                    "travel", "tourism", "tourist", "attraction", "sightseeing", "trip", "itinerary"),
            term("國家公園", KeywordCategory.THEME, THEME_WEIGHT,
                    "國家公園", "国家公园", "国立公園", "公園", "公园", "national park", "natural park"),
            term("戶外活動", KeywordCategory.THEME, THEME_WEIGHT,
                    "登山", "步道", "健行", "徒步", "hiking", "trail", "trekking", "湖", "lake", "森林", "forest",
                    "海岸", "coast", "溫泉", "温泉", "onsen"));

    /** 扣分：其他國家的地點（使用者若自己搜尋該詞則不扣分）。 */
    public static final List<Term> OTHER_PLACES = List.of(
            term("台灣", KeywordCategory.NEGATIVE, NEGATIVE_WEIGHT,
                    "台灣", "臺灣", "台湾", "taiwan", "新社", "台中", "臺中"),
            term("法國", KeywordCategory.NEGATIVE, NEGATIVE_WEIGHT, "法國", "法国", "france", "普羅旺斯", "普罗旺斯", "provence"),
            term("中國", KeywordCategory.NEGATIVE, NEGATIVE_WEIGHT, "中國", "china", "大陸", "大陆"),
            term("其他國家", KeywordCategory.NEGATIVE, NEGATIVE_WEIGHT,
                    "韓國", "韩国", "korea", "荷蘭", "荷兰", "netherlands", "紐西蘭", "新西兰", "new zealand",
                    "瑞士", "switzerland"));

    /** 扣分：容易混淆但不屬於自然景點的內容。 */
    public static final List<Term> OFF_TOPIC = List.of(
            term("相機", KeywordCategory.NEGATIVE, OFFTOPIC_WEIGHT, "相機", "相机", "camera", "fujifilm", "富士軟片", "鏡頭"),
            term("博物館與歷史", KeywordCategory.NEGATIVE, OFFTOPIC_WEIGHT,
                    "博物館", "博物馆", "museum", "歷史", "历史", "history"),
            term("遊樂設施", KeywordCategory.NEGATIVE, OFFTOPIC_WEIGHT,
                    "遊樂園", "游乐园", "amusement park", "theme park"),
            term("滑雪場", KeywordCategory.NEGATIVE, OFFTOPIC_WEIGHT, "滑雪場", "滑雪场", "ski resort", "skiing"),
            term("音樂與歌曲", KeywordCategory.NEGATIVE, OFFTOPIC_WEIGHT,
                    "歌詞", "歌词", "歌曲", "lyrics", "music video", "official music", "專輯", "专辑", "演唱"),
            term("施工與商品", KeywordCategory.NEGATIVE, OFFTOPIC_WEIGHT,
                    "施工", "設計施工", "设计施工", "批發", "批发", "報價", "报价"),
            term("航空", KeywordCategory.NEGATIVE, OFFTOPIC_WEIGHT, "航空", "機票", "机票", "座席"));

    /** 影音／社群平台：多半不是文字型的景點介紹，輕微扣分（不會單獨造成離題）。 */
    public static final List<String> VIDEO_HOSTS = List.of(
            "youtube.com", "youtu.be", "bilibili.com", "tiktok.com");

    private static Term term(String name, KeywordCategory category, double weight, String... variants) {
        return new Term(name, category, weight, List.of(variants));
    }
}