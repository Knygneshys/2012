package com.example.server.chainofresponsibility;

import com.example.server.model.ServerBomb;

public class BombLimitHandler extends BombPlacementHandler
{
    @Override
    public boolean handle(BombPlacementRequest request)
    {
        int count = 0;

        for (ServerBomb bomb : request.getBombs())
        {
            if (bomb.ownerId == request.getPlayer().id)
            {
                count++;
            }
        }

        if (count >= request.getPlayer().maxBombs)
        {
            return false;
        }

        return forward(request);
    }
}