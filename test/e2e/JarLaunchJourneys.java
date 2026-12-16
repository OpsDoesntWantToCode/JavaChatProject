package e2e;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/**
 * Kiểm chứng khởi chạy thực tế cả 3 Fat JAR (Server.jar, Admin.jar, User.jar)
 * trong thư mục clean-room ngoài repo với cổng TCP tùy chỉnh.
 */
final class JarLaunchJourneys {
    private JarLaunchJourneys() {
    }

    static void verifyAllThreeJarsBoot(CleanRoomE2EHarness h) throws Exception {
        assertTrue(h.serverPort() != 8888, "Server clean-room phải chạy trên cổng tùy chỉnh khác 8888");
        verifyClientJarBoot(h.cleanRoomDir(), "Admin.jar");
        verifyClientJarBoot(h.cleanRoomDir(), "User.jar");
    }

    private static void verifyClientJarBoot(Path workDir, String jarName) throws Exception {
        String javaBin = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        Path stdout = workDir.resolve(jarName + "-boot-stdout.log");
        Path stderr = workDir.resolve(jarName + "-boot-stderr.log");
        ProcessBuilder pb = new ProcessBuilder(javaBin, "-Dfile.encoding=UTF-8", "-jar", jarName);
        pb.directory(workDir.toFile());
        pb.redirectOutput(stdout.toFile());
        pb.redirectError(stderr.toFile());
        Process proc = pb.start();
        try {
            boolean exitedEarly = proc.waitFor(4, TimeUnit.SECONDS);
            String errText = Files.isRegularFile(stderr) ? Files.readString(stderr, StandardCharsets.UTF_8) : "";
            assertFalse(exitedEarly, jarName + " thoát sớm với exitCode="
                    + (exitedEarly ? proc.exitValue() : -1) + ", stderr=" + errText);
            String lower = errText.toLowerCase(Locale.ROOT);
            assertFalse(lower.contains("exception")
                            || lower.contains("noclassdeffounderror")
                            || lower.contains("unsatisfiedlinkerror")
                            || lower.contains("could not find or load main class"),
                    jarName + " gặp lỗi khởi động trên stderr: " + errText);
        } finally {
            if (proc.isAlive()) {
                proc.destroy();
                if (!proc.waitFor(3, TimeUnit.SECONDS)) {
                    proc.destroyForcibly();
                }
            }
        }
    }
}
