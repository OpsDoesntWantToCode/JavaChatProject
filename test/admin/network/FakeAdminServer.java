package admin.network;

import com.google.gson.Gson;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import shared.SocketRequest;

/** Server giả NDJSON cho test client Admin: mỗi request chạy kịch bản, trả 0..n dòng. */
final class FakeAdminServer implements AutoCloseable {
    /** Dòng đặc biệt: đóng socket thay vì ghi. */
    static final String CLOSE = "<close>";

    private final ServerSocket server;
    private final Function<SocketRequest, List<String>> script;
    private final Gson gson = new Gson();
    private final List<Socket> acceptedSockets = new CopyOnWriteArrayList<>();
    private final Object requestMonitor = new Object();
    final List<SocketRequest> requests = new CopyOnWriteArrayList<>();
    final AtomicInteger accepts = new AtomicInteger();

    FakeAdminServer(Function<SocketRequest, List<String>> script) throws IOException {
        this.server = new ServerSocket(0);
        this.script = script;
        Thread t = new Thread(this::acceptLoop, "fake-admin-accept");
        t.setDaemon(true);
        t.start();
    }

    int port() {
        return server.getLocalPort();
    }

    static String response(String action, String status, String error, String payloadJson) {
        return "{\"action\":" + (action == null ? "null" : "\"" + action + "\"")
                + ",\"status\":\"" + status + "\",\"error\":"
                + (error == null ? "null" : "\"" + error + "\"")
                + ",\"payload\":" + (payloadJson == null ? "null" : payloadJson) + "}";
    }

    static String ok(String action, String payloadJson) {
        return response(action, "SUCCESS", null, payloadJson);
    }

    boolean awaitRequests(int count) throws InterruptedException {
        long deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(2);
        synchronized (requestMonitor) {
            while (requests.size() < count) {
                long remainingMs = java.util.concurrent.TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime());
                if (remainingMs <= 0) {
                    return false;
                }
                requestMonitor.wait(remainingMs);
            }
            return true;
        }
    }

    private void acceptLoop() {
        try {
            while (!server.isClosed()) {
                Socket s = server.accept();
                acceptedSockets.add(s);
                accepts.incrementAndGet();
                Thread t = new Thread(() -> serve(s), "fake-admin-conn");
                t.setDaemon(true);
                t.start();
            }
        } catch (IOException ignored) {
            // server đóng
        }
    }

    private void serve(Socket s) {
        try (s;
             BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
             BufferedWriter out = new BufferedWriter(new OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = in.readLine()) != null) {
                SocketRequest req = gson.fromJson(line, SocketRequest.class);
                requests.add(req);
                synchronized (requestMonitor) {
                    requestMonitor.notifyAll();
                }
                for (String reply : script.apply(req)) {
                    if (CLOSE.equals(reply)) {
                        return;
                    }
                    out.write(reply);
                    out.write('\n');
                    out.flush();
                }
            }
        } catch (IOException ignored) {
            // client đóng
        } finally {
            acceptedSockets.remove(s);
        }
    }

    @Override
    public void close() throws IOException {
        for (Socket s : acceptedSockets) {
            try {
                s.close();
            } catch (IOException ignored) {
            }
        }
        acceptedSockets.clear();
        server.close();
    }
}
