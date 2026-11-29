package server.network;

import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongConsumer;
import java.util.logging.Level;
import java.util.logging.Logger;
import shared.SocketResponse;

/**
 * Quản lý tập phiên người dùng đang online bằng ConcurrentHashMap.
 * Hỗ trợ đăng ký/hủy an toàn đa luồng, đẩy thông điệp realtime và ngắt phiên cưỡng bức.
 */
public final class SessionManager {
    private static final Logger LOGGER = Logger.getLogger(SessionManager.class.getName());

    private final ConcurrentHashMap<Long, ClientHandler> onlineUsers = new ConcurrentHashMap<>();
    private volatile LongConsumer onUserOnline;
    private volatile LongConsumer onUserOffline;

    public void setOnUserOnline(LongConsumer onUserOnline) {
        this.onUserOnline = onUserOnline;
    }

    public void setOnUserOffline(LongConsumer onUserOffline) {
        this.onUserOffline = onUserOffline;
    }

    public void register(long userId, ClientHandler handler) {
        Objects.requireNonNull(handler, "handler");
        ClientHandler previous = onlineUsers.put(userId, handler);
        if (previous != null && previous != handler) {
            previous.close();
            return;
        }
        if (previous == null) {
            notifySafely(onUserOnline, userId, "onUserOnline");
        }
    }

    public void unregister(long userId, ClientHandler handler) {
        if (handler == null) {
            return;
        }
        boolean removed = onlineUsers.remove(userId, handler);
        if (removed && !onlineUsers.containsKey(userId)) {
            notifySafely(onUserOffline, userId, "onUserOffline");
        }
    }

    public boolean isOnline(long userId) {
        return onlineUsers.containsKey(userId);
    }

    public boolean sendToUser(long userId, SocketResponse response) {
        if (response == null) {
            return false;
        }
        ClientHandler handler = onlineUsers.get(userId);
        return handler != null && handler.sendResponse(response);
    }

    public boolean forceDisconnect(long userId, SocketResponse reasonPush) {
        ClientHandler target = onlineUsers.remove(userId);
        if (target == null) {
            return false;
        }
        try {
            if (reasonPush != null) {
                target.sendResponse(reasonPush);
            }
        } finally {
            target.close();
            notifySafely(onUserOffline, userId, "onUserOffline");
        }
        return true;
    }

    public int onlineCount() {
        return onlineUsers.size();
    }

    public Set<Long> onlineUserIds() {
        return Set.copyOf(onlineUsers.keySet());
    }

    public void closeAll() {
        for (Long userId : onlineUserIds()) {
            ClientHandler handler = onlineUsers.remove(userId);
            if (handler != null) {
                handler.close();
            }
        }
    }

    private static void notifySafely(LongConsumer listener, long userId, String callbackName) {
        if (listener == null) {
            return;
        }
        try {
            listener.accept(userId);
        } catch (RuntimeException ex) {
            LOGGER.log(Level.WARNING, "Lỗi trong callback " + callbackName + " cho userId=" + userId, ex);
        }
    }
}
