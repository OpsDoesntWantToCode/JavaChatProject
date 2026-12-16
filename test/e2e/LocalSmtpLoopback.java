package e2e;

import jakarta.mail.BodyPart;
import jakarta.mail.Multipart;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Máy chủ SMTP loopback tối giản (chỉ dùng JDK stdlib + Jakarta Mail có sẵn)
 * để kiểm thử khép kín luồng quên mật khẩu trong bộ hồi quy E2E mà không spam Gmail thật.
 */
public final class LocalSmtpLoopback implements AutoCloseable {
    public record CapturedEmail(String rcptTo, String subject, String bodyUtf8) {
    }

    private final ServerSocket serverSocket;
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
    private final List<CapturedEmail> captured = new CopyOnWriteArrayList<>();
    private volatile boolean running = true;

    public LocalSmtpLoopback() throws IOException {
        this.serverSocket = new ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"));
        executor.submit(this::acceptLoop);
    }

    public int port() {
        return serverSocket.getLocalPort();
    }

    public void clear() {
        captured.clear();
    }

    public CapturedEmail awaitEmailFor(String rcptTo, Duration timeout) throws InterruptedException {
        String target = rcptTo == null ? "" : rcptTo.trim().toLowerCase(Locale.ROOT);
        long deadline = System.nanoTime() + timeout.toNanos();
        while (System.nanoTime() < deadline) {
            for (int i = captured.size() - 1; i >= 0; i--) {
                CapturedEmail email = captured.get(i);
                if (email.rcptTo().toLowerCase(Locale.ROOT).contains(target)) {
                    return email;
                }
            }
            Thread.sleep(25);
        }
        throw new AssertionError("Timeout (" + timeout.toMillis() + "ms) chờ email SMTP loopback tới " + rcptTo);
    }

    private void acceptLoop() {
        while (running && !serverSocket.isClosed()) {
            try {
                Socket client = serverSocket.accept();
                executor.submit(() -> handleConnection(client));
            } catch (IOException ex) {
                if (running) {
                    break;
                }
            }
        }
    }

    private void handleConnection(Socket socket) {
        try (socket;
             BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.ISO_8859_1));
             PrintWriter out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.ISO_8859_1), true)) {
            out.print("220 localhost LocalSmtpLoopback ready\r\n");
            out.flush();

            String rcpt = "";
            String line;
            while ((line = in.readLine()) != null) {
                String upper = line.toUpperCase(Locale.ROOT);
                if (upper.startsWith("EHLO") || upper.startsWith("HELO")) {
                    out.print("250-localhost\r\n250 OK\r\n");
                } else if (upper.startsWith("MAIL FROM:")) {
                    out.print("250 OK\r\n");
                } else if (upper.startsWith("RCPT TO:")) {
                    rcpt = extractAddress(line.substring("RCPT TO:".length()));
                    out.print("250 OK\r\n");
                } else if (upper.equals("DATA")) {
                    out.print("354 Start mail input; end with <CRLF>.<CRLF>\r\n");
                    out.flush();
                    ByteArrayOutputStream raw = new ByteArrayOutputStream();
                    String dataLine;
                    while ((dataLine = in.readLine()) != null) {
                        if (".".equals(dataLine)) {
                            break;
                        }
                        // Un-stuff SMTP dot-stuffing (leading ".." -> ".")
                        if (dataLine.startsWith("..")) {
                            dataLine = dataLine.substring(1);
                        }
                        raw.write(dataLine.getBytes(StandardCharsets.ISO_8859_1));
                        raw.write('\r');
                        raw.write('\n');
                    }
                    CapturedEmail email = parseMime(rcpt, raw.toByteArray());
                    captured.add(email);
                    out.print("250 OK queued\r\n");
                } else if (upper.equals("NOOP") || upper.equals("RSET")) {
                    out.print("250 OK\r\n");
                } else if (upper.equals("QUIT")) {
                    out.print("221 Bye\r\n");
                    out.flush();
                    break;
                } else {
                    out.print("250 OK\r\n");
                }
                out.flush();
            }
        } catch (Exception ignored) {
        }
    }

    private static String extractAddress(String raw) {
        String s = raw == null ? "" : raw.trim();
        int lt = s.indexOf('<');
        int gt = s.indexOf('>');
        if (lt >= 0 && gt > lt) {
            return s.substring(lt + 1, gt).trim();
        }
        return s;
    }

    private static CapturedEmail parseMime(String rcpt, byte[] rawBytes) throws Exception {
        Session session = Session.getInstance(new Properties());
        MimeMessage msg = new MimeMessage(session, new ByteArrayInputStream(rawBytes));
        String subject = msg.getSubject() == null ? "" : msg.getSubject();
        String body = extractText(msg.getContent());
        return new CapturedEmail(rcpt, subject, body);
    }

    private static String extractText(Object content) throws Exception {
        if (content instanceof String s) {
            return s;
        }
        if (content instanceof Multipart mp) {
            for (int i = 0; i < mp.getCount(); i++) {
                BodyPart part = mp.getBodyPart(i);
                String text = extractText(part.getContent());
                if (!text.isBlank()) {
                    return text;
                }
            }
        }
        return content == null ? "" : content.toString();
    }

    @Override
    public void close() {
        running = false;
        try {
            serverSocket.close();
        } catch (IOException ignored) {
        }
        executor.shutdownNow();
    }
}
