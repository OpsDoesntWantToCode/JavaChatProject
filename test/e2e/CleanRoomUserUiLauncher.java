package e2e;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Khởi chạy {@link user.presentation.LiveUiWalkthroughRunner} trên {@link CleanRoomE2EHarness} cô lập
 * (DB {@code java_chat_e2e_test}, tuyệt đối không chạm {@code java_chat_db} thật) và xuất ảnh vào
 * {@code target/ui-verification/user/}.
 */
public final class CleanRoomUserUiLauncher {
    private CleanRoomUserUiLauncher() {
    }

    public static void main(String[] args) throws Exception {
        Path outDir = Path.of("target", "ui-verification", "user");
        Files.createDirectories(outDir);

        try (CleanRoomE2EHarness harness = CleanRoomE2EHarness.start(CleanRoomE2EHarness.ProviderMode.LOOPBACK)) {
            String javaBin = Path.of(System.getProperty("java.home"), "bin", "java").toString();
            String cp = System.getProperty("java.class.path");
            ProcessBuilder pb = new ProcessBuilder(
                    javaBin,
                    "-Dfile.encoding=UTF-8",
                    "-Dclient.config=" + harness.clientConfigPath().toAbsolutePath(),
                    "-Dwalkthrough.out.dir=" + outDir.toAbsolutePath(),
                    "-cp", cp,
                    "user.presentation.LiveUiWalkthroughRunner");
            pb.inheritIO();
            Process proc = pb.start();
            int exit = proc.waitFor();
            if (exit != 0) {
                throw new IllegalStateException("LiveUiWalkthroughRunner thoát với mã lỗi " + exit);
            }
            System.out.println("CLEAN_ROOM_USER_UI_OK -> " + outDir.toAbsolutePath());
        }
    }
}
