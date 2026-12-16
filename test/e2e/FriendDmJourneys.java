package e2e;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import shared.dto.DirectMessageDTO;
import shared.dto.FriendRequestDTO;
import shared.dto.GlobalSearchHitDTO;
import shared.dto.SpamReportDTO;
import shared.dto.UserDTO;
import user.presentation.UserUiModel;

/**
 * Hành trình P0 cho Bạn bè, Block, Chat 1-1 realtime/offline, Xóa tin 1 phía, Tìm kiếm & Báo cáo Spam (U6–U11).
 */
final class FriendDmJourneys {
    private FriendDmJourneys() {
    }

    static void friendRequestRejectAcceptFilterAndUnfriend(CleanRoomE2EHarness h) throws Exception {
        try (E2eFixtures.UserSession alice = E2eFixtures.openUser(h);
             E2eFixtures.UserSession bob = E2eFixtures.openUser(h)) {
            UserDTO a = E2eFixtures.registerAndLogin(alice, "f_al");
            UserDTO b = E2eFixtures.registerAndLogin(bob, "f_bo");

            // Gửi lời mời lần 1 -> Bob từ chối
            FriendRequestDTO req1 = alice.api().sendFriendRequest(b.id()).get(8, TimeUnit.SECONDS);
            bob.awaitFriendRequest(r -> r.requestId() == req1.requestId(), Duration.ofSeconds(5));
            List<FriendRequestDTO> filteredReqs = bob.api().listFriendRequests(a.username()).get(8, TimeUnit.SECONDS);
            assertTrue(filteredReqs.stream().anyMatch(r -> r.requestId() == req1.requestId()));

            UserUiModel.FriendRespondResult rejected = bob.api().respondFriendRequest(req1.requestId(), false)
                    .get(8, TimeUnit.SECONDS);
            assertFalse(rejected.friendshipCreated());
            assertTrue(bob.api().listFriendRequests(null).get(8, TimeUnit.SECONDS).stream()
                    .noneMatch(r -> r.requestId() == req1.requestId()));

            // Gửi lại -> Bob đồng ý
            FriendRequestDTO req2 = alice.api().sendFriendRequest(b.id()).get(8, TimeUnit.SECONDS);
            UserUiModel.FriendRespondResult accepted = bob.api().respondFriendRequest(req2.requestId(), true)
                    .get(8, TimeUnit.SECONDS);
            assertTrue(accepted.friendshipCreated());

            // Lọc theo tên thấy nhau; lọc từ khóa không khớp trả rỗng
            assertTrue(alice.api().listFriends(b.username()).get(8, TimeUnit.SECONDS).stream()
                    .anyMatch(u -> u.id() == b.id()));
            assertTrue(alice.api().listFriends("khong_co_ai_" + a.id()).get(8, TimeUnit.SECONDS).isEmpty());

            // Hủy kết bạn -> biến mất khỏi danh sách bạn bè & DB
            assertTrue(alice.api().unfriend(b.id()).get(8, TimeUnit.SECONDS));
            assertTrue(alice.api().listFriends(null).get(8, TimeUnit.SECONDS).stream()
                    .noneMatch(u -> u.id() == b.id()));
            long lo = Math.min(a.id(), b.id());
            long hi = Math.max(a.id(), b.id());
            assertEquals("0", h.queryScalar(
                    "SELECT COUNT(*) FROM friendships WHERE user_id_1 = ? AND user_id_2 = ?", lo, hi));
        }
    }

