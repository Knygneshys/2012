package com.example.server.chainofresponsibility;

import com.example.server.model.ServerBomb;

public class TileOccupancyHandler extends BombPlacementHandler
{
    @Override
    public boolean handle(BombPlacementRequest request)
    {
        for (ServerBomb bomb : request.getBombs())
        {
            if (bomb.tileX == request.getTileX() && bomb.tileY == request.getTileY())
            {
                return false;
            }
        }

        return forward(request);
    }
}