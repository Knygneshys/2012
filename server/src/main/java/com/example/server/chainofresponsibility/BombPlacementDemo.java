package com.example.server.chainofresponsibility;

import com.example.server.model.ServerPlayer;
import com.example.server.model.ServerBomb;
import com.example.server.GameConstants;

import java.util.ArrayList;
import java.util.List;

public class BombPlacementDemo
{
    public static void main(String[] args)
    {
        BombPlacementHandler aliveCheck = new AliveCheckHandler();
        BombPlacementHandler tileCheck = new TileOccupancyHandler();
        BombPlacementHandler limitCheck = new BombLimitHandler();
        BombPlacementHandler placement = new PlaceBombHandler();

        aliveCheck.setNext(tileCheck);
        tileCheck.setNext(limitCheck);
        limitCheck.setNext(placement);

        ServerPlayer player = new ServerPlayer(1, "TestPlayer", 0, 0, "#FF0000");
        player.setAlive(false);
        player.maxBombs = 2;

        List<ServerBomb> bombs = new ArrayList<>();
        BombPlacementRequest request = new BombPlacementRequest(player, 2, 3, bombs, null);

        boolean result = aliveCheck.handle(request);

        System.out.println("Test 1: Dead player");
        System.out.println("Result: " + result);
        System.out.println("Bomb count: " + bombs.size());


        System.out.println();

        player.setAlive(true);

        bombs.add(new ServerBomb(2, 3, GameConstants.BOMB_FUSE_MS, player.bombRadius, 2));

        request = new BombPlacementRequest(player, 2, 3, bombs, null);

        result = aliveCheck.handle(request);

        System.out.println("Test 2: Occupied tile");
        System.out.println("Result: " + result);
        System.out.println("Bomb count: " + bombs.size());


        System.out.println();

        bombs.clear();

        bombs.add(new ServerBomb(1, 1, GameConstants.BOMB_FUSE_MS, player.bombRadius, player.id));

        bombs.add(new ServerBomb(1, 2, GameConstants.BOMB_FUSE_MS, player.bombRadius, player.id));

        request = new BombPlacementRequest(player, 2, 3, bombs, null);

        result = aliveCheck.handle(request);

        System.out.println("Test 3: Bomb limit reached");
        System.out.println("Result: " + result);
        System.out.println("Bomb count: " + bombs.size());


        System.out.println();

        bombs.clear();

        bombs.add(new ServerBomb(1, 1, GameConstants.BOMB_FUSE_MS, player.bombRadius, player.id));

        bombs.add(new ServerBomb(1, 2, GameConstants.BOMB_FUSE_MS, player.bombRadius, 2));

        request = new BombPlacementRequest(player, 2, 3, bombs, null);

        result = aliveCheck.handle(request);

        System.out.println("Test 4: Successful bomb placement");
        System.out.println("Result: " + result);
        System.out.println("Bomb count: " + bombs.size());
    }
}