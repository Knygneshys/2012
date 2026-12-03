package com.example.server.model;

public class ShieldPowerUp extends ServerPowerup {
    public static final int SHIEL_KIND_ID = 4;
    public ShieldPowerUp(int tileX, int tileY)
    {
        super(Kind.SHIELD, tileX, tileY);
    }
    @Override
    public boolean applyTo(ServerPlayer player)
    {
        return player.collectShield();
    }
    @Override
    public int getKindId()
    {
        return SHIEL_KIND_ID;
    }
}
