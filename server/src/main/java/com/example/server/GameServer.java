package com.example.server;

import com.example.server.model.ServerBomb;
import com.example.server.model.blocks.ServerBlock;
import com.example.server.model.ServerExplosion;
import com.example.server.model.ServerMapFactory;
import com.example.server.model.ServerMapTiles;
import com.example.server.model.GameIterator;
import com.example.server.model.ServerNpc;
import com.example.server.model.ServerPlayer;
import com.example.server.model.ai.NpcBehaviour;
import com.example.server.model.builder.NpcBuilder;
import com.example.server.model.builder.PlayerBuilder;
import com.example.server.network.GameStateData;
import com.example.server.network.GameStateMessage;
import com.example.server.network.PlayerInputMessage;
import com.example.server.network.PlayerJoinMessage;
import com.example.server.network.ServerResponseMessage;
import com.google.gson.Gson;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import com.example.server.model.ExtraBombPowerUp;
import com.example.server.model.BiggerBombPowerUp;
import com.example.server.model.FasterPowerUp;
import com.example.server.model.PowerUpHandler;
import com.example.server.model.IPowerUp;
import com.example.server.model.decorator.LoggingPowerUpDecorator;
import com.example.server.model.decorator.SafeApplyPowerUpDecorator;
import com.example.server.model.Portal;
import com.example.server.model.PortalAdapter;
import com.example.server.mediator.GameRoundMediator;
import com.example.server.mediator.GameEventMediator;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;

/**
 * Multiplayer Bomberman Game Server (Spring Component).
 * Manages game state, physics, and WebSocket client connections.
 * <p>
 * Proxy pattern — Real Subject: player requests reach this class only through
 * {@link com.example.server.proxy.GameServerProxy}, which enforces who may do what.
 */
@Component
public class GameServer implements CommandLineRunner, GameService {

    private static final GameLogger log = GameLogger.getInstance();

    @Value("${server.port:8080}")
    private int port = GameConstants.DEFAULT_PORT;

    private final Map<Integer, WebSocketSession> clientSessions = Collections.synchronizedMap(new LinkedHashMap<>());
private final Map<String, Integer> sessionIdToPlayerId = Collections.synchronizedMap(new HashMap<>());
    // Authoritative game state
    private ServerBlock[][] map;
    private final Map<Integer, ServerPlayer> players = Collections.synchronizedMap(new LinkedHashMap<>());
    private final List<ServerBomb> bombs = Collections.synchronizedList(new ArrayList<>());
    private final List<ServerExplosion> explosions = Collections.synchronizedList(new ArrayList<>());
    private final List<ServerNpc> npcs = Collections.synchronizedList(new ArrayList<>());
    private final PowerUpHandler powerUpHandler = new PowerUpHandler();

    /** Mediator that coordinates events between players, bombs, NPCs and powerups. */
    private GameRoundMediator gameMediator;

    private final ExecutorService executorService = Executors.newCachedThreadPool();
    private volatile boolean running = true;
    /** Starts in the lobby; the host's START moves it to PLAYING (see GameServerProxy). */
    private volatile GamePhase phase = GamePhase.LOBBY;
    private final Gson gson = new Gson();
    private final Random random = new Random();

    public GameServer() {
        this.map = ServerMapFactory.createDefaultMap();
        spawnNpcs();
        this.gameMediator = new GameRoundMediator(players, npcs, bombs, explosions, map, this::maybeSpawnPowerup);
        for (ServerNpc npc : npcs) npc.setMediator(gameMediator);
        powerUpHandler.setMediator(gameMediator);
    }

    public static void main(String[] args) {
        SpringApplication.run(ServerApplication.class, args);
    }

    @Override
    public void run(String... args) {
        log.info("Bomberman Game Server initialized with WebSocket endpoint: ws://localhost:" + port + "/ws/game");
        log.info("Waiting for players to connect (2-4 players required)...");

        // Start physics / game update loop. execute(), not submit(): submit()
        // captures a failure in a Future nobody reads, so any exception thrown
        // below would freeze the game for good without a word in the log.
        executorService.execute(this::gameLoop);

        // Start console interpreter on a daemon thread so it doesn't block JVM shutdown
        Thread consoleThread = new Thread(new com.example.server.interpreter.ConsoleInterpreter(this), "console-interpreter");
        consoleThread.setDaemon(true);
        consoleThread.start();
    }

