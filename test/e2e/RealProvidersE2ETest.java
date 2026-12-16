package e2e;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.api.extension.TestWatcher;
import shared.dto.LlmSuggestRequestDTO;
import shared.dto.LlmSuggestResponseDTO;
import shared.dto.RegisterRequestDTO;
import shared.dto.UserDTO;

/**
 * Kiểm thử tích hợp thật với Gmail SMTP & LLM API cấu hình trong {@code server.properties} cục bộ.
 * Bật bằng: {@code mvn test -Dtest=RealProvidersE2ETest -De2e.excludedGroups= -De2e.realProviders=true}.
 */
@Tag("e2e-full")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@EnabledIfSystemProperty(named = "e2e.realProviders", matches = "true")
class RealProvidersE2ETest {
    private CleanRoomE2EHarness harness;

    @RegisterExtension
    final TestWatcher failureArtifactDumper = new TestWatcher() {
        @Override
        public void testFailed(ExtensionContext context, Throwable cause) {
            if (harness != null) {
                harness.dumpFailureArtifacts("RealProviders_" + context.getDisplayName(), cause);
            }
        }
    };

    @BeforeAll
    void startRealHarness() throws Exception {
        harness = CleanRoomE2EHarness.start(CleanRoomE2EHarness.ProviderMode.REAL);
    }

    @AfterAll
    void stopRealHarness() {
        if (harness != null) {
            harness.close();
        }
    }

    @Test
    void realLlmSuggestsVietnameseRepliesWithConfiguredModel() throws Exception {
        try (E2eFixtures.UserSession user = E2eFixtures.openUser(harness)) {
            E2eFixtures.registerAndLogin(user, "real_llm");

            LlmSuggestResponseDTO polite = user.api().suggestLlm(new LlmSuggestRequestDTO(
                    "toi gui bao cao tre nha",
                    "Lịch sự hơn",
                    "Trưởng nhóm: Nhớ gửi báo cáo trước 8 giờ tối nay nhé.")).get(30, TimeUnit.SECONDS);
            assertFalse(polite.suggestionText().isBlank(), "LLM thật phải trả về nội dung gợi ý");
            assertNotEquals(CleanRoomE2EHarness.DEFAULT_LLM_REPLY, polite.suggestionText());
            assertEquals(harness.baseServerConfig().llm().model(), polite.modelUsed());

            LlmSuggestResponseDTO concise = user.api().suggestLlm(new LlmSuggestRequestDTO(
                    "Mình xin phép cập nhật là phần kiểm thử đã gần xong rồi ạ.",
                    "Ngắn gọn",
                    null)).get(30, TimeUnit.SECONDS);
            assertFalse(concise.suggestionText().isBlank());
            assertEquals(harness.baseServerConfig().llm().model(), concise.modelUsed());
        }
    }

    @Test
    void realGmailSmtpSendsPasswordResetEmail() throws Exception {
        String recipient = System.getProperty(
                "e2e.realEmail", harness.baseServerConfig().mail().senderEmail());
        assertFalse(recipient == null || recipient.isBlank(),
                "Thiếu email nhận thật (mail.sender.email hoặc -De2e.realEmail)");

        String uname = E2eFixtures.uid("real_mail");
        try (E2eFixtures.UserSession user = E2eFixtures.openUser(harness)) {
            UserDTO created = user.api().register(new RegisterRequestDTO(
                    uname, "Kiểm Thử Email Thật", "TP.HCM", "2004-01-01", "MALE",
                    recipient, E2eFixtures.DEFAULT_PASS)).get(10, TimeUnit.SECONDS);
            String oldHash = harness.queryScalar("SELECT password_hash FROM users WHERE id = ?", created.id());

            user.api().forgotPassword(recipient).get(30, TimeUnit.SECONDS);

            String newHash = harness.queryScalar("SELECT password_hash FROM users WHERE id = ?", created.id());
            assertNotEquals(oldHash, newHash);
            assertThrows(ExecutionException.class,
                    () -> user.api().login(uname, E2eFixtures.DEFAULT_PASS).get(8, TimeUnit.SECONDS));

            // Đảm bảo redactSecrets che hết bí mật cấu hình
            String sample = "pw=" + harness.baseServerConfig().mail().senderPassword()
                    + " key=" + harness.baseServerConfig().llm().apiKey();
            String redacted = harness.redactSecrets(sample);
            assertFalse(redacted.contains(harness.baseServerConfig().mail().senderPassword()));
            assertFalse(redacted.contains(harness.baseServerConfig().llm().apiKey()));

            System.out.println("[MANUAL_VERIFY] 1 email khôi phục mật khẩu thật đã gửi tới "
                    + maskEmail(recipient) + "; hãy mở Gmail để xác nhận.");
        }
    }

    private static String maskEmail(String email) {
        int at = email.indexOf('@');
        if (at <= 2) {
            return "***" + (at >= 0 ? email.substring(at) : "");
        }
        return email.substring(0, 2) + "***" + email.substring(at);
    }
}
