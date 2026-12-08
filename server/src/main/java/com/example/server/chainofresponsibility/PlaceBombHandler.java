package com.example.server.chainofresponsibility;

import com.example.server.model.ServerBomb;
import com.example.server.model.ServerPlayer;
import com.example.server.GameConstants;


public class PlaceBombHandler extends BombPlacementHandler
{
    @Override
    public boolean handle(BombPlacementRequest request)
    {
        ServerPlayer player = request.getPlayer();

        ServerBomb bomb = new ServerBomb(request.getTileX(), request.getTileY(), GameConstants.BOMB_FUSE_MS, player.bombRadius, player.id);

        bomb.setMediator(request.getMediator());

        request.getBombs().add(bomb);

        return true;
    }
}