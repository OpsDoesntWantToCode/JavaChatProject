package e2e;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import shared.dto.GroupCreateRequestDTO;
import shared.dto.GroupDTO;
import shared.dto.GroupMemberDTO;
import shared.dto.GroupMessageDTO;
import shared.dto.UserDTO;
import user.presentation.UserUiModel;

/**
 * Hành trình P0 cho Nhóm chat & Mã hóa Server-side AES-GCM (U12a–U12g).
 */
final class GroupCryptoJourneys {
    private GroupCryptoJourneys() {
    }

    static void createGroupValidationAndEncryptedAesGcmRoundTrip(CleanRoomE2EHarness h) throws Exception {
        try (E2eFixtures.UserSession c1 = E2eFixtures.openUser(h);
             E2eFixtures.UserSession c2 = E2eFixtures.openUser(h)) {
            E2eFixtures.registerAndLogin(c1, "g1");
            UserDTO u2 = E2eFixtures.registerAndLogin(c2, "g2");

            // Tạo nhóm 0 thành viên -> bị từ chối
            assertThrows(ExecutionException.class, () -> c1.api().createGroup(
                    new GroupCreateRequestDTO("Nhóm Rỗng", false, List.of())).get(8, TimeUnit.SECONDS));

            // Nhóm thường (không mã hóa)
            UserUiModel.GroupDetailResult plainGroup = c1.api().createGroup(
                    new GroupCreateRequestDTO("Nhóm Thường " + E2eFixtures.uid("p"), false, List.of(u2.username())))
                    .get(8, TimeUnit.SECONDS);
            assertFalse(plainGroup.group().encrypted());
            GroupMessageDTO plainMsg = c1.api().sendGroupMessage(plainGroup.group().id(), "Plain hello")
                    .get(8, TimeUnit.SECONDS);
            assertEquals("Plain hello", h.queryScalar("SELECT content FROM group_messages WHERE id = ?", plainMsg.id()));

            // Nhóm mã hóa AES-GCM
            UserUiModel.GroupDetailResult encGroup = c1.api().createGroup(
                    new GroupCreateRequestDTO("Nhóm Mật " + E2eFixtures.uid("e"), true, List.of(u2.username())))
                    .get(8, TimeUnit.SECONDS);
            GroupDTO g = encGroup.group();
            assertTrue(g.encrypted());
            assertEquals("t", h.queryScalar("SELECT is_encrypted FROM chat_groups WHERE id = ?", g.id()));
            assertNotNull(h.queryScalar("SELECT wrapped_encryption_key FROM chat_groups WHERE id = ?", g.id()));

            String secret = "Bí mật nhóm AES-GCM " + E2eFixtures.uid("s");
            GroupMessageDTO m1 = c1.api().sendGroupMessage(g.id(), secret).get(8, TimeUnit.SECONDS);
            GroupMessageDTO m2 = c1.api().sendGroupMessage(g.id(), secret).get(8, TimeUnit.SECONDS);
            assertEquals(secret, m1.content());
            GroupMessageDTO pushed = c2.awaitGroupMsg(m -> m.id() == m1.id(), Duration.ofSeconds(5));
            assertEquals(secret, pushed.content());

            // DB lưu ciphertext khác plaintext + IV 12-byte (16 ký tự Base64) khác nhau cho mỗi tin
            String dbContent1 = h.queryScalar("SELECT content FROM group_messages WHERE id = ?", m1.id());
            String dbIv1 = h.queryScalar("SELECT iv FROM group_messages WHERE id = ?", m1.id());
            String dbIv2 = h.queryScalar("SELECT iv FROM group_messages WHERE id = ?", m2.id());
            assertNotEquals(secret, dbContent1);
            assertEquals(16, dbIv1.length());
            assertEquals(16, dbIv2.length());
            assertNotEquals(dbIv1, dbIv2);

            // Lịch sử giải mã đúng cho thành viên
            List<GroupMessageDTO> hist = c2.api().getGroupHistory(g.id(), 20, null).get(8, TimeUnit.SECONDS);
            assertTrue(hist.stream().anyMatch(m -> m.id() == m1.id() && secret.equals(m.content())));
        }
    }

