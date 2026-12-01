package com.example.client.command;

import com.example.client.network.NetworkClient;

/** Host only (enforced by the server's proxy): saves a checkpoint of the round (Memento). */
public class SaveCheckpointCommand extends NetworkCommand {
    public SaveCheckpointCommand(NetworkClient networkClient) {
        super(networkClient, "SAVE");
    }
}
