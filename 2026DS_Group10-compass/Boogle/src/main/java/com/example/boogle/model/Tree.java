package com.example.boogle.model;

import java.util.ArrayList;
import java.util.List;

/**
 * 用樹狀結構管理搜尋結果中的 Node。
 * 第一版只有一層（每筆搜尋結果都是 root node）；
 * 之後做子網頁爬取時，可用 Node.addChild() 掛上子頁面。
 */
public class Tree {

    private final List<Node> rootNodes = new ArrayList<>();

    public void addNode(Node node) {
        rootNodes.add(node);
    }

    /** 以深度優先（pre-order）走訪，回傳所有節點。 */
    public List<Node> toList() {
        List<Node> result = new ArrayList<>();
        for (Node root : rootNodes) {
            collect(root, result);
        }
        return result;
    }

    private void collect(Node node, List<Node> out) {
        out.add(node);
        for (Node child : node.getChildren()) {
            collect(child, out);
        }
    }
}