    static void renameAddAssignAdminAndRemoveRbac(CleanRoomE2EHarness h) throws Exception {
        try (E2eFixtures.UserSession c1 = E2eFixtures.openUser(h);
             E2eFixtures.UserSession c2 = E2eFixtures.openUser(h);
             E2eFixtures.UserSession c3 = E2eFixtures.openUser(h)) {
            UserDTO u1 = E2eFixtures.registerAndLogin(c1, "gr_a");
            UserDTO u2 = E2eFixtures.registerAndLogin(c2, "gr_b");
            UserDTO u3 = E2eFixtures.registerAndLogin(c3, "gr_c");

            GroupDTO group = c1.api().createGroup(
                    new GroupCreateRequestDTO("Nhóm Gốc", true, List.of(u2.username())))
                    .get(8, TimeUnit.SECONDS).group();

            // Đổi tên nhóm
            String renamedName = "Nhóm Đã Đổi " + E2eFixtures.uid("rn");
            GroupDTO renamed = c1.api().renameGroup(group.id(), renamedName).get(8, TimeUnit.SECONDS);
            assertEquals(renamedName, renamed.groupName());
            assertEquals(renamedName, h.queryScalar("SELECT group_name FROM chat_groups WHERE id = ?", group.id()));

            // Thêm thành viên u3
            GroupMemberDTO added = c1.api().addGroupMember(group.id(), u3.username()).get(8, TimeUnit.SECONDS);
            assertEquals(u3.id(), added.userId());

            // Thành viên thường (u2) KHÔNG được xóa thành viên khác (u3)
            assertThrows(ExecutionException.class,
                    () -> c2.api().removeGroupMember(group.id(), u3.id()).get(8, TimeUnit.SECONDS));

            // Gán quyền Admin cho u2 -> u2 xóa được u3
            GroupMemberDTO promoted = c1.api().assignGroupAdmin(group.id(), u2.id()).get(8, TimeUnit.SECONDS);
            assertTrue(promoted.admin());
            c2.api().removeGroupMember(group.id(), u3.id()).get(8, TimeUnit.SECONDS);

            // u3 bị xóa không còn xem được chi tiết / lịch sử nhóm
            assertThrows(ExecutionException.class,
                    () -> c3.api().getGroupHistory(group.id(), 20, null).get(8, TimeUnit.SECONDS));
            UserUiModel.GroupDetailResult detail = c1.api().getGroupDetail(group.id()).get(8, TimeUnit.SECONDS);
            assertEquals(2, detail.members().size());
            assertTrue(detail.members().stream().anyMatch(m -> m.userId() == u1.id() && m.admin()));
            assertTrue(detail.members().stream().anyMatch(m -> m.userId() == u2.id() && m.admin()));
        }
    }

    static void nonMemberBlockedAndLastAdminLeaveSuccession(CleanRoomE2EHarness h) throws Exception {
        try (E2eFixtures.UserSession c1 = E2eFixtures.openUser(h);
             E2eFixtures.UserSession c2 = E2eFixtures.openUser(h);
             E2eFixtures.UserSession outsider = E2eFixtures.openUser(h)) {
            E2eFixtures.registerAndLogin(c1, "gs_a");
            UserDTO u2 = E2eFixtures.registerAndLogin(c2, "gs_b");
            E2eFixtures.registerAndLogin(outsider, "gs_out");

            GroupDTO group = c1.api().createGroup(
                    new GroupCreateRequestDTO("Nhóm Kế Thừa", true, List.of(u2.username())))
                    .get(8, TimeUnit.SECONDS).group();

            // Người ngoài nhóm bị chặn đọc & gửi tin
            assertThrows(ExecutionException.class,
                    () -> outsider.api().getGroupHistory(group.id(), 20, null).get(8, TimeUnit.SECONDS));
            assertThrows(ExecutionException.class,
                    () -> outsider.api().sendGroupMessage(group.id(), "Intruder").get(8, TimeUnit.SECONDS));

            // Admin duy nhất (u1) rời nhóm -> u2 tự động được thăng Admin
            UserUiModel.GroupLeaveResult leave1 = c1.api().leaveGroup(group.id()).get(8, TimeUnit.SECONDS);
            assertEquals(u2.id(), leave1.promotedAdminUserId());
            assertEquals("t", h.queryScalar(
                    "SELECT is_admin FROM group_members WHERE group_id = ? AND user_id = ?", group.id(), u2.id()));
        }
    }
}
