package com.example.server;

import com.example.server.network.PlayerInputMessage;
import com.example.server.network.PlayerJoinMessage;
import org.springframework.web.socket.WebSocketSession;

import java.util.List;
import java.util.Map;

/**
 * Proxy pattern — Subject.
 * <p>
 * Exactly the operations the outside world (through {@link GameFacade}) may
 * perform on the game, and nothing more: every way in is either checked by the
 * proxy (the player requests) or harmless (the status getters).
 * {@link GameServer} is the real subject that does the work;
 * {@link com.example.server.proxy.GameServerProxy} implements the same
 * interface and decides whether a request is allowed through to it.
 * <p>
 * Privileged operations such as {@code resetGame()} are deliberately not here.
 * Players reach them only as actions inside {@link #handlePlayerInput}, which
 * the proxy guards; the trusted server console calls them on
 * {@link GameServer} directly.
 */
public interface GameService {

    void handlePlayerJoin(WebSocketSession session, PlayerJoinMessage msg);

    void handlePlayerInput(WebSocketSession session, PlayerInputMessage msg);

    void handleSessionClosed(WebSocketSession session);

    GamePhase getPhase();

    /** Seed the current map was generated from. */
    long getMapSeed();

    boolean isRunning();

    int getPort();

    int getConnectedPlayerCount();

    int getMaxPlayers();

    List<Map<String, Object>> getPlayerSummaryList();
}
