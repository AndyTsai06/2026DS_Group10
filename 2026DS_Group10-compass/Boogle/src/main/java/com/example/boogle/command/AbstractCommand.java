package com.example.boogle.command;

import java.util.List;

import com.example.boogle.model.Node;

/**
 * Command Pattern：所有搜尋命令共同的介面。
 * 之後想新增功能（例如「依地區搜尋」），只要再寫一個子類別即可。
 */
public abstract class AbstractCommand {

    /** Facade 用這個代號找到對應的 Command。 */
    public abstract String getSignal();

    public abstract List<Node> execute(String query);
}
