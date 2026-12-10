package com.example.boogle.ranking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.example.boogle.model.Node;
import com.example.boogle.model.Tier;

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
}