    static void onlineListAndSearchExcludesBlocker(CleanRoomE2EHarness h) throws Exception {
        try (E2eFixtures.UserSession alice = E2eFixtures.openUser(h);
             E2eFixtures.UserSession bob = E2eFixtures.openUser(h)) {
            UserDTO a = E2eFixtures.registerAndLogin(alice, "on_al");
            UserDTO b = E2eFixtures.registerAndLogin(bob, "on_bo");

            FriendRequestDTO req = alice.api().sendFriendRequest(b.id()).get(8, TimeUnit.SECONDS);
            bob.api().respondFriendRequest(req.requestId(), true).get(8, TimeUnit.SECONDS);

            // Bob đang online -> xuất hiện trong listOnlineFriends
            assertTrue(alice.api().listOnlineFriends(b.username()).get(8, TimeUnit.SECONDS).stream()
                    .anyMatch(u -> u.id() == b.id()));
            assertTrue(alice.api().searchUsers(b.username()).get(8, TimeUnit.SECONDS).stream()
                    .anyMatch(u -> u.id() == b.id()));

            // Bob logout -> biến mất khỏi listOnlineFriends
            bob.api().logout().get(8, TimeUnit.SECONDS);
            CleanRoomE2EHarness.awaitUntil(() -> {
                try {
                    return alice.api().listOnlineFriends(b.username()).get(5, TimeUnit.SECONDS).isEmpty();
                } catch (Exception ex) {
                    return false;
                }
            }, Duration.ofSeconds(5), "Bob biến mất khỏi danh sách bạn bè online sau logout");

            // Bob đăng nhập lại & chặn Alice -> Alice tìm kiếm không thấy Bob
            bob.api().login(b.username(), E2eFixtures.DEFAULT_PASS).get(8, TimeUnit.SECONDS);
            bob.api().blockUser(a.id()).get(8, TimeUnit.SECONDS);
            assertTrue(alice.api().searchUsers(b.username()).get(8, TimeUnit.SECONDS).stream()
                    .noneMatch(u -> u.id() == b.id()));
        }
    }

    static void blockRemovesFriendshipCancelsPendingAndBlocksDmAndReadd(CleanRoomE2EHarness h) throws Exception {
        try (E2eFixtures.UserSession alice = E2eFixtures.openUser(h);
             E2eFixtures.UserSession bob = E2eFixtures.openUser(h);
             E2eFixtures.UserSession carol = E2eFixtures.openUser(h)) {
            UserDTO a = E2eFixtures.registerAndLogin(alice, "blk_a");
            UserDTO b = E2eFixtures.registerAndLogin(bob, "blk_b");
            UserDTO c = E2eFixtures.registerAndLogin(carol, "blk_c");

            // Alice & Bob là bạn; Carol gửi lời mời PENDING cho Bob
            FriendRequestDTO ab = alice.api().sendFriendRequest(b.id()).get(8, TimeUnit.SECONDS);
            bob.api().respondFriendRequest(ab.requestId(), true).get(8, TimeUnit.SECONDS);
            FriendRequestDTO cb = carol.api().sendFriendRequest(b.id()).get(8, TimeUnit.SECONDS);

            // Bob chặn Alice & Carol
            bob.api().blockUser(a.id()).get(8, TimeUnit.SECONDS);
            bob.api().blockUser(c.id()).get(8, TimeUnit.SECONDS);

            assertEquals("1", h.queryScalar(
                    "SELECT COUNT(*) FROM user_blocks WHERE blocker_id = ? AND blocked_id = ?", b.id(), a.id()));
            assertEquals("REJECTED", h.queryScalar(
                    "SELECT status FROM friend_requests WHERE id = ?", cb.requestId()));
            assertTrue(alice.api().listFriends(null).get(8, TimeUnit.SECONDS).stream()
                    .noneMatch(u -> u.id() == b.id()));

            // Người bị chặn không thể gửi kết bạn lại hay gửi DM
            assertThrows(ExecutionException.class,
                    () -> alice.api().sendFriendRequest(b.id()).get(8, TimeUnit.SECONDS));
            assertThrows(ExecutionException.class,
                    () -> carol.api().sendFriendRequest(b.id()).get(8, TimeUnit.SECONDS));
            assertThrows(ExecutionException.class,
                    () -> alice.api().sendDirectMessage(b.id(), "Blocked DM").get(8, TimeUnit.SECONDS));
        }
    }

