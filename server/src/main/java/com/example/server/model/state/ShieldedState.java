package com.example.server.model.state;
import com.example.server.model.ServerPlayer;
import com.example.server.GameConstants;

public class ShieldedState implements  PlayerState {
    @Override
    public boolean isAlive()
    {
        return true;
    }
    @Override
    public void takeDamage(ServerPlayer player, String cause)
    {
        player.setState(new InvulnerableState(GameConstants.PLAYER_INVULNERABLE_MS));
    }
    @Override
    public boolean collectShield(ServerPlayer player)
    {
        return false;
    }
    @Override
    public void update(ServerPlayer player, int deltaMs)
    {

    }
}
