package com.example.boogle.ranking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.example.boogle.model.Node;
import com.example.boogle.model.Tier;
import com.example.boogle.model.Tree;
import com.example.boogle.service.HtmlHandler;
import com.example.boogle.service.SearchAgent;

class RankerTest {

    private Node node(int originalRank, String title, String snippet) {
        return new Node(title, "https://example.com/" + originalRank, snippet, "", originalRank);
    }

    private List<Node> sampleResults() {
        return new ArrayList<>(List.of(
                node(1, "台灣新社花海節 2026 - 台中旅遊景點", "新社花海每年吸引大批遊客，台灣中部的賞花景點。"),
                node(2, "法國普羅旺斯薰衣草花海旅遊攻略", "France Provence lavender fields travel guide."),
                node(3, "Fujifilm X-T5 相機評測", "富士軟片最新相機 camera review。"),
                node(4, "北海道歷史博物館 展覽資訊", "日本北海道的博物館，介紹北海道歷史文化。"),
                node(5, "北海道富良野花田旅遊｜日本自然景觀最佳季節", "富良野薰衣草花海是日本北海道最著名的旅遊景點。"),
                node(6, "Hokkaido flower fields: Furano and Biei travel guide", "Best flower fields in Hokkaido, Japan. Nature and sightseeing.")));
    }

    @Test
    void japaneseNatureRanksAboveConfusingCases() {
        List<Node> ranked = new Ranker().rank(sampleResults(), "北海道 花海");

        // 前兩名應該是日本北海道的花田旅遊頁（含英文頁）
        assertEquals(Tier.TIER_1, ranked.get(0).getTier());
        assertEquals(Tier.TIER_1, ranked.get(1).getTier());
        assertTrue(ranked.get(0).getOriginalRank() == 5 || ranked.get(0).getOriginalRank() == 6);

        // 台灣、法國、相機屬於 Tier 4
        for (Node n : ranked) {
            if (n.getOriginalRank() <= 3) {
                assertEquals(Tier.TIER_4, n.getTier(), n.getTitle());
            }
        }
    }

    @Test
    void ranksAreAssignedInOrder() {
        List<Node> ranked = new Ranker().rank(sampleResults(), "花海");
        for (int i = 0; i < ranked.size(); i++) {
            assertEquals(i + 1, ranked.get(i).getRank());
        }
    }

    @Test
    void negativeKeywordIsIgnoredWhenUserSearchesForIt() {
        List<Node> nodes = new ArrayList<>(List.of(
                node(1, "北海道滑雪場推薦", "日本北海道滑雪場 ski resort 一覽，旅遊必去。")));
        List<Node> ranked = new Ranker().rank(nodes, "北海道 滑雪場");
        assertEquals(Tier.TIER_1, ranked.get(0).getTier());
    }

    @Test
    void taiwaneseBlogAboutJapanIsNotFalselyPenalized() {
        List<Node> nodes = new ArrayList<>(List.of(
                node(1, "台灣新社花海節 - 台中景點", "台灣最美花海旅遊景點介紹。"),
                node(2, "【北海道自由行】台灣旅客必去！富良野絕美自然花海景點", "從台灣直飛札幌，走訪日本北海道富良野自然景觀與國家公園。")));
        List<Node> ranked = new Ranker().rank(nodes, "北海道 花海");

        assertEquals(2, ranked.get(0).getOriginalRank());
        assertEquals(Tier.TIER_1, ranked.get(0).getTier());
        assertEquals(Tier.TIER_4, ranked.get(1).getTier());
    }

    @Test
    void fujiQueryFiltersCameraAndApples() {
        List<Node> nodes = new ArrayList<>(List.of(
                node(1, "Fujifilm X100VI 富士相機開箱評測", "富士軟片相機鏡頭完整測試。"),
                node(2, "青森富士蘋果宅配團購推薦", "精選香甜水果宅配報價。"),
                node(3, "富士山與富士五湖自然景點旅遊攻略", "日本富士山國家公園登山步道與河口湖絕景。")));
        List<Node> ranked = new Ranker().rank(nodes, "富士");

        assertEquals(3, ranked.get(0).getOriginalRank());
        assertEquals(Tier.TIER_1, ranked.get(0).getTier());
        assertEquals(Tier.TIER_4, ranked.get(1).getTier());
        assertEquals(Tier.TIER_4, ranked.get(2).getTier());
    }

    @Test
    void officialJapanDomainReceivesAuthorityBonus() {
        Node blog = new Node(
                "富士山登山步道旅遊攻略", "https://travelblog.example.com/fuji",
                "日本富士山自然景觀與登山步道介紹。", "", 1);
        Node official = new Node(
                "富士山登山步道旅遊攻略", "https://www.env.go.jp/park/fujihakone/",
                "日本富士山自然景觀與登山步道介紹。", "", 2);

        List<Node> ranked = new Ranker().rank(new ArrayList<>(List.of(blog, official)), "富士山");

        assertTrue(official.isOfficial());
        assertFalse(blog.isOfficial());
        assertEquals(official.getUrl(), ranked.get(0).getUrl());
        assertTrue(official.getScore() > blog.getScore());
    }

