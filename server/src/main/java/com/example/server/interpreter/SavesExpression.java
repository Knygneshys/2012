package com.example.server.interpreter;

import com.example.server.GameLogger;

import java.util.List;

/**
 * Terminal expression: lists the saved checkpoints, newest first.
 * Grammar: "saves"
 */
public class SavesExpression implements ConsoleExpression {
    private static final GameLogger log = GameLogger.getInstance();

    @Override
    public void interpret(ConsoleContext ctx) {
        List<String> lines = ctx.server.listCheckpoints();
        if (lines.isEmpty()) {
            log.info("[Console] No checkpoints saved this round.");
            return;
        }
        log.info("[Console] Checkpoints (newest first):");
        for (String line : lines) {
            log.info("  " + line);
        }
    }
}
