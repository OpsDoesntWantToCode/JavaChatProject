package e2e;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import shared.dto.RegisterRequestDTO;
import shared.dto.UpdateProfileRequestDTO;
import shared.dto.UserDTO;
import user.network.UserSocketException;

/**
 * Hành trình P0 cho User Auth & Hồ sơ (U1–U5):
 * Đăng ký, trùng lặp, đăng nhập, lỗi trạng thái, cập nhật hồ sơ, đổi mật khẩu, quên mật khẩu SMTP loopback.
 */
final class AuthJourneys {
    private AuthJourneys() {
    }

    static void registerAndDuplicateGuards(CleanRoomE2EHarness h) throws Exception {
        String uname = E2eFixtures.uid("u1");
        String email = uname + "@example.test";
        try (E2eFixtures.UserSession s = E2eFixtures.openUser(h)) {
            UserDTO created = s.api().register(new RegisterRequestDTO(
                    uname, "Nguyễn Minh Khôi", "Quận 1, TP.HCM", "2004-05-15", "MALE", email, E2eFixtures.DEFAULT_PASS))
                    .get(8, TimeUnit.SECONDS);
            assertEquals(uname, created.username());
            assertEquals("ACTIVE", h.queryScalar("SELECT status FROM users WHERE id = ?", created.id()));
            assertEquals("Nguyễn Minh Khôi", h.queryScalar("SELECT full_name FROM users WHERE id = ?", created.id()));

            // Trùng username -> bị từ chối
            ExecutionException dupUser = assertThrows(ExecutionException.class, () -> s.api().register(
                    new RegisterRequestDTO(uname, "Khac", null, null, null, E2eFixtures.uid("alt") + "@example.test",
                            E2eFixtures.DEFAULT_PASS)).get(8, TimeUnit.SECONDS));
            assertTrue(dupUser.getCause() instanceof UserSocketException);

            // Trùng email ACTIVE (khác hoa thường) -> bị từ chối
            ExecutionException dupEmail = assertThrows(ExecutionException.class, () -> s.api().register(
                    new RegisterRequestDTO(E2eFixtures.uid("u1b"), "Khac", null, null, null,
                            email.toUpperCase(), E2eFixtures.DEFAULT_PASS)).get(8, TimeUnit.SECONDS));
            assertTrue(dupEmail.getCause() instanceof UserSocketException);
        }
    }

    static void loginErrorPathsAndActivityIdempotency(CleanRoomE2EHarness h) throws Exception {
        String uname = E2eFixtures.uid("u5");
        try (E2eFixtures.UserSession s = E2eFixtures.openUser(h)) {
            UserDTO created = s.api().register(new RegisterRequestDTO(
                    uname, "Login Guard", null, null, null, uname + "@example.test", E2eFixtures.DEFAULT_PASS))
                    .get(8, TimeUnit.SECONDS);

            // Sai mật khẩu -> không ghi login_history / activity_logs
            ExecutionException wrongPw = assertThrows(ExecutionException.class,
                    () -> s.api().login(uname, "Wrong@999").get(8, TimeUnit.SECONDS));
            assertTrue(wrongPw.getCause() instanceof UserSocketException);
            assertEquals("0", h.queryScalar("SELECT COUNT(*) FROM login_history WHERE user_id = ?", created.id()));

            // Seed LOCKED & DELETED bị từ chối
            ExecutionException lockedErr = assertThrows(ExecutionException.class,
                    () -> s.api().login("ngoc.vo", "User@123").get(8, TimeUnit.SECONDS));
            assertTrue(lockedErr.getCause().getMessage().contains("khóa"));
            ExecutionException deletedErr = assertThrows(ExecutionException.class,
                    () -> s.api().login("dung.do", "User@123").get(8, TimeUnit.SECONDS));
            assertFalse(deletedErr.getCause().getMessage().isBlank());

            // Đăng nhập đúng -> ghi đúng 1 login_history & 1 activity_logs
            UserDTO loggedIn = s.api().login(uname, E2eFixtures.DEFAULT_PASS).get(8, TimeUnit.SECONDS);
            assertTrue(loggedIn.online());
            assertEquals("1", h.queryScalar("SELECT COUNT(*) FROM login_history WHERE user_id = ?", created.id()));
            assertEquals("1", h.queryScalar("SELECT COUNT(*) FROM activity_logs WHERE user_id = ?", created.id()));

            // Đăng nhập lại trên cùng session_id UUID -> activity_logs không đếm trùng
            s.api().login(uname, E2eFixtures.DEFAULT_PASS).get(8, TimeUnit.SECONDS);
            assertEquals("1", h.queryScalar("SELECT COUNT(*) FROM activity_logs WHERE user_id = ?", created.id()));
            s.api().logout().get(8, TimeUnit.SECONDS);
        }
    }