    @Test
    void treePostorderAccumulatesSubpageScore() {
        Ranker ranker = new Ranker();
        Node root = new Node("上高地旅遊導覽", "https://www.kamikochi.org/", "日本長野上高地自然風景與步道。", "", 1);
        Node child = new Node("上高地登山步道地圖", "https://www.kamikochi.org/trails", "日本上高地森林溪谷健行路線與國家公園。", "", 0);
        root.addChild(child);

        Tree tree = new Tree();
        tree.addNode(root);

        ranker.rank(tree.getRootNodes(), "上高地");
        double beforeScore = root.getScore();

        ranker.analyzeChildren(root, "上高地");
        tree.computeSubpageScores(0.25, 8.0);

        assertTrue(root.getSubpageScore() > 0);
        assertEquals(Math.round((beforeScore + root.getSubpageScore()) * 10.0) / 10.0, root.getScore());
    }

    @Test
    void searchAgentAugmentsQueryByLanguage() {
        SearchAgent agent = new SearchAgent();
        assertEquals("富士 日本 自然景點 旅遊", agent.buildSearchQuery("富士"));
        assertEquals("Mount Fuji Japan nature travel", agent.buildSearchQuery("Mount Fuji"));
    }

    @Test
    void htmlHandlerExtractsSameDomainLinksFromHtmlAndMarkdown() {
        HtmlHandler handler = new HtmlHandler();
        String raw = """
                <a href="/trails/fuji">步道</a>
                <a href="https://other-site.com/ad">外站廣告</a>
                [河口湖](/lakes/kawaguchiko)
                <a href="/img/photo.jpg">圖片</a>
                """;
        List<String> links = handler.extractSameDomainLinks(raw, "https://www.japan.travel/fuji", 5);

        assertEquals(2, links.size());
        assertTrue(links.contains("https://www.japan.travel/trails/fuji"));
        assertTrue(links.contains("https://www.japan.travel/lakes/kawaguchiko"));
    }

    @Test
    void lcsSuggesterFindsTypoAndRelatedNatureSpots() {
        LcsSuggester suggester = new LcsSuggester();
        assertEquals(2, LcsSuggester.lcsLength("富土山", "富士山"));

        List<String> typoSuggestions = suggester.suggest("富土山", 3);
        assertFalse(typoSuggestions.isEmpty());
        assertEquals("富士山", typoSuggestions.get(0));

        List<String> fujiSuggestions = suggester.suggest("富士", 3);
        assertTrue(fujiSuggestions.contains("富士山"));

        List<String> tokyoSuggestions = suggester.suggest("東京", 3);
        assertFalse(tokyoSuggestions.isEmpty());
        assertTrue(tokyoSuggestions.stream().anyMatch(s -> s.contains("東京")));
    }

    @Test
    void tokyoQueryRanksNatureGuidesAboveWikisAndIgnoresSidebarNoise() {
        Node wiki = new Node(
                "東京 - 維基百科，自由的百科全書", "https://zh.wikipedia.org/wiki/%E6%9D%B1%E4%BA%AC",
                "東京是日本的首都，位於關東地方。", "東京自然公園觀光歷史地理".repeat(20), 1);
        Node jpHistory = new Node(
                "東京：日本の首都 完全ガイド — 歴史・地理・文化をわかりやすく解説", "https://ja.alegsaonline.com/tokyo",
                "日本の首都東京の観光スポットや歴史について詳しく解説。", "", 2);
        Node taobao = new Node(
                "Tokyo什么意思？详解东京的含义与由来 - 种草笔记", "https://jianghu.taobao.com/tokyo",
                "详解东京的含义与由来。", "", 3);
        Node natureGuideWithSidebar = new Node(
                "【東京近郊】高尾山、奧多摩溪谷 10 大自然秘境步道攻略", "https://japantravel-blog.example.com/tokyo-nature",
                "整理日本東京最美的登山步道、森林瀑布與自然景觀，自由行必去。",
                "頁尾廣告：便宜機票、東京機票優惠、免稅店購物券、江戶歷史文化介紹、歷史博物館推薦。", 0);

        List<Node> ranked = new Ranker().rank(
                new ArrayList<>(List.of(wiki, jpHistory, taobao, natureGuideWithSidebar)), "東京");

        // 真正的東京自然攻略即使內文側欄有「機票／免稅店／歷史」，仍穩坐 Tier 1 第一名
        assertEquals(natureGuideWithSidebar.getUrl(), ranked.get(0).getUrl());
        assertEquals(Tier.TIER_1, ranked.get(0).getTier());

        // 維基百科、歷史總論、淘寶種草筆記絕不能進 Tier 1
        assertTrue(wiki.getTier().getLevel() >= 3);
        assertEquals(Tier.TIER_4, jpHistory.getTier());
        assertEquals(Tier.TIER_4, taobao.getTier());
    }
}
