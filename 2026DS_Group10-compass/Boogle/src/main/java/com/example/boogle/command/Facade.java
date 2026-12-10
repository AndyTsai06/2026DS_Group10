package com.example.boogle.command;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;

import com.example.boogle.model.Node;

/**
 * Facade Pattern：給前端（Controller）一個統一的入口，
 * 依照 signal 找到對應的 Command 並執行。
 * Spring 預設每個 Bean 只會建立一個實例，所以不需要自己寫 Singleton。
 */
@Service
public class Facade {

    private final Map<String, AbstractCommand> commands = new HashMap<>();

    public Facade(List<AbstractCommand> commandList) {
        for (AbstractCommand command : commandList) {
            commands.put(command.getSignal(), command);
        }
    }

    public List<Node> execute(String signal, String query) {
        AbstractCommand command = commands.get(signal);
        if (command == null) {
            throw new IllegalArgumentException("Unknown command: " + signal);
        }
        return command.execute(query);
    }
}
