package com.example.server.network;

/** A short message for players to see on screen, e.g. "Checkpoint 2 saved". */
public class NoticeMessage extends GameMessage {
    public String message;

    public NoticeMessage() {
        super("NOTICE");
    }

    public NoticeMessage(String message) {
        super("NOTICE");
        this.message = message;
    }
}
