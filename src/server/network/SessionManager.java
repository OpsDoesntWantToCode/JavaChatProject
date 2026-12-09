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
 * Tách riêng phiên User chat và Admin để Admin.jar không làm nhiễu presence hay cướp PUSH_*,
 * đồng thời đảm bảo thứ tự callback online/offline an toàn đa luồng.
 */
public final class SessionManager {
    private static final Logger LOGGER = Logger.getLogger(SessionManager.class.getName());
    private static final int STRIPE_COUNT = 64;

    private final ConcurrentHashMap<Long, ClientHandler> onlineUsers = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Long, ClientHandler> onlineAdmins = new ConcurrentHashMap<>();
    private final Object[] presenceStripes = createStripes();
    private volatile LongConsumer onUserOnline;
    private volatile LongConsumer onUserOffline;

    private static Object[] createStripes() {
        Object[] arr = new Object[STRIPE_COUNT];
        for (int i = 0; i < STRIPE_COUNT; i++) {
            arr[i] = new Object();
        }
        return arr;
    }

    private Object stripeFor(long userId) {
        return presenceStripes[(int) (Math.floorMod(userId, STRIPE_COUNT))];
    }

    public void setOnUserOnline(LongConsumer onUserOnline) {
        this.onUserOnline = onUserOnline;
    }

    public void setOnUserOffline(LongConsumer onUserOffline) {
        this.onUserOffline = onUserOffline;
    }

    public void register(long userId, ClientHandler handler) {
        register(userId, false, handler);
    }

    public void register(long userId, boolean adminSession, ClientHandler handler) {
        boolean shouldNotify = registerWithoutNotify(userId, adminSession, handler);
        if (shouldNotify && !adminSession) {
            notifyOnlineIfCurrent(userId, handler);
        }
    }

    /**
     * Đăng ký handler vào bảng phiên nhưng chưa phát sự kiện {@code onUserOnline},
     * giúp {@link ClientHandler} kiểm tra lại trạng thái ACTIVE và gửi xong {@code AUTH_LOGIN} trước khi broadcast.
     */
    public boolean registerWithoutNotify(long userId, boolean adminSession, ClientHandler handler) {
        Objects.requireNonNull(handler, "handler");
        if (adminSession) {
            ClientHandler previous = onlineAdmins.put(userId, handler);
            if (previous != null && previous != handler) {
                previous.close();
            }
            return false;
        }
        ClientHandler previous;
        synchronized (stripeFor(userId)) {
            previous = onlineUsers.put(userId, handler);
        }
        if (previous != null && previous != handler) {
            previous.close();
            return false;
        }
        return previous == null;
    }

    public void notifyOnlineIfCurrent(long userId, ClientHandler handler) {
        synchronized (stripeFor(userId)) {
            if (onlineUsers.get(userId) == handler) {
                notifySafely(onUserOnline, userId, "onUserOnline");
            }
        }
    }

    public void unregister(long userId, ClientHandler handler) {
        unregister(userId, false, handler, true);
    }

    public void unregister(long userId, boolean adminSession, ClientHandler handler) {
        unregister(userId, adminSession, handler, true);
    }

    public void unregisterSilent(long userId, boolean adminSession, ClientHandler handler) {
        unregister(userId, adminSession, handler, false);
    }

    private void unregister(long userId, boolean adminSession, ClientHandler handler, boolean notifyOffline) {
        if (handler == null) {
            return;
        }
        if (adminSession) {
            onlineAdmins.remove(userId, handler);
            return;
        }
        synchronized (stripeFor(userId)) {
            boolean removed = onlineUsers.remove(userId, handler);
            if (notifyOffline && removed && !onlineUsers.containsKey(userId)) {
                notifySafely(onUserOffline, userId, "onUserOffline");
            }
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
        ClientHandler userTarget;
        synchronized (stripeFor(userId)) {
            userTarget = onlineUsers.remove(userId);
            if (userTarget != null) {
                try {
                    if (reasonPush != null) {
                        userTarget.sendResponse(reasonPush);
                    }
                } finally {
                    userTarget.close();
                    notifySafely(onUserOffline, userId, "onUserOffline");
                }
            }
        }
        ClientHandler adminTarget = onlineAdmins.remove(userId);
        if (adminTarget != null) {
            try {
                if (reasonPush != null) {
                    adminTarget.sendResponse(reasonPush);
                }
            } finally {
                adminTarget.close();
            }
        }
        return userTarget != null || adminTarget != null;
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
        for (Long adminId : Set.copyOf(onlineAdmins.keySet())) {
            ClientHandler handler = onlineAdmins.remove(adminId);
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
