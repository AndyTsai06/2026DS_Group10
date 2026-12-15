package com.example.boogle.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 用樹狀結構管理搜尋結果中的 Node（對應課程 HW6 WebTree）。
 * 每筆搜尋結果是一個 root node，透過 Node.addChild() 掛上爬取到的子網頁，
 * 並以 Postorder Traversal（後序走訪）由下往上累加子網頁加權分數。
 */
public class Tree {

    private final List<Node> rootNodes = new ArrayList<>();

    public void addNode(Node node) {
        rootNodes.add(node);
    }

    public List<Node> getRootNodes() {
        return Collections.unmodifiableList(rootNodes);
    }

    /** 以深度優先（pre-order）走訪，回傳所有節點。 */
    public List<Node> toList() {
        List<Node> result = new ArrayList<>();
        for (Node root : rootNodes) {
            collect(root, result);
        }
        return result;
    }

    /**
     * Postorder Traversal（後序走訪）：先算完所有子節點，再把子節點的正向分數
     * 乘上 childWeight（並限制上限 subpageCap）累加回父節點。
     */
    public void computeSubpageScores(double childWeight, double subpageCap) {
        for (Node root : rootNodes) {
            accumulatePostOrder(root, childWeight, subpageCap);
        }
    }

    private double accumulatePostOrder(Node node, double childWeight, double subpageCap) {
        double childBonusSum = 0.0;
        for (Node child : node.getChildren()) {
            double childTotal = accumulatePostOrder(child, childWeight, subpageCap);
            if (childTotal > 0) {
                childBonusSum += childTotal * childWeight;
            }
        }
        double cappedBonus = round1(Math.min(childBonusSum, subpageCap));
        node.setSubpageScore(cappedBonus);
        double total = round1(node.getOwnScore() + cappedBonus);
        node.setScore(total);
        return total;
    }

    private void collect(Node node, List<Node> out) {
        out.add(node);
        for (Node child : node.getChildren()) {
            collect(child, out);
        }
    }

    private double round1(double v) {
        return Math.round(v * 10.0) / 10.0;
    }
}