    static void dmRealtimeAndOfflineDeliveryPersistence(CleanRoomE2EHarness h) throws Exception {
        try (E2eFixtures.UserSession alice = E2eFixtures.openUser(h);
             E2eFixtures.UserSession bob = E2eFixtures.openUser(h)) {
            UserDTO a = E2eFixtures.registerAndLogin(alice, "dm_a");
            UserDTO b = E2eFixtures.registerAndLogin(bob, "dm_b");

            // Tin 1: Realtime khi cả hai online
            String onlineText = "Online DM " + E2eFixtures.uid("m");
            DirectMessageDTO sent1 = alice.api().sendDirectMessage(b.id(), onlineText).get(8, TimeUnit.SECONDS);
            DirectMessageDTO pushed1 = bob.awaitDm(m -> m.id() == sent1.id(), Duration.ofSeconds(5));
            assertEquals(onlineText, pushed1.content());

            // Bob đăng xuất -> Alice gửi tin offline -> Bob đăng nhập lại vẫn thấy đủ tin
            bob.api().logout().get(8, TimeUnit.SECONDS);
            String offlineText = "Offline DM " + E2eFixtures.uid("m");
            DirectMessageDTO sent2 = alice.api().sendDirectMessage(b.id(), offlineText).get(8, TimeUnit.SECONDS);
            assertEquals(offlineText, h.queryScalar("SELECT content FROM direct_messages WHERE id = ?", sent2.id()));

            bob.api().login(b.username(), E2eFixtures.DEFAULT_PASS).get(8, TimeUnit.SECONDS);
            List<DirectMessageDTO> bobHistory = bob.api().getDmHistory(a.id(), 30, null).get(8, TimeUnit.SECONDS);
            assertTrue(bobHistory.stream().anyMatch(m -> m.id() == sent1.id() && onlineText.equals(m.content())));
            assertTrue(bobHistory.stream().anyMatch(m -> m.id() == sent2.id() && offlineText.equals(m.content())));
        }
    }

    static void dmHideMessagesAndClearAllAreOneSided(CleanRoomE2EHarness h) throws Exception {
        try (E2eFixtures.UserSession alice = E2eFixtures.openUser(h);
             E2eFixtures.UserSession bob = E2eFixtures.openUser(h)) {
            UserDTO a = E2eFixtures.registerAndLogin(alice, "clr_a");
            UserDTO b = E2eFixtures.registerAndLogin(bob, "clr_b");

            DirectMessageDTO m1 = alice.api().sendDirectMessage(b.id(), "Line 1").get(8, TimeUnit.SECONDS);
            DirectMessageDTO m2 = alice.api().sendDirectMessage(b.id(), "Line 2").get(8, TimeUnit.SECONDS);
            DirectMessageDTO m3 = bob.api().sendDirectMessage(a.id(), "Line 3").get(8, TimeUnit.SECONDS);

            // Alice ẩn lẻ m2 -> phía Alice mất m2, vẫn còn m1 & m3; phía Bob vẫn đủ cả 3
            int hidden = alice.api().hideDmMessages(b.id(), List.of(m2.id())).get(8, TimeUnit.SECONDS);
            assertEquals(1, hidden);
            List<DirectMessageDTO> aAfterHide = alice.api().getDmHistory(b.id(), 20, null).get(8, TimeUnit.SECONDS);
            assertFalse(aAfterHide.stream().anyMatch(m -> m.id() == m2.id()));
            assertTrue(aAfterHide.stream().anyMatch(m -> m.id() == m1.id()));
            assertTrue(aAfterHide.stream().anyMatch(m -> m.id() == m3.id()));
            assertEquals(3, bob.api().getDmHistory(a.id(), 20, null).get(8, TimeUnit.SECONDS).size());

            // Alice xóa toàn bộ -> Alice trống, Bob vẫn đủ 3 tin, sau đó tin mới vẫn hiện với Alice
            alice.api().clearDmHistory(b.id()).get(8, TimeUnit.SECONDS);
            assertTrue(alice.api().getDmHistory(b.id(), 20, null).get(8, TimeUnit.SECONDS).isEmpty());
            assertEquals(3, bob.api().getDmHistory(a.id(), 20, null).get(8, TimeUnit.SECONDS).size());

            DirectMessageDTO m4 = bob.api().sendDirectMessage(a.id(), "After clear").get(8, TimeUnit.SECONDS);
            List<DirectMessageDTO> aAfterNew = alice.api().getDmHistory(b.id(), 20, null).get(8, TimeUnit.SECONDS);
            assertEquals(1, aAfterNew.size());
            assertEquals(m4.id(), aAfterNew.get(0).id());
        }
    }

