package com.example.server.model.state;
import com.example.server.model.ServerPlayer;

public interface PlayerState {
    boolean isAlive();
    void takeDamage(ServerPlayer player, String cause);
    boolean collectShield(ServerPlayer player);
    void update(ServerPlayer player, int deltaMs);
}