    static void updateProfilePersistsAcrossRelogin(CleanRoomE2EHarness h) throws Exception {
        String uname = E2eFixtures.uid("u2");
        try (E2eFixtures.UserSession s = E2eFixtures.openUser(h)) {
            E2eFixtures.registerAndLogin(s, uname);

            UserDTO updated = s.api().updateProfile(new UpdateProfileRequestDTO(
                    "Trần Thị Bảo Ngọc", "Đà Nẵng", "2002-11-20", "FEMALE")).get(8, TimeUnit.SECONDS);
            assertEquals("Trần Thị Bảo Ngọc", updated.fullName());
            assertEquals("Đà Nẵng", updated.address());
            assertEquals("2002-11-20", updated.dobIso());
            assertEquals("FEMALE", updated.gender());

            s.api().logout().get(8, TimeUnit.SECONDS);
            UserDTO relogin = s.api().login(updated.username(), E2eFixtures.DEFAULT_PASS).get(8, TimeUnit.SECONDS);
            assertEquals("Trần Thị Bảo Ngọc", relogin.fullName());
            assertEquals("Đà Nẵng", relogin.address());
            assertEquals("2002-11-20", relogin.dobIso());
            assertEquals("FEMALE", relogin.gender());
            s.api().logout().get(8, TimeUnit.SECONDS);
        }
    }

    static void changePasswordWrongAndRightOld(CleanRoomE2EHarness h) throws Exception {
        try (E2eFixtures.UserSession s = E2eFixtures.openUser(h)) {
            UserDTO u = E2eFixtures.registerAndLogin(s, "u4");

            // Sai mật khẩu cũ -> bị từ chối
            assertThrows(ExecutionException.class,
                    () -> s.api().changePassword("WrongOld@1", "NewPass@99").get(8, TimeUnit.SECONDS));

            // Đổi mật khẩu thành công -> cũ bị chặn, mới đăng nhập được
            s.api().changePassword(E2eFixtures.DEFAULT_PASS, "NewPass@99").get(8, TimeUnit.SECONDS);
            s.api().logout().get(8, TimeUnit.SECONDS);

            assertThrows(ExecutionException.class,
                    () -> s.api().login(u.username(), E2eFixtures.DEFAULT_PASS).get(8, TimeUnit.SECONDS));
            UserDTO ok = s.api().login(u.username(), "NewPass@99").get(8, TimeUnit.SECONDS);
            assertEquals(u.id(), ok.id());
            s.api().logout().get(8, TimeUnit.SECONDS);
        }
    }

    static void forgotPasswordLoopbackRoundTrip(CleanRoomE2EHarness h) throws Exception {
        String uname = E2eFixtures.uid("u3");
        String email = uname + "@example.test";
        try (E2eFixtures.UserSession s = E2eFixtures.openUser(h)) {
            UserDTO created = s.api().register(new RegisterRequestDTO(
                    uname, "Nguyễn Văn Thử", "Hà Nội", "2001-01-10", "MALE", email, E2eFixtures.DEFAULT_PASS))
                    .get(8, TimeUnit.SECONDS);
            String oldHash = h.queryScalar("SELECT password_hash FROM users WHERE id = ?", created.id());

            // Email không tồn tại -> từ chối rõ ràng
            assertThrows(ExecutionException.class,
                    () -> s.api().forgotPassword("khong_ton_tai_" + uname + "@example.test").get(8, TimeUnit.SECONDS));

            h.smtpLoopback().clear();
            s.api().forgotPassword(email).get(8, TimeUnit.SECONDS);

            LocalSmtpLoopback.CapturedEmail mail = h.smtpLoopback().awaitEmailFor(email, Duration.ofSeconds(8));
            assertTrue(mail.bodyUtf8().contains("Nguyễn Văn Thử"),
                    "Body UTF-8 phải giữ nguyên tên tiếng Việt: " + mail.bodyUtf8());
            String newRawPw = E2eFixtures.extractResetPassword(mail.bodyUtf8());
            String newHash = h.queryScalar("SELECT password_hash FROM users WHERE id = ?", created.id());
            assertNotEquals(oldHash, newHash);

            // Mật khẩu cũ bị từ chối; mật khẩu mới từ email đăng nhập thành công
            assertThrows(ExecutionException.class,
                    () -> s.api().login(uname, E2eFixtures.DEFAULT_PASS).get(8, TimeUnit.SECONDS));
            UserDTO ok = s.api().login(uname, newRawPw).get(8, TimeUnit.SECONDS);
            assertEquals(created.id(), ok.id());
            s.api().logout().get(8, TimeUnit.SECONDS);
        }
    }
}