    static void dmLocalAndGlobalSearchExcludeHiddenAndCleared(CleanRoomE2EHarness h) throws Exception {
        try (E2eFixtures.UserSession alice = E2eFixtures.openUser(h);
             E2eFixtures.UserSession bob = E2eFixtures.openUser(h);
             E2eFixtures.UserSession carol = E2eFixtures.openUser(h)) {
            UserDTO a = E2eFixtures.registerAndLogin(alice, "src_a");
            UserDTO b = E2eFixtures.registerAndLogin(bob, "src_b");
            UserDTO c = E2eFixtures.registerAndLogin(carol, "src_c");

            String token = "kword_" + E2eFixtures.uid("s");
            DirectMessageDTO keepDm = alice.api().sendDirectMessage(b.id(), "Keep " + token).get(8, TimeUnit.SECONDS);
            DirectMessageDTO hideDm = alice.api().sendDirectMessage(b.id(), "Hide " + token).get(8, TimeUnit.SECONDS);
            DirectMessageDTO carolDm = carol.api().sendDirectMessage(a.id(), "Carol " + token).get(8, TimeUnit.SECONDS);

            alice.api().hideDmMessages(b.id(), List.of(hideDm.id())).get(8, TimeUnit.SECONDS);

            // Tìm cục bộ trong hội thoại với Bob: thấy keepDm, không thấy hideDm
            List<DirectMessageDTO> localHits = alice.api().searchDmLocal(b.id(), token, 20).get(8, TimeUnit.SECONDS);
            assertEquals(1, localHits.size());
            assertEquals(keepDm.id(), localHits.get(0).id());

            // Tìm toàn cục: thấy cả keepDm và carolDm, không thấy hideDm
            List<GlobalSearchHitDTO> globalHits = alice.api().searchGlobal(token, 20).get(8, TimeUnit.SECONDS);
            assertTrue(globalHits.stream().anyMatch(hit -> hit.messageId() == keepDm.id()));
            assertTrue(globalHits.stream().anyMatch(hit -> hit.messageId() == carolDm.id()));
            assertFalse(globalHits.stream().anyMatch(hit -> hit.messageId() == hideDm.id()));

            // Từ khóa không khớp -> rỗng
            assertTrue(alice.api().searchGlobal("no_match_" + token, 20).get(8, TimeUnit.SECONDS).isEmpty());
        }
    }

    static void spamReportSubmissionPersists(CleanRoomE2EHarness h) throws Exception {
        try (E2eFixtures.UserSession alice = E2eFixtures.openUser(h);
             E2eFixtures.UserSession spammer = E2eFixtures.openUser(h)) {
            UserDTO a = E2eFixtures.registerAndLogin(alice, "spm_a");
            UserDTO s = E2eFixtures.registerAndLogin(spammer, "spm_s");

            // Chưa từng nhắn tin -> không thể báo cáo spam; không thể tự báo cáo chính mình
            assertThrows(ExecutionException.class,
                    () -> alice.api().submitSpamReport(s.id(), "Chưa chat").get(8, TimeUnit.SECONDS));
            assertThrows(ExecutionException.class,
                    () -> alice.api().submitSpamReport(a.id(), "Tự báo cáo").get(8, TimeUnit.SECONDS));

            // Spammer nhắn tin cho Alice -> báo cáo hợp lệ thành công, báo cáo trùng lần 2 bị chặn
            spammer.api().sendDirectMessage(a.id(), "Quảng cáo rác").get(8, TimeUnit.SECONDS);

            String reason = "Gửi tin rác quảng cáo " + E2eFixtures.uid("r");
            SpamReportDTO report = alice.api().submitSpamReport(s.id(), reason).get(8, TimeUnit.SECONDS);
            assertEquals(a.id(), report.reporterId());
            assertEquals(s.id(), report.reportedId());
            assertEquals(reason, h.queryScalar("SELECT reason FROM spam_reports WHERE id = ?", report.id()));
            assertThrows(ExecutionException.class,
                    () -> alice.api().submitSpamReport(s.id(), "Báo cáo trùng").get(8, TimeUnit.SECONDS));
        }
    }
}
