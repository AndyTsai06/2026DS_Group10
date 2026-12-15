package com.example.boogle.ranking;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import com.example.boogle.model.KeywordCategory;

/**
 * 固定背景關鍵字（Hidden Keywords）、官方權威網域、非景點導覽降權網域、扣分關鍵字與 LCS 推薦詞庫。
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
    public static final double NATURE_WEIGHT = 2.5;      // 核心自然景觀證據（比一般旅遊詞更有鑑別度）
    public static final double THEME_WEIGHT = 1.5;       // 輔助旅遊詞（旅遊、自由行、行程…）
    public static final double AUTHORITY_WEIGHT = 4.0;   // 日本官方觀光／國家公園網站加分
    public static final double NEGATIVE_WEIGHT = -3.0;   // 其他國家
    public static final double OFFTOPIC_WEIGHT = -2.0;   // 其他類型（相機、博物館、歷史…）

    /** 使用者搜尋詞的同義寫法（中文 ↔ 英文），讓中英文網頁都能被辨識。 */
    public static final Map<String, List<String>> QUERY_ALIASES = Map.ofEntries(
            Map.entry("北海道", List.of("hokkaido")),
            Map.entry("花海", List.of("flower field", "flower fields", "花田", "花畑")),
            Map.entry("花田", List.of("flower field", "花海", "花畑")),
            Map.entry("富士", List.of("fuji", "mt. fuji", "mount fuji", "富士山", "fujisan")),
            Map.entry("富士山", List.of("mt. fuji", "mount fuji", "fujisan")),
            Map.entry("富士五湖", List.of("fuji five lakes", "河口湖", "kawaguchiko")),
            Map.entry("河口湖", List.of("kawaguchiko", "lake kawaguchi")),
            Map.entry("富良野", List.of("furano")),
            Map.entry("美瑛", List.of("biei")),
            Map.entry("薰衣草", List.of("lavender")),
            Map.entry("海", List.of("sea", "ocean", "beach", "coast", "海岸", "海灘", "海水浴場")),
            Map.entry("海水浴場", List.of("beach", "海灘", "海岸")),
            Map.entry("瀑布", List.of("waterfall", "falls", "滝")),
            Map.entry("溪谷", List.of("valley", "gorge", "canyon", "渓谷")),
            Map.entry("國家公園", List.of("national park", "国立公園")),
            Map.entry("森林", List.of("forest", "woods")),
            Map.entry("登山", List.of("hiking", "trekking")),
            Map.entry("步道", List.of("trail")),
            Map.entry("湖", List.of("lake")),
            Map.entry("溫泉", List.of("onsen", "hot spring")),
            Map.entry("楓葉", List.of("autumn leaves", "momiji", "紅葉")),
            Map.entry("櫻花", List.of("cherry blossom", "sakura")),
            Map.entry("沖繩", List.of("okinawa", "沖縄")),
            Map.entry("糸島", List.of("itoshima")),
            Map.entry("屋久島", List.of("yakushima")),
            Map.entry("上高地", List.of("kamikochi")),
            Map.entry("知床", List.of("shiretoko")),
            Map.entry("箱根", List.of("hakone")),
            Map.entry("日光", List.of("nikko")),
            Map.entry("阿蘇", List.of("aso")),
            Map.entry("輕井澤", List.of("karuizawa", "軽井沢")),
            Map.entry("白川鄉", List.of("shirakawa-go", "shirakawago")),
            Map.entry("奧入瀨", List.of("oirase", "奥入瀬")),
            Map.entry("高尾山", List.of("mt. takao", "mount takao", "takao")),
            Map.entry("奧多摩", List.of("okutama", "奥多摩")),
            Map.entry("京都", List.of("kyoto")),
            Map.entry("大阪", List.of("osaka")),
            Map.entry("東京", List.of("tokyo")));

    /** 日本相關：確認這個網頁真的在講日本。（含簡體、日文漢字與著名自然景點地名） */
    public static final List<Term> JAPAN = List.of(
            term("日本", KeywordCategory.JAPAN, JAPAN_WEIGHT, "日本", "japan", "nippon"),
            term("北海道", KeywordCategory.JAPAN, JAPAN_WEIGHT, "北海道", "hokkaido"),
            term("日本地名", KeywordCategory.JAPAN, JAPAN_WEIGHT,
                    "富良野", "furano", "美瑛", "biei", "札幌", "sapporo", "小樽", "otaru",
                    "洞爺湖", "阿寒湖", "知床", "shiretoko",
                    "富士山", "mt. fuji", "mount fuji", "fujisan", "富士五湖", "河口湖", "kawaguchiko",
                    "東京", "东京", "tokyo", "高尾山", "takao", "奧多摩", "奥多摩", "okutama",
                    "等々力", "御岳山", "小笠原", "新宿御苑",
                    "京都", "kyoto", "嵐山", "arashiyama", "大阪", "osaka", "箕面",
                    "沖繩", "冲绳", "沖縄", "okinawa", "石垣島", "宮古島",
                    "九州", "kyushu", "糸島", "itoshima", "屋久島", "yakushima", "阿蘇", "aso",
                    "長野", "长野", "nagano", "上高地", "kamikochi", "輕井澤", "軽井沢", "karuizawa",
                    "立山", "黑部", "白川鄉", "shirakawa-go",
                    "青森", "aomori", "奧入瀨", "奥入瀬", "十和田湖", "白神山地",
                    "箱根", "hakone", "日光", "nikko", "宮島", "四國", "東北", "關西", "關東", "日本アルプス"));

    /**
     * 核心自然景觀證據（Tier 1 必要條件）：確認網頁真的在介紹「自然景點／戶外景觀」，
     * 而不只是都市首都介紹或一般吃喝逛街自由行。
     * 注意：刻意不放「花海、花田」等常直接作為搜尋詞的字。
     */
    public static final List<Term> NATURE = List.of(
            term("自然景觀", KeywordCategory.THEME, NATURE_WEIGHT,
                    "自然", "大自然", "景觀", "景观", "景観", "風景", "风景", "景色", "絶景", "絕景", "秘境",
                    "nature", "scenic", "landscape", "世界自然遺產", "unesco", "綠意", "自然景點"),
            term("國家公園與御苑", KeywordCategory.THEME, NATURE_WEIGHT,
                    "國家公園", "国家公园", "国立公園", "自然公園", "自然保護區", "御苑",
                    "national park", "natural park"),
            term("山林水景", KeywordCategory.THEME, NATURE_WEIGHT,
                    "登山", "步道", "健行", "徒步", "hiking", "trail", "trekking",
                    "湖", "lake", "森林", "forest", "瀑布", "waterfall", "滝",
                    "溪谷", "渓谷", "gorge", "峽谷", "海岸", "海灘", "沙灘", "海水浴場", "coast", "beach",
                    "高原", "濕原", "山岳", "離島", "竹林", "溫泉", "温泉", "onsen", "紅葉", "楓葉", "櫻花"));

    /**
     * 輔助旅遊詞（加分用，但單靠這些詞不足以讓純都市簡介或百科進入 Tier 1）。
     */
    public static final List<Term> TOURISM = List.of(
            term("旅遊景點", KeywordCategory.THEME, THEME_WEIGHT,
                    "旅遊", "旅游", "旅行", "景點", "景点", "觀光", "观光", "観光", "自由行", "行程",
                    "travel", "tourism", "tourist", "attraction", "sightseeing", "trip", "itinerary"));

    /** 完整主題詞表（NATURE + TOURISM），保留相容性。 */
    public static final List<Term> THEME = combine(NATURE, TOURISM);

    /** 扣分：其他國家的地點（使用者若自己搜尋該詞則不扣分；日本旅遊文順帶提及台灣旅客亦不誤扣）。 */
    public static final List<Term> OTHER_PLACES = List.of(
            term("台灣", KeywordCategory.NEGATIVE, NEGATIVE_WEIGHT,
                    "台灣", "臺灣", "台湾", "taiwan", "新社", "台中", "臺中",
                    "墾丁", "kenting", "澎湖", "花蓮", "台東", "臺東", "綠島", "蘭嶼",
                    "陽明山", "阿里山", "日月潭", "清境", "九份"),
            term("法國", KeywordCategory.NEGATIVE, NEGATIVE_WEIGHT, "法國", "法国", "france", "普羅旺斯", "普罗旺斯", "provence"),
            term("中國", KeywordCategory.NEGATIVE, NEGATIVE_WEIGHT, "中國", "china", "大陸", "大陆"),
            term("其他國家", KeywordCategory.NEGATIVE, NEGATIVE_WEIGHT,
                    "韓國", "韩国", "korea", "荷蘭", "荷兰", "netherlands", "紐西蘭", "新西兰", "new zealand",
                    "瑞士", "switzerland"));

    /**
     * 台灣旅遊部落格介紹日本景點時常見的「出發地／讀者語境詞」。
     * 若標題裡出現「台灣」僅屬於這些語境（例如「台灣旅客必去北海道」），不當作台灣景點扣分。
     */
    public static final List<String> TRAVELER_ORIGIN_PHRASES = List.of(
            "台灣人", "臺灣人", "台灣旅客", "臺灣旅客", "台灣遊客", "臺灣遊客",
            "台灣出發", "臺灣出發", "從台灣", "從臺灣", "台灣直飛", "臺灣直飛", "台灣飛");

    /** 扣分：容易混淆但不屬於自然景點的內容（主要針對標題與摘要判定，避免內文側欄誤殺）。 */
    public static final List<Term> OFF_TOPIC = List.of(
            term("相機", KeywordCategory.NEGATIVE, OFFTOPIC_WEIGHT, "相機", "相机", "camera", "fujifilm", "富士軟片", "鏡頭"),
            term("水果與商品", KeywordCategory.NEGATIVE, OFFTOPIC_WEIGHT,
                    "富士蘋果", "水果", "宅配", "團購", "批發", "批发", "報價", "报价",
                    "購物中心", "百貨公司", "免稅店", "種草", "种草"),
            term("博物館與歷史", KeywordCategory.NEGATIVE, OFFTOPIC_WEIGHT,
                    "博物館", "博物馆", "museum", "美術館", "美术馆",
                    "歷史", "历史", "歴史", "history"),
            term("百科與詞條", KeywordCategory.NEGATIVE, OFFTOPIC_WEIGHT,
                    "維基百科", "维基百科", "百科全書", "百科全书", "求真百科", "wikipedia", "含義", "含义"),
            term("遊樂設施", KeywordCategory.NEGATIVE, OFFTOPIC_WEIGHT,
                    "遊樂園", "游乐园", "amusement park", "theme park", "迪士尼", "disneyland", "環球影城"),
            term("滑雪場", KeywordCategory.NEGATIVE, OFFTOPIC_WEIGHT, "滑雪場", "滑雪场", "ski resort", "skiing"),
            term("音樂與歌曲", KeywordCategory.NEGATIVE, OFFTOPIC_WEIGHT,
                    "歌詞", "歌词", "歌曲", "lyrics", "music video", "official music", "專輯", "专辑", "演唱"),
            term("施工與工程", KeywordCategory.NEGATIVE, OFFTOPIC_WEIGHT,
                    "施工", "設計施工", "设计施工"),
            term("航空", KeywordCategory.NEGATIVE, OFFTOPIC_WEIGHT, "航空", "機票", "机票", "座席"));

    /** 影音／社群平台：多半不是文字型的景點介紹，輕微扣分（不會單獨造成離題）。 */
    public static final List<String> VIDEO_HOSTS = List.of(
            "youtube.com", "youtu.be", "bilibili.com", "tiktok.com");

    /** 百科／問答／電商平台：偏名詞解釋或商品筆記，非自然景點導覽，降權且不允許進入 Tier 1。 */
    public static final List<String> NON_GUIDE_HOSTS = List.of(
            "wikipedia.org",
            "jmedia.wiki",
            "factpedia.org",
            "baike.baidu.com",
            "zhihu.com",
            "taobao.com",
            "tmall.com");

    /** 日本官方觀光局、政府機關（.go.jp）與地方官方旅遊網站，給予權威度加分。 */
    public static final List<String> AUTHORITY_HOSTS = List.of(
            ".go.jp",
            "japan.travel",
            "visit-hokkaido.jp",
            "visitokinawa.jp",
            "kyoto.travel",
            "gotokyo.org",
            "fujisan-climb.jp",
            "tohokukanko.jp",
            "visit-kyushu.com",
            "visit-nagano.com",
            "visit-oita.jp",
            "visit-aomori.com",
            "ishigaki-japan.com",
            "kamikochi.org",
            "shirakawa-go.gr.jp");

    /** 供 HW10 LCS 相似詞推薦使用的日本自然景點詞庫。 */
    public static final List<String> SUGGESTION_CANDIDATES = List.of(
            "富士山", "富士五湖", "河口湖",
            "東京 高尾山", "東京 奧多摩溪谷", "東京 等々力溪谷", "東京 新宿御苑",
            "京都 嵐山竹林", "大阪 箕面瀑布",
            "北海道 花海", "富良野 薰衣草", "美瑛 青池",
            "沖繩 海水浴場", "沖繩 秘境海灘", "糸島 海岸", "屋久島 森林步道",
            "上高地 健行", "知床 國家公園", "奧入瀨溪流", "白川鄉", "日光 瀑布",
            "箱根 溫泉", "阿蘇山", "輕井澤 森林", "立山黑部",
            "登山步道", "日本 瀑布", "日本 國家公園", "日本 溪谷", "日本 楓葉", "日本 櫻花",
            "Mount Fuji", "Tokyo Mount Takao", "Hokkaido flower fields", "Okinawa beach", "Kamikochi hiking");

    private static Term term(String name, KeywordCategory category, double weight, String... variants) {
        return new Term(name, category, weight, List.of(variants));
    }

    private static List<Term> combine(List<Term> a, List<Term> b) {
        List<Term> all = new ArrayList<>(a.size() + b.size());
        all.addAll(a);
        all.addAll(b);
        return Collections.unmodifiableList(all);
    }
}
