package com.example.server;

import com.example.server.model.ServerBomb;
import com.example.server.model.BombIterator;
import com.example.server.model.blocks.ServerBlock;
import com.example.server.model.ServerExplosion;
import com.example.server.model.MapSeed;
import com.example.server.model.ServerMapFactory;
import com.example.server.model.ServerMapTiles;
import com.example.server.model.GameIterator;
import com.example.server.model.ServerNpc;
import com.example.server.model.ServerPlayer;
import com.example.server.model.PlayerIterator;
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
import com.example.server.model.ShieldPowerUp;
import com.example.server.mediator.GameRoundMediator;
import com.example.server.mediator.GameEventMediator;
import com.example.server.memento.CheckpointHistory;
import com.example.server.memento.GameMemento;
import com.example.server.network.NoticeMessage;
import com.example.server.chainofresponsibility.BombPlacementHandler;
import com.example.server.chainofresponsibility.BombPlacementRequest;
import com.example.server.chainofresponsibility.AliveCheckHandler;
import com.example.server.chainofresponsibility.TileOccupancyHandler;
import com.example.server.chainofresponsibility.BombLimitHandler;
import com.example.server.chainofresponsibility.PlaceBombHandler;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;

/**
 * Multiplayer Bomberman Game Server (Spring Component).
 * Manages game state, physics, and WebSocket client connections.
 * <p>
 * Proxy pattern — Real Subject: player requests reach this class only through
 * {@link com.example.server.proxy.GameServerProxy}, which enforces who may do what.
 * <p>
 * Memento pattern — Originator: {@link #createMemento(String)} captures the
 * round's state in an opaque {@link GameMemento} and {@link #restore(GameMemento)}
 * puts it back. {@link CheckpointHistory} (the caretaker) keeps them.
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
    /** Memento caretaker: the round-start snapshot and the host's checkpoints. */
    private final CheckpointHistory checkpoints = new CheckpointHistory();
    /** What the current map was generated from: walls, NPC spawns and hidden powerups. */
    private MapSeed mapSeed = MapSeed.random();
    private final Gson gson = new Gson();
    private final Random random = new Random();
    private final BombPlacementHandler bombPlacementChain;

    public GameServer() {
        this.map = ServerMapFactory.createMap(mapSeed);
        spawnNpcs();
        this.gameMediator = new GameRoundMediator(players, npcs, bombs, explosions, map, this::maybeSpawnPowerup);
        for (ServerNpc npc : npcs) npc.setMediator(gameMediator);
        powerUpHandler.setMediator(gameMediator);

        BombPlacementHandler aliveCheck = new AliveCheckHandler();
        BombPlacementHandler tileCheck = new TileOccupancyHandler();
        BombPlacementHandler limitCheck = new BombLimitHandler();
        BombPlacementHandler placement = new PlaceBombHandler();

        aliveCheck.setNext(tileCheck);
        tileCheck.setNext(limitCheck);
        limitCheck.setNext(placement);

        this.bombPlacementChain = aliveCheck;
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
                        // Same lock as createMemento / restore / resetGame, so a
                        // snapshot is never taken or applied halfway through a tick.
                        synchronized (this) {
                            updateGameState((int) deltaMs);
                        }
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

        for (ServerPlayer player : players.values())
        {
            player.update(deltaMs);
        }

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
        // Decided by the map's seed and this tile only, so a wall hides the same
        // powerup every time the map is played, whatever order walls go in.
        // There is deliberately no "at most N on the map" check: that made drops
        // depend on how quickly players had collected the earlier ones.
        int kind = mapSeed.powerUpKindAt(tileX, tileY);
        if (kind < 0)
            return;

        IPowerUp powerUp = createPowerUp(kind, tileX, tileY);
        powerUpHandler.addPowerUp(powerUp);

        log.info("Dropped PowerUp " + powerUp.getKindId()
                + " at " + tileX + "," + tileY);
    }

    /**
     * Builds a decorated powerup of the given kind id (the same id sent to
     * clients). Shared by random drops and by {@link #restore(GameMemento)}.
     */
    private IPowerUp createPowerUp(int kindId, int tileX, int tileY) {
        IPowerUp powerUp = switch (kindId) {
            case 0 -> new ExtraBombPowerUp(tileX, tileY);
            case 1 -> new BiggerBombPowerUp(tileX, tileY);
            case 2 -> new FasterPowerUp(tileX, tileY);
            case PortalAdapter.PORTAL_KIND_ID -> new PortalAdapter(new Portal(map, players.values(), npcs, bombs, explosions, random), tileX, tileY);
            case ShieldPowerUp.SHIEL_KIND_ID -> new ShieldPowerUp(tileX, tileY);
            default -> throw new IllegalStateException("Unknown PowerUp " + kindId);
        };

        // Compose decorators at runtime so cross-cutting behavior stays outside concrete powerups.
        return new SafeApplyPowerUpDecorator(
                new LoggingPowerUpDecorator(powerUp)
        );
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
            if (!npc.isAlive()) continue;
            for (ServerPlayer p : players.values()) {
                if (p.isAlive() && npc.overlaps(p)) {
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
        Random spawnRandom = mapSeed.npcSpawnRandom();   // same map, same spawn points
        for (int i = 0; i < GameConstants.NPC_COUNT; i++) {
            int[] spot = findFreeTile(spawnRandom);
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
            if (!p.isAlive()) continue;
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

    private int[] findFreeTile(Random spawnRandom) {
        for (int attempt = 0; attempt < GameConstants.NPC_SPAWN_ATTEMPTS; attempt++) {
            int x = 1 + spawnRandom.nextInt(GameConstants.MAP_WIDTH - 2);
            int y = 1 + spawnRandom.nextInt(GameConstants.MAP_HEIGHT - 2);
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
        data.mapSeed = mapSeed.value();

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
            case "RESET" -> restartRound();
            case "NEWMAP" -> newMap();
            case "LOBBY" -> returnToLobby();
            case "SAVE" -> saveCheckpoint(null);
            case "LOAD" -> {
                if (!loadCheckpoint(null)) {
                    sendMessage(session, gson.toJson(new NoticeMessage("No checkpoint saved yet (F5 saves one)")));
                }
            }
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
            } catch (IOException | IllegalStateException e) {
                // IllegalStateException: closed between isOpen() and the send
                log.error("Error sending message", e);
            }
        }
    }

    private synchronized void placeBomb(ServerPlayer p) {
        int px = p.x;
        int py = p.y;
        int tileX = (px + GameConstants.TILE_SIZE / 2) / GameConstants.TILE_SIZE;
        int tileY = (py + GameConstants.TILE_SIZE / 2) / GameConstants.TILE_SIZE;

        BombPlacementRequest request = new BombPlacementRequest(p, tileX, tileY, bombs, gameMediator);
        bombPlacementChain.handle(request);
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

    /** Rebuilds the round on a brand new map (fresh random seed). */
    public synchronized void resetGame() {
        resetGame(MapSeed.random());
    }

    /** Rebuilds the round on the map for {@code seed}. */
    private synchronized void resetGame(MapSeed seed) {
        mapSeed = seed;
        map = ServerMapFactory.createMap(seed);
        bombs.clear();
        explosions.clear();
        powerUpHandler.clear();
        spawnNpcs();
        for (ServerPlayer p : players.values()) {
            p.reset();
        }
        rewireMediator();

        // A brand new map: snapshots of the old one no longer apply.
        checkpoints.clear();
        if (phase == GamePhase.PLAYING) {
            checkpoints.setRoundStart(createMemento("Round start"));
        }
        log.info("Game reset! Map seed " + mapSeed);
    }

    /**
     * Re-creates the mediator so it holds the current map and lists, and hands
     * it to every colleague. Needed whenever the map array is replaced.
     */
    private void rewireMediator() {
        this.gameMediator = new GameRoundMediator(players, npcs, bombs, explosions, map, this::maybeSpawnPowerup);
        for (ServerNpc npc : npcs) npc.setMediator(gameMediator);
        for (ServerPlayer p : players.values()) p.setMediator(gameMediator);
        synchronized (bombs) {
            for (ServerBomb b : bombs) b.setMediator(gameMediator);
        }
        powerUpHandler.setMediator(gameMediator);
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
        return p != null && p.isAlive();
    }

    /** Starts a fresh round from the lobby. Does nothing if a round is already running. */
    public synchronized void startGame() {
        if (phase == GamePhase.PLAYING) return;
        resetGame(mapSeed);   // the map shown in the lobby, rebuilt fresh
        phase = GamePhase.PLAYING;
        checkpoints.setRoundStart(createMemento("Round start"));
        log.info("Game started with " + players.size() + " player(s)!");
    }

    // -------------------------------------------------------------------------
    // Memento pattern — Originator
    // -------------------------------------------------------------------------

    /**
     * Restarts the round on the <b>same map</b> by restoring the snapshot taken
     * when it started. Falls back to a fresh map if there is none.
     */
    public synchronized void restartRound() {
        Optional<GameMemento> start = checkpoints.roundStart();
        if (start.isEmpty()) {
            resetGame();
            return;
        }
        restore(start.get());
        broadcastNotice("Round restarted");
        log.info("Round restarted from its starting snapshot");
    }

    /**
     * Starts the round again on a <b>new random map</b> (new walls, new NPC
     * spawn points) without going through the lobby. The way out when the same
     * map keeps ending the same way, e.g. an NPC that spawns next to a player.
     * Checkpoints of the old map are dropped and a new round-start snapshot is
     * taken, so Restart then replays this new map.
     */
    public synchronized void newMap() {
        if (phase != GamePhase.PLAYING) return;
        resetGame();   // PLAYING, so this also records the new round-start snapshot
        broadcastNotice("New map (seed " + mapSeed + ")");
        log.info("New map started, seed " + mapSeed);
    }

    /**
     * Switches to the map for a given seed, e.g. to replay a map someone liked.
     * In the lobby it becomes the map Start will play; during a round it
     * restarts the round on that map.
     */
    public synchronized void useSeed(long seed) {
        resetGame(new MapSeed(seed));
        broadcastNotice("Map seed " + mapSeed);
        log.info("Switched to map seed " + mapSeed);
    }

    @Override
    public long getMapSeed() {
        return mapSeed.value();
    }

    /**
     * Saves the current moment as a checkpoint.
     *
     * @param label name for it, or null for the next "Checkpoint N"
     * @return the label it was saved under
     */
    public synchronized String saveCheckpoint(String label) {
        String name = (label == null || label.isBlank()) ? checkpoints.takeNextCheckpointLabel() : label.trim();
        checkpoints.push(createMemento(name));
        broadcastNotice(name + " saved");
        log.info("[Memento] Saved \"" + name + "\"");
        return name;
    }

    /**
     * Loads a checkpoint.
     *
     * @param selector its number or label, or null for the latest one
     * @return false when there is no such checkpoint
     */
    public synchronized boolean loadCheckpoint(String selector) {
        Optional<GameMemento> wanted = selector == null ? checkpoints.latest() : checkpoints.find(selector);
        if (wanted.isEmpty()) return false;
        restore(wanted.get());
        broadcastNotice("Loaded " + wanted.get().label());
        log.info("[Memento] Loaded \"" + wanted.get().label() + "\"");
        return true;
    }

    /** The saved checkpoints, newest first, as "label (age)" lines. */
    public List<String> listCheckpoints() {
        long now = System.currentTimeMillis();
        List<String> lines = new ArrayList<>();
        for (GameMemento m : checkpoints.checkpoints()) {
            lines.add(m.label() + "  (" + (now - m.createdAt()) / 1000 + " s ago)");
        }
        return lines;
    }

    /**
     * Captures the round's state. The returned object is opaque to everyone
     * but this class: callers only see the narrow {@link GameMemento}.
     */
    public synchronized GameMemento createMemento(String label) {
        // Blocks are immutable (destroying one swaps in a new object), so copying
        // the grid rows is a full copy of the map.
        ServerBlock[][] mapCopy = new ServerBlock[map.length][];
        for (int y = 0; y < map.length; y++) mapCopy[y] = map[y].clone();

        List<Snapshot.PlayerState> playerStates = new ArrayList<>();
        synchronized (players) {
            for (ServerPlayer p : players.values()) {
                playerStates.add(new Snapshot.PlayerState(p.id, p.x, p.y, p.isAlive(), p.moveSpeed, p.maxBombs, p.bombRadius));
            }
        }
        List<Snapshot.NpcState> npcStates = new ArrayList<>();
        synchronized (npcs) {
            for (ServerNpc n : npcs) {
                npcStates.add(new Snapshot.NpcState(n.id, n.x, n.y, n.isAlive(), n.moveSpeed, n.colorHex, n.behaviour()));
            }
        }
        List<Snapshot.BombState> bombStates = new ArrayList<>();
        synchronized (bombs) {
            for (ServerBomb b : bombs) {
                bombStates.add(new Snapshot.BombState(b.tileX, b.tileY, b.remainingMs, b.radius, b.ownerId));
            }
        }
        // Powerups are recorded as (kind, tile) and rebuilt on restore: the
        // Portal one holds references to the live lists, so it cannot be copied.
        List<Snapshot.PowerUpState> powerUpStates = new ArrayList<>();
        for (IPowerUp p : powerUpHandler.getPowerUps()) {
            powerUpStates.add(new Snapshot.PowerUpState(p.getKindId(), p.tileX(), p.tileY()));
        }
        return new Snapshot(label, System.currentTimeMillis(), phase, mapSeed, mapCopy,
                playerStates, npcStates, bombStates, powerUpStates);
    }

    /**
     * Puts the game back to a snapshot made by {@link #createMemento(String)}.
     * Players who joined after it was taken go back to their spawn point.
     */
    public synchronized void restore(GameMemento memento) {
        if (!(memento instanceof Snapshot s)) {
            throw new IllegalArgumentException("Not a memento of this game: " + memento);
        }

        // Copy again, so the same snapshot can be restored more than once.
        ServerBlock[][] restoredMap = new ServerBlock[s.map.length][];
        for (int y = 0; y < s.map.length; y++) restoredMap[y] = s.map[y].clone();
        map = restoredMap;
        mapSeed = s.seed;   // so walls destroyed after the restore hide the same powerups as before

        explosions.clear();

        synchronized (players) {
            for (ServerPlayer p : players.values()) {
                Snapshot.PlayerState saved = s.playerState(p.id);
                if (saved == null) {
                    p.reset();
                    continue;
                }
                p.x = saved.x();
                p.y = saved.y();
                p.setAlive(saved.alive());
                p.moveSpeed = saved.moveSpeed();
                p.maxBombs = saved.maxBombs();
                p.bombRadius = saved.bombRadius();
            }
        }

        synchronized (npcs) {
            npcs.clear();
            for (Snapshot.NpcState n : s.npcs) {
                ServerNpc npc = new NpcBuilder()
                        .id(n.id())
                        .position(n.x(), n.y())
                        .color(n.colorHex())
                        .moveSpeed(n.moveSpeed())
                        .behaviour(n.behaviour())
                        .random(random)
                        .build();
                npc.setAlive(n.alive());
                npcs.add(npc);
            }
        }

        synchronized (bombs) {
            bombs.clear();
            for (Snapshot.BombState b : s.bombs) {
                bombs.add(new ServerBomb(b.tileX(), b.tileY(), b.remainingMs(), b.radius(), b.ownerId()));
            }
        }

        // map is already the restored one, so Portal powerups get the right map
        powerUpHandler.clear();
        for (Snapshot.PowerUpState p : s.powerUps) {
            powerUpHandler.addPowerUp(createPowerUp(p.kindId(), p.tileX(), p.tileY()));
        }

        phase = s.phase;
        rewireMediator();
    }

    /**
     * Memento pattern — Memento, <b>wide interface</b>.
     * <p>
     * Private to the originator: only {@code GameServer} can create one or read
     * its fields. Everyone else, including {@link CheckpointHistory}, holds it
     * as a {@link GameMemento} and sees only its label and time. All fields are
     * final and hold copies or immutable values, so a stored snapshot can never
     * change after it is taken.
     */
    private static final class Snapshot implements GameMemento {
        record PlayerState(int id, int x, int y, boolean alive, int moveSpeed, int maxBombs, int bombRadius) {}
        record NpcState(int id, int x, int y, boolean alive, int moveSpeed, String colorHex, NpcBehaviour behaviour) {}
        record BombState(int tileX, int tileY, int remainingMs, int radius, int ownerId) {}
        record PowerUpState(int kindId, int tileX, int tileY) {}

        private final String label;
        private final long createdAt;
        private final GamePhase phase;
        private final MapSeed seed;
        private final ServerBlock[][] map;
        private final List<PlayerState> players;
        private final List<NpcState> npcs;
        private final List<BombState> bombs;
        private final List<PowerUpState> powerUps;

        private Snapshot(String label, long createdAt, GamePhase phase, MapSeed seed, ServerBlock[][] map,
                         List<PlayerState> players, List<NpcState> npcs,
                         List<BombState> bombs, List<PowerUpState> powerUps) {
            this.label = label;
            this.createdAt = createdAt;
            this.phase = phase;
            this.seed = seed;
            this.map = map;
            this.players = List.copyOf(players);
            this.npcs = List.copyOf(npcs);
            this.bombs = List.copyOf(bombs);
            this.powerUps = List.copyOf(powerUps);
        }

        private PlayerState playerState(int playerId) {
            for (PlayerState p : players) {
                if (p.id() == playerId) return p;
            }
            return null;
        }

        @Override
        public String label() {
            return label;
        }

        @Override
        public long createdAt() {
            return createdAt;
        }

        @Override
        public String toString() {
            return "GameMemento[" + label + "]";
        }
    }

    /** Sends a short on-screen message to every connected player. */
    private void broadcastNotice(String message) {
        String json = gson.toJson(new NoticeMessage(message));
        List<WebSocketSession> sessions;
        synchronized (clientSessions) {
            sessions = new ArrayList<>(clientSessions.values());
        }
        for (WebSocketSession session : sessions) {
            sendMessage(session, json);
        }
    }

    /** Ends the round and sends everyone back to the lobby with a fresh map. */
    public synchronized void returnToLobby() {
        phase = GamePhase.LOBBY;   // first, so resetGame() takes no round-start snapshot
        resetGame();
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
                    npc.id, npc.x, npc.y, npc.isAlive(), npc.behaviour()));
        }
        return sb.toString();
    }

    public List<String> getAllGameObjectStats() {
        com.example.server.model.visitor.GameObjectStatsVisitor statsVisitor = new com.example.server.model.visitor.GameObjectStatsVisitor();
        GameIterator<ServerPlayer> playerIterator = new PlayerIterator(players);
        while (playerIterator.hasNext()) playerIterator.next().accept(statsVisitor);
        for (ServerNpc n : npcs) n.accept(statsVisitor);
        GameIterator<ServerBomb> bombIterator = new BombIterator(bombs);
        while (bombIterator.hasNext()) bombIterator.next().accept(statsVisitor);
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
            info.put("alive", p.isAlive());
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
