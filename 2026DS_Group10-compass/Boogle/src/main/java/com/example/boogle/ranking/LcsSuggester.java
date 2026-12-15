package com.example.boogle.ranking;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * 基於課程 HW10 演算法「最長共同子序列（Longest Common Subsequence, LCS）」的相似詞推薦器。
 * 當使用者打錯字（例如「富土山」「沖純」）或搜尋某個地區／景觀時，
 * 用動態規劃計算查詢詞與日本自然景點詞庫的 LCS 相似度，推薦最相近的關鍵字。
 */
public class LcsSuggester {

    private static final double MIN_SIMILARITY = 0.42;

    private record ScoredCandidate(String candidate, double similarity, int lcs, int index) {
    }

    /**
     * 計算兩個字串的 LCS（Longest Common Subsequence）長度（動態規劃）。
     * DP 表格大小為 (a.length() + 1) x (b.length() + 1)，時間複雜度 O(m * n)。
     */
    public static int lcsLength(String a, String b) {
        if (a == null || b == null || a.isEmpty() || b.isEmpty()) {
            return 0;
        }
        int m = a.length();
        int n = b.length();
        int[][] dp = new int[m + 1][n + 1];

        for (int i = 1; i <= m; i++) {
            char ca = a.charAt(i - 1);
            for (int j = 1; j <= n; j++) {
                if (ca == b.charAt(j - 1)) {
                    dp[i][j] = dp[i - 1][j - 1] + 1;
                } else {
                    dp[i][j] = Math.max(dp[i - 1][j], dp[i][j - 1]);
                }
            }
        }
        return dp[m][n];
    }

    /**
     * 從詞庫找出與 query 最相似的推薦關鍵字（不含與 query 完全相同的詞）。
     *
     * @param query          使用者輸入的搜尋字串
     * @param maxSuggestions 最多回傳幾筆推薦
     */
    public List<String> suggest(String query, int maxSuggestions) {
        if (query == null || query.isBlank() || maxSuggestions <= 0) {
            return List.of();
        }
        String normQuery = normalize(query);
        if (normQuery.isEmpty()) {
            return List.of();
        }

        List<ScoredCandidate> scored = new ArrayList<>();
        List<String> candidates = KeywordDictionary.SUGGESTION_CANDIDATES;

        for (int i = 0; i < candidates.size(); i++) {
            String candidate = candidates.get(i);
            String normCand = normalize(candidate);
            if (normCand.equals(normQuery)) {
                continue;
            }
            int lcs = lcsLength(normQuery, normCand);
            if (lcs == 0) {
                continue;
            }
            // 正規化相似度：2 * LCS / (lenA + lenB)；若查詢詞完整出現在候選詞中額外加權
            double dice = (2.0 * lcs) / (normQuery.length() + normCand.length());
            double containment = (double) lcs / normQuery.length();
            double similarity = Math.max(dice, containment >= 1.0 ? 0.65 + 0.35 * dice : dice);

            if (similarity >= MIN_SIMILARITY) {
                scored.add(new ScoredCandidate(candidate, similarity, lcs, i));
            }
        }

        scored.sort(Comparator
                .comparingDouble(ScoredCandidate::similarity).reversed()
                .thenComparing(Comparator.comparingInt(ScoredCandidate::lcs).reversed())
                .thenComparingInt(ScoredCandidate::index));

        List<String> out = new ArrayList<>();
        for (int i = 0; i < Math.min(maxSuggestions, scored.size()); i++) {
            out.add(scored.get(i).candidate());
        }
        return out;
    }

    private String normalize(String s) {
        return s.toLowerCase(Locale.ROOT).replaceAll("[\\s,，、;；+]+", "");
    }
}
