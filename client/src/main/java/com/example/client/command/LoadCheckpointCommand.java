package com.example.client.command;

import com.example.client.network.NetworkClient;

/** Host only (enforced by the server's proxy): loads the latest checkpoint (Memento). */
public class LoadCheckpointCommand extends NetworkCommand {
    public LoadCheckpointCommand(NetworkClient networkClient) {
        super(networkClient, "LOAD");
    }
}
