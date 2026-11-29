package server;

/**
 * Điểm khởi chạy độc lập cho Server.jar (Main-Class trong META-INF/MANIFEST.MF).
 */
public final class ServerLauncher {
    private ServerLauncher() {
    }

    public static void main(String[] args) {
        ServerApplication.main(args);
    }
}