    private void gameLoop() {
        long lastUpdateTime = System.currentTimeMillis();

        while (running) {
            try {
                long now = System.currentTimeMillis();
                long deltaMs = now - lastUpdateTime;

                if (deltaMs >= GameConstants.TICK_MS) {
                    // The lobby is frozen: players see the map but nothing moves or burns.
                    if (phase == GamePhase.PLAYING) {
                        updateGameState((int) deltaMs);
                    }
                    broadcastGameState();
                    lastUpdateTime = now;
                }

                Thread.sleep(GameConstants.TICK_MS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            } catch (RuntimeException e) {
                // One bad tick must not end the game for everyone.
                log.error("Error in game loop", e);
                lastUpdateTime = System.currentTimeMillis();
            }
        }
    }

    private void updateGameState(int deltaMs) {
        // Update bombs
        List<ServerBomb> detonated = new ArrayList<>();
        for (ServerBomb b : bombs) {
            if (b.tick(deltaMs)) {
                detonated.add(b);
            }
        }
    for (ServerBomb b : detonated) {
        b.explode();
        bombs.remove(b);
    }

        // Move NPCs before the fire is applied, so walking into a burning tile cannot
        // survive until the next tick. Each is handed the player it reacts to and
        // decides for itself what to do about it.
        for (ServerNpc npc : npcs) {
            npc.tick(deltaMs, map, nearestLivingPlayer(npc));
        }

        // Update explosions
        Iterator<ServerExplosion> it = explosions.iterator();
        while (it.hasNext()) {
            ServerExplosion ex = it.next();
            ex.tick(deltaMs);
            if (ex.isExpired()) {
                it.remove();
            }
        }

        // Burning tiles keep hurting whatever stands in them, so a character
        // that walks into a live explosion is caught by it too
        for (ServerExplosion ex : explosions) {
            gameMediator.applyExplosionDamage(ex);
        }

        checkNpcContact();
        collectPowerups();
    }

    /**
     * Drops a powerup on the tile a breakable wall was just destroyed on.
     */

    private void maybeSpawnPowerup(int tileX, int tileY) {
        if (powerUpHandler.getPowerUpCount() >= GameConstants.MAX_POWERUPS)
            return;

        if (random.nextDouble() >= GameConstants.POWERUP_DROP_CHANCE)
            return;

        IPowerUp powerUp = switch (random.nextInt(4)) {
            case 0 -> new ExtraBombPowerUp(tileX, tileY);
            case 1 -> new BiggerBombPowerUp(tileX, tileY);
            case 2 -> new FasterPowerUp(tileX, tileY);
            case 3 -> new PortalAdapter(new Portal(map, players.values(), npcs, bombs, explosions, random), tileX, tileY);
            default -> throw new IllegalStateException("Unknown PowerUp");
        };

        // Compose decorators at runtime so cross-cutting behavior stays outside concrete powerups.
        IPowerUp decoratedPowerUp = new SafeApplyPowerUpDecorator(
                new LoggingPowerUpDecorator(powerUp)
        );
        powerUpHandler.addPowerUp(decoratedPowerUp);

        log.info("Dropped PowerUp " + powerUp.getKindId()
                + " at " + tileX + "," + tileY);
    }


    /**
     * Players walk onto a powerup tile to collect it.
     */
    private void collectPowerups() {
        powerUpHandler.collectPowerUps(players.values());
    }

    /**
     * An NPC sharing a tile with a player takes it down with it.
     */
    private void checkNpcContact() {
        for (ServerNpc npc : npcs) {
            if (!npc.alive) continue;
            for (ServerPlayer p : players.values()) {
                if (p.alive && npc.overlaps(p)) {
                    // Route through mediator: NPC does not kill player directly
                    npc.contactWith(p);
                }
            }
        }
    }

    /**
     * Places a fresh NPC on a random free tile, away from the player spawns.
     * <p>
     * Personalities are dealt out in catalogue order, so a round always gets a
     * mix rather than three identical enemies.
     */
    private void spawnNpcs() {
        npcs.clear();
        for (int i = 0; i < GameConstants.NPC_COUNT; i++) {
            int[] spot = findFreeTile();
            if (spot == null) break;

            NpcBehaviour behaviour = NpcBehaviour.forIndex(i);
            ServerNpc npc = new NpcBuilder()
                    .id(i + 1)
                    .position(spot[0] * GameConstants.TILE_SIZE,
                            spot[1] * GameConstants.TILE_SIZE)
                    .color(GameConstants.NPC_COLORS[i % GameConstants.NPC_COLORS.length])
                    .moveSpeed(GameConstants.NPC_MOVE_SPEED)
                    .behaviour(behaviour)
                    .random(random)
                    .build();
            npcs.add(npc);
            npc.setMediator(gameMediator);
        }
    }

    /**
     * The living player an NPC reacts to: whichever is closest right now.
     * <p>
     * Reducing the player list to a single target here, rather than handing it
     * to the NPC, is what keeps the strategies from depending on how players
     * are stored.
     */
    private ServerPlayer nearestLivingPlayer(ServerNpc npc) {
        ServerPlayer nearest = null;
        long best = Long.MAX_VALUE;
        for (ServerPlayer p : players.values()) {
            if (!p.alive) continue;
            long dx = (long) p.x - npc.x;
            long dy = (long) p.y - npc.y;
            long distance = dx * dx + dy * dy;
            if (distance < best) {
                best = distance;
                nearest = p;
            }
        }
        return nearest;
    }

    private int[] findFreeTile() {
        for (int attempt = 0; attempt < GameConstants.NPC_SPAWN_ATTEMPTS; attempt++) {
            int x = 1 + random.nextInt(GameConstants.MAP_WIDTH - 2);
            int y = 1 + random.nextInt(GameConstants.MAP_HEIGHT - 2);
            if (!map[y][x].isPassable()) continue;
            if (tooCloseToPlayerSpawn(x, y)) continue;
            return new int[]{x, y};
        }
        return null;
    }

    /**
     * Keeps NPCs away from the tiles players spawn on, so nobody is caught
     * before the round has started.
     */
    private boolean tooCloseToPlayerSpawn(int x, int y) {
        for (int i = 0; i < GameConstants.MAX_PLAYERS; i++) {
            int dx = Math.abs(x - GameConstants.SPAWN_X[i]);
            int dy = Math.abs(y - GameConstants.SPAWN_Y[i]);
            if (dx <= GameConstants.NPC_SPAWN_CLEARANCE && dy <= GameConstants.NPC_SPAWN_CLEARANCE) {
                return true;
            }
        }
        return false;
    }

    private void broadcastGameState() {
        if (clientSessions.isEmpty()) {
            return;
        }

        GameStateData state = createGameStateData();
        GameStateMessage message = new GameStateMessage(state);
        String json = gson.toJson(message);
        TextMessage textMessage = new TextMessage(json);

        synchronized (clientSessions) {
            for (WebSocketSession session : clientSessions.values()) {
                if (session.isOpen()) {
                    try {
                        synchronized (session) {
                            session.sendMessage(textMessage);
                        }
                    } catch (IOException | IllegalStateException e) {
                        // IllegalStateException: closed between isOpen() and the send
                        log.error("Error sending state to session " + session.getId(), e);
                    }
                }
            }
        }
    }

    private GameStateData createGameStateData() {
        GameStateData data = new GameStateData();
        data.map = new int[map.length][map[0].length];

        // Convert map. The wire format is the TileType ordinal, so the blocks
        // carry their type rather than being described directly.
        GameIterator<ServerBlock> mapTiles = new ServerMapTiles(map).createIterator();
        while (mapTiles.hasNext()) {
            ServerBlock block = mapTiles.next();
            data.map[block.tileY()][block.tileX()] = block.tileType().ordinal();
        }

        // Convert players, bombs, and NPCs using SerializationVisitor
        com.example.server.model.visitor.SerializationVisitor visitor = new com.example.server.model.visitor.SerializationVisitor(data);
        for (ServerPlayer p : players.values()) {
            p.accept(visitor);
        }
        for (ServerBomb b : bombs) {
            b.accept(visitor);
        }
        for (ServerNpc npc : npcs) {
            npc.accept(visitor);
        }

        // HUD: how many bombs each player currently has on the map
        for (GameStateData.PlayerData pd : data.players) {
            ServerPlayer p = players.get(pd.playerId);
            if (p != null) pd.activeBombs = countBombsOf(p);
        }
        data.phase = phase.name();

        // Convert explosions
        for (ServerExplosion ex : explosions) {
            int[][] tiles = new int[ex.tiles.size()][2];
            for (int i = 0; i < ex.tiles.size(); i++) {
                tiles[i] = ex.tiles.get(i);
            }
            data.explosions.add(new GameStateData.ExplosionData(tiles, ex.remainingMs));
        }

        // Convert powerups
        for (IPowerUp powerup : powerUpHandler.getPowerUps()) {
            data.powerups.add(new GameStateData.PowerupData(
                    powerup.getKindId(),
                    powerup.tileX(),
                    powerup.tileY()
            ));
        }

        return data;
    }

    @Override
    public synchronized void handlePlayerJoin(WebSocketSession session, PlayerJoinMessage msg) {
        int playerId = allocatePlayerId();

        if (playerId == -1) {
            ServerResponseMessage response = new ServerResponseMessage(false, "Game is full (max 4 players)", -1);
            sendMessage(session, gson.toJson(response));
            return;
        }

        clientSessions.put(playerId, session);
        sessionIdToPlayerId.put(session.getId(), playerId);

        ServerPlayer player = new PlayerBuilder()
                .id(playerId)
                .name(msg.playerName)
                .position(GameConstants.SPAWN_X[playerId - 1] * GameConstants.TILE_SIZE,
                        GameConstants.SPAWN_Y[playerId - 1] * GameConstants.TILE_SIZE)
                .color(GameConstants.PLAYER_COLORS[playerId - 1])
                .build();
        players.put(playerId, player);
        player.setMediator(gameMediator);

        log.info("Player " + msg.playerName + " joined as Player #" + playerId);
        log.info("Connected players: " + clientSessions.size() + "/" + GameConstants.MAX_PLAYERS);

        ServerResponseMessage response = new ServerResponseMessage(
                true,
                "Welcome to Bomberman! You are Player #" + playerId,
                playerId
        );
        sendMessage(session, gson.toJson(response));
    }

    @Override
    public void handlePlayerInput(WebSocketSession session, PlayerInputMessage msg) {
        Integer playerId = sessionIdToPlayerId.get(session.getId());
        if (playerId == null || !players.containsKey(playerId)) {
            return;
        }

        ServerPlayer player = players.get(playerId);
        if (phase == GamePhase.LOBBY) {
            // Nothing happens in the lobby until the host starts the game
            if ("START".equals(msg.action)) startGame();
            return;
        }
        switch (msg.action) {
            case "UP" -> player.moveAssisted(0, -player.moveSpeed, map);
            case "DOWN" -> player.moveAssisted(0, player.moveSpeed, map);
            case "LEFT" -> player.moveAssisted(-player.moveSpeed, 0, map);
            case "RIGHT" -> player.moveAssisted(player.moveSpeed, 0, map);
            case "BOMB" -> placeBomb(player);
            case "RESET" -> resetGame();
            case "LOBBY" -> returnToLobby();
        }
    }

    @Override
    public synchronized void handleSessionClosed(WebSocketSession session) {
        Integer playerId = sessionIdToPlayerId.remove(session.getId());
        if (playerId != null) {
            players.remove(playerId);
            clientSessions.remove(playerId);
            log.info("Player #" + playerId + " disconnected. Connected: " + clientSessions.size());
            if (players.isEmpty() && phase != GamePhase.LOBBY) {
                returnToLobby();
            }
        }
    }

    private void sendMessage(WebSocketSession session, String json) {
        if (session != null && session.isOpen()) {
            try {
                synchronized (session) {
                    session.sendMessage(new TextMessage(json));
                }
            } catch (IOException e) {
                log.error("Error sending message", e);
            }
        }
    }

    private void placeBomb(ServerPlayer p) {
        if (!p.alive) return;
        int px = p.x;
        int py = p.y;
        int tileX = (px + GameConstants.TILE_SIZE / 2) / GameConstants.TILE_SIZE;
        int tileY = (py + GameConstants.TILE_SIZE / 2) / GameConstants.TILE_SIZE;

        // Check if bomb already exists on that tile
        for (ServerBomb b : bombs) {
            if (b.tileX == tileX && b.tileY == tileY) return;
        }

        // Respect the bomb limit the player currently has
        if (countBombsOf(p) >= p.maxBombs) return;

        bombs.add(new ServerBomb(tileX, tileY, GameConstants.BOMB_FUSE_MS, p.bombRadius, p.id));
        ServerBomb lastBomb = bombs.get(bombs.size() - 1);
        lastBomb.setMediator(gameMediator);
    }

    private int countBombsOf(ServerPlayer p) {
        int count = 0;
        for (ServerBomb b : bombs) {
            if (b.ownerId == p.id) {
                count++;
            }
        }
        return count;
    }

    public synchronized void resetGame() {
        map = ServerMapFactory.createDefaultMap();
        bombs.clear();
        explosions.clear();
        powerUpHandler.clear();
        spawnNpcs();
        // Re-create mediator so it holds the new map reference after reset
        this.gameMediator = new GameRoundMediator(players, npcs, bombs, explosions, map, this::maybeSpawnPowerup);
        for (ServerNpc npc : npcs) npc.setMediator(gameMediator);
        for (ServerPlayer p : players.values()) {
            p.reset();
            p.setMediator(gameMediator);
        }
        log.info("Game reset!");
    }

    /** The player id a session was given on join, or null if it has none. Used by GameServerProxy. */
    public Integer getPlayerIdForSession(String sessionId) {
        return sessionIdToPlayerId.get(sessionId);
    }

    /** Ids of every player currently in the game, in join order. Used by GameServerProxy. */
    public List<Integer> getPlayerIds() {
        synchronized (players) {
            return new ArrayList<>(players.keySet());
        }
    }

    public boolean isPlayerAlive(int playerId) {
        ServerPlayer p = players.get(playerId);
        return p != null && p.alive;
    }

    /** Starts a fresh round from the lobby. Does nothing if a round is already running. */
    public synchronized void startGame() {
        if (phase == GamePhase.PLAYING) return;
        resetGame();
        phase = GamePhase.PLAYING;
        log.info("Game started with " + players.size() + " player(s)!");
    }

    /** Ends the round and sends everyone back to the lobby with a fresh map. */
    public synchronized void returnToLobby() {
        resetGame();
        phase = GamePhase.LOBBY;
        log.info("Back to the lobby");
    }

    @Override
    public GamePhase getPhase() {
        return phase;
    }

    public int getActiveBombCount() {
        return bombs.size();
    }

    public String getNpcSummary() {
        if (npcs.isEmpty()) return "No NPCs.";
        StringBuilder sb = new StringBuilder();
        for (ServerNpc npc : npcs) {
            sb.append(String.format("  NPC #%d pos=(%d,%d) alive=%b behaviour=%s%n",
                    npc.id, npc.x, npc.y, npc.alive, npc.behaviour()));
        }
        return sb.toString();
    }

    public List<String> getAllGameObjectStats() {
        com.example.server.model.visitor.GameObjectStatsVisitor statsVisitor = new com.example.server.model.visitor.GameObjectStatsVisitor();
        for (ServerPlayer p : players.values()) p.accept(statsVisitor);
        for (ServerNpc n : npcs) n.accept(statsVisitor);
        for (ServerBomb b : bombs) b.accept(statsVisitor);
        return statsVisitor.getLines();
    }


    private synchronized int allocatePlayerId() {
        // Hand out the lowest free slot. A monotonic counter would lock the
        // game out for good once MAX_PLAYERS joins had happened, even with
        // nobody connected, and ids must stay within the spawn table anyway.
        for (int id = 1; id <= GameConstants.MAX_PLAYERS; id++) {
            if (!players.containsKey(id)) {
                return id;
            }
        }
        return -1; // Game full
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    @Override
    public int getPort() {
        return port;
    }

    @Override
    public int getConnectedPlayerCount() {
        return clientSessions.size();
    }

    @Override
    public int getMaxPlayers() {
        return GameConstants.MAX_PLAYERS;
    }

    @Override
    public List<Map<String, Object>> getPlayerSummaryList() {
        List<Map<String, Object>> list = new ArrayList<>();
        for (ServerPlayer p : players.values()) {
            Map<String, Object> info = new LinkedHashMap<>();
            info.put("id", p.id);
            info.put("name", p.name);
            info.put("x", p.x);
            info.put("y", p.y);
            info.put("alive", p.alive);
            info.put("color", p.colorHex);
            list.add(info);
        }
        return list;
    }

    @PreDestroy
    public void shutdown() {
        running = false;
        synchronized (clientSessions) {
            for (WebSocketSession session : clientSessions.values()) {
                if (session.isOpen()) {
                    try {
                        session.close();
                    } catch (IOException ignored) {
                    }
                }
            }
            clientSessions.clear();
            sessionIdToPlayerId.clear();
        }
        executorService.shutdown();
        try {
            executorService.awaitTermination(3, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.error("Interrupted while waiting for the executor to terminate", e);
        }
    }
}
