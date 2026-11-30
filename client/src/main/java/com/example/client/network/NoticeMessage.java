package com.example.client.network;

/** A short message from the server to show on screen, e.g. "Checkpoint 2 saved". */
public class NoticeMessage extends GameMessage {
    public String message;

    public NoticeMessage() {
        super("NOTICE");
    }
}
