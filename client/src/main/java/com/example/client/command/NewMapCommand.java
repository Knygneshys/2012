package com.example.client.command;

import com.example.client.network.NetworkClient;

/** Host only (enforced by the server's proxy): restarts the round on a new random map. */
public class NewMapCommand extends NetworkCommand {
    public NewMapCommand(NetworkClient networkClient) {
        super(networkClient, "NEWMAP");
    }
}
