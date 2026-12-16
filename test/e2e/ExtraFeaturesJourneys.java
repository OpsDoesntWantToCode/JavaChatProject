package e2e;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import admin.network.AdminClientException;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import shared.dto.DirectConversationSummaryDTO;
import shared.dto.DirectMessageDTO;
import shared.dto.FriendRequestDTO;
import shared.dto.FriendStatusPushDTO;
import shared.dto.GroupCreateRequestDTO;
import shared.dto.GroupDTO;
import shared.dto.GroupMessageDTO;
import shared.dto.GroupUpdatedPushDTO;
import shared.dto.LlmSuggestRequestDTO;
import shared.dto.LlmSuggestResponseDTO;
import shared.dto.UserDTO;
import user.network.UserPushListener;
import user.network.UserSocketException;
import user.presentation.ImageAttachmentCodec;
import user.presentation.RichMessageCodec;

/**
 * Hành trình P1 cho các tính năng làm thêm ngoài đề bài (X1–X10, X13–X14 backend/protocol).
 */
final class ExtraFeaturesJourneys {
    private ExtraFeaturesJourneys() {
    }

    static void richTextAndEmojiRoundTripDmAndEncryptedGroup(CleanRoomE2EHarness h) throws Exception {
        try (E2eFixtures.UserSession a = E2eFixtures.openUser(h);
             E2eFixtures.UserSession b = E2eFixtures.openUser(h)) {
            UserDTO ua = E2eFixtures.registerAndLogin(a, "rt_a");
            UserDTO ub = E2eFixtures.registerAndLogin(b, "rt_b");

            String md = "**Đậm** _Nghiêng_ `SELECT 1` 🎉👍🇻🇳";
            String encoded = RichMessageCodec.encode(new RichMessageCodec.RichMessage(md, null, null));
            assertTrue(RichMessageCodec.toPreviewText(encoded).contains("Đậm"));

            DirectMessageDTO dm = a.api().sendDirectMessage(ub.id(), encoded).get(8, TimeUnit.SECONDS);
            b.awaitDm(m -> m.id() == dm.id(), Duration.ofSeconds(5));
            List<DirectMessageDTO> dmHist = b.api().getDmHistory(ua.id(), 10, null).get(8, TimeUnit.SECONDS);
            RichMessageCodec.RichMessage decodedDm = RichMessageCodec.decode(dmHist.get(0).content());
            assertEquals(md, decodedDm.text());

            GroupDTO encGroup = a.api().createGroup(
                    new GroupCreateRequestDTO("Nhóm Rich " + E2eFixtures.uid("rg"), true, List.of(ub.username())))
                    .get(8, TimeUnit.SECONDS).group();
            GroupMessageDTO gm = a.api().sendGroupMessage(encGroup.id(), encoded).get(8, TimeUnit.SECONDS);
            b.awaitGroupMsg(m -> m.id() == gm.id(), Duration.ofSeconds(5));
            List<GroupMessageDTO> gmHist = b.api().getGroupHistory(encGroup.id(), 10, null).get(8, TimeUnit.SECONDS);
            assertEquals(md, RichMessageCodec.decode(gmHist.get(0).content()).text());
        }
    }

    static void imageAttachmentRoundTripAndOversizedRejection(CleanRoomE2EHarness h) throws Exception {
        BufferedImage img = new BufferedImage(32, 32, BufferedImage.TYPE_INT_RGB);
        Graphics2D g2 = img.createGraphics();
        g2.setColor(Color.BLUE);
        g2.fillRect(0, 0, 32, 32);
        g2.dispose();

        RichMessageCodec.ImagePayload payload = ImageAttachmentCodec.compressBufferedImage(img, "dot.png");
        assertTrue(ImageAttachmentCodec.decodeBytes(payload).length > 0);
        String encoded = RichMessageCodec.encode(new RichMessageCodec.RichMessage("Ảnh test", null, payload));

        try (E2eFixtures.UserSession a = E2eFixtures.openUser(h);
             E2eFixtures.UserSession b = E2eFixtures.openUser(h)) {
            UserDTO ua = E2eFixtures.registerAndLogin(a, "img_a");
            UserDTO ub = E2eFixtures.registerAndLogin(b, "img_b");

            DirectMessageDTO dm = a.api().sendDirectMessage(ub.id(), encoded).get(8, TimeUnit.SECONDS);
            b.awaitDm(m -> m.id() == dm.id(), Duration.ofSeconds(5));
            RichMessageCodec.RichMessage decoded = RichMessageCodec.decode(
                    b.api().getDmHistory(ua.id(), 10, null).get(8, TimeUnit.SECONDS).get(0).content());
            assertTrue(decoded.hasImage());
            assertEquals("dot.png", decoded.image().fileName());

            GroupDTO encGroup = a.api().createGroup(
                    new GroupCreateRequestDTO("Nhóm Ảnh " + E2eFixtures.uid("ig"), true, List.of(ub.username())))
                    .get(8, TimeUnit.SECONDS).group();
            a.api().sendGroupMessage(encGroup.id(), encoded).get(8, TimeUnit.SECONDS);
            List<GroupMessageDTO> gHist = b.api().getGroupHistory(encGroup.id(), 10, null).get(8, TimeUnit.SECONDS);
            assertTrue(RichMessageCodec.decode(gHist.get(0).content()).hasImage());

            // Tin nhắn vượt quá giới hạn 64 KB bị server từ chối gọn; payload ::JC1:: lỗi giải mã không crash
            String huge = "x".repeat(66_000);
            assertThrows(ExecutionException.class,
                    () -> a.api().sendDirectMessage(ub.id(), huge).get(8, TimeUnit.SECONDS));
            assertNotNull(RichMessageCodec.decode(RichMessageCodec.PREFIX + "{broken-json"));
        }
    }

    static void replyPayloadAndHiddenParentGraceful(CleanRoomE2EHarness h) throws Exception {
        try (E2eFixtures.UserSession a = E2eFixtures.openUser(h);
             E2eFixtures.UserSession b = E2eFixtures.openUser(h)) {
            UserDTO ua = E2eFixtures.registerAndLogin(a, "rep_a");
            UserDTO ub = E2eFixtures.registerAndLogin(b, "rep_b");

            DirectMessageDTO parent = a.api().sendDirectMessage(ub.id(), "Tin gốc").get(8, TimeUnit.SECONDS);
            RichMessageCodec.ReplyRef ref = new RichMessageCodec.ReplyRef(
                    String.valueOf(parent.id()), ua.fullName(), "Tin gốc");
            String replyRaw = RichMessageCodec.encode(new RichMessageCodec.RichMessage("Phản hồi nè", ref, null));
            DirectMessageDTO reply = b.api().sendDirectMessage(ua.id(), replyRaw).get(8, TimeUnit.SECONDS);

            // Ẩn tin gốc phía Alice -> Alice tải lịch sử vẫn đọc/giải mã reply bình thường
            a.api().hideDmMessages(ub.id(), List.of(parent.id())).get(8, TimeUnit.SECONDS);
            List<DirectMessageDTO> hist = a.api().getDmHistory(ub.id(), 10, null).get(8, TimeUnit.SECONDS);
            assertEquals(1, hist.size());
            assertEquals(reply.id(), hist.get(0).id());
            RichMessageCodec.RichMessage decoded = RichMessageCodec.decode(hist.get(0).content());
            assertTrue(decoded.hasReply());
            assertEquals(String.valueOf(parent.id()), decoded.reply().messageId());
        }
    }

    static void unreadCounterMarkReadAndConversationOrder(CleanRoomE2EHarness h) throws Exception {
        try (E2eFixtures.UserSession a = E2eFixtures.openUser(h);
             E2eFixtures.UserSession b = E2eFixtures.openUser(h);
             E2eFixtures.UserSession c = E2eFixtures.openUser(h)) {
            UserDTO ua = E2eFixtures.registerAndLogin(a, "unr_a");
            UserDTO ub = E2eFixtures.registerAndLogin(b, "unr_b");
            UserDTO uc = E2eFixtures.registerAndLogin(c, "unr_c");

            b.api().sendDirectMessage(ua.id(), "B1").get(8, TimeUnit.SECONDS);
            Thread.sleep(30);
            c.api().sendDirectMessage(ua.id(), "C1").get(8, TimeUnit.SECONDS);
            c.api().sendDirectMessage(ua.id(), "C2").get(8, TimeUnit.SECONDS);

            List<DirectConversationSummaryDTO> list1 = a.api().listDmConversations().get(8, TimeUnit.SECONDS);
            assertEquals(uc.id(), list1.get(0).partner().id());
            DirectConversationSummaryDTO cSum = list1.stream()
                    .filter(s -> s.partner().id() == uc.id()).findFirst().orElseThrow();
            assertEquals(2, cSum.unreadCount());

            // Đánh dấu đã đọc với Carol -> unreadCount về 0 & giữ nguyên sau reload
            a.api().markDmRead(uc.id()).get(8, TimeUnit.SECONDS);
            a.api().logout().get(8, TimeUnit.SECONDS);
            a.api().login(ua.username(), E2eFixtures.DEFAULT_PASS).get(8, TimeUnit.SECONDS);

            List<DirectConversationSummaryDTO> list2 = a.api().listDmConversations().get(8, TimeUnit.SECONDS);
            DirectConversationSummaryDTO cAfter = list2.stream()
                    .filter(s -> s.partner().id() == uc.id()).findFirst().orElseThrow();
            assertEquals(0, cAfter.unreadCount());
        }
    }

    static void dmAndGroupHistoryCursorPagination(CleanRoomE2EHarness h) throws Exception {
        try (E2eFixtures.UserSession a = E2eFixtures.openUser(h);
             E2eFixtures.UserSession b = E2eFixtures.openUser(h)) {
            E2eFixtures.registerAndLogin(a, "pg_a");
            UserDTO ub = E2eFixtures.registerAndLogin(b, "pg_b");

            for (int i = 1; i <= 15; i++) {
                a.api().sendDirectMessage(ub.id(), "DM #" + i).get(8, TimeUnit.SECONDS);
            }
            List<DirectMessageDTO> p1 = a.api().getDmHistory(ub.id(), 6, null).get(8, TimeUnit.SECONDS);
            List<DirectMessageDTO> p2 = a.api().getDmHistory(ub.id(), 6, p1.get(0).id()).get(8, TimeUnit.SECONDS);
            List<DirectMessageDTO> p3 = a.api().getDmHistory(ub.id(), 6, p2.get(0).id()).get(8, TimeUnit.SECONDS);
            List<DirectMessageDTO> p4 = a.api().getDmHistory(ub.id(), 6, p3.get(0).id()).get(8, TimeUnit.SECONDS);

            assertEquals(6, p1.size());
            assertEquals(6, p2.size());
            assertEquals(3, p3.size());
            assertTrue(p4.isEmpty());
            Set<Long> dmIds = new HashSet<>();
            for (List<DirectMessageDTO> page : List.of(p1, p2, p3)) {
                page.forEach(m -> dmIds.add(m.id()));
            }
            assertEquals(15, dmIds.size());

            GroupDTO g = a.api().createGroup(
                    new GroupCreateRequestDTO("Nhóm Page", false, List.of(ub.username())))
                    .get(8, TimeUnit.SECONDS).group();
            for (int i = 1; i <= 15; i++) {
                a.api().sendGroupMessage(g.id(), "GM #" + i).get(8, TimeUnit.SECONDS);
            }
            List<GroupMessageDTO> gp1 = a.api().getGroupHistory(g.id(), 6, null).get(8, TimeUnit.SECONDS);
            List<GroupMessageDTO> gp2 = a.api().getGroupHistory(g.id(), 6, gp1.get(0).id()).get(8, TimeUnit.SECONDS);
            List<GroupMessageDTO> gp3 = a.api().getGroupHistory(g.id(), 6, gp2.get(0).id()).get(8, TimeUnit.SECONDS);
            List<GroupMessageDTO> gp4 = a.api().getGroupHistory(g.id(), 6, gp3.get(0).id()).get(8, TimeUnit.SECONDS);
            assertEquals(6, gp1.size());
            assertEquals(6, gp2.size());
            assertEquals(3, gp3.size());
            assertTrue(gp4.isEmpty());
        }
    }

    static void friendPresencePushAndAbruptDisconnect(CleanRoomE2EHarness h) throws Exception {
        try (E2eFixtures.UserSession a = E2eFixtures.openUser(h);
             E2eFixtures.UserSession b = E2eFixtures.openUser(h)) {
            UserDTO ua = E2eFixtures.registerAndLogin(a, "prs_a");
            UserDTO ub = E2eFixtures.registerAndLogin(b, "prs_b");

            FriendRequestDTO req = a.api().sendFriendRequest(ub.id()).get(8, TimeUnit.SECONDS);
            b.api().respondFriendRequest(req.requestId(), true).get(8, TimeUnit.SECONDS);
            b.api().logout().get(8, TimeUnit.SECONDS);
            a.clearEvents();

            // Bob đăng nhập -> Alice nhận push online=true
            b.api().login(ub.username(), E2eFixtures.DEFAULT_PASS).get(8, TimeUnit.SECONDS);
            FriendStatusPushDTO onPush = a.awaitFriendStatus(
                    s -> s.userId() == ub.id() && s.online(), Duration.ofSeconds(5));
            assertTrue(onPush.online());

            // Bob đóng socket đột ngột không gọi logout -> Alice nhận push online=false
            a.clearEvents();
            b.close();
            FriendStatusPushDTO offPush = a.awaitFriendStatus(
                    s -> s.userId() == ub.id() && !s.online(), Duration.ofSeconds(6));
            assertFalse(offPush.online());
            assertTrue(a.api().listOnlineFriends(ub.username()).get(8, TimeUnit.SECONDS).isEmpty());
        }
    }

    static void groupUpdatedPushAndLastMemberLeave(CleanRoomE2EHarness h) throws Exception {
        try (E2eFixtures.UserSession a = E2eFixtures.openUser(h);
             E2eFixtures.UserSession b = E2eFixtures.openUser(h)) {
            E2eFixtures.registerAndLogin(a, "gup_a");
            UserDTO ub = E2eFixtures.registerAndLogin(b, "gup_b");

            GroupDTO g = a.api().createGroup(
                    new GroupCreateRequestDTO("Nhóm Push", false, List.of(ub.username())))
                    .get(8, TimeUnit.SECONDS).group();

            b.clearEvents();
            a.api().renameGroup(g.id(), "Nhóm Push V2").get(8, TimeUnit.SECONDS);
            GroupUpdatedPushDTO upd = b.awaitGroupUpdate(u -> u.group().id() == g.id(), Duration.ofSeconds(5));
            assertEquals("Nhóm Push V2", upd.group().groupName());

            // Cả 2 lần lượt rời nhóm -> thành viên cuối rời không lỗi DB
            a.api().leaveGroup(g.id()).get(8, TimeUnit.SECONDS);
            b.api().leaveGroup(g.id()).get(8, TimeUnit.SECONDS);
            assertEquals("0", h.queryScalar("SELECT COUNT(*) FROM group_members WHERE group_id = ?", g.id()));
        }
    }

    static void accountLockedNoAutoReconnectAndLogoutNoRace(CleanRoomE2EHarness h) throws Exception {
        try (E2eFixtures.AdminSession admin = E2eFixtures.openAdmin(h);
             E2eFixtures.UserSession victim = E2eFixtures.openUser(h)) {
            admin.loginDefault();
            UserDTO v = E2eFixtures.registerAndLogin(victim, "no_rec");

            admin.api().changeUserStatus(v.id(), "LOCKED").get(8, TimeUnit.SECONDS);
            victim.awaitAccountLocked(Duration.ofSeconds(5));
            victim.awaitState(UserPushListener.ConnectionState.DISCONNECTED, Duration.ofSeconds(5));

            // Giữ thêm 1.5s đảm bảo không tự reconnect sau khi bị khóa
            Thread.sleep(1500);
            assertEquals(UserPushListener.ConnectionState.DISCONNECTED, victim.socket().connectionState());

            // Tài khoản khác chủ động logout cũng về DISCONNECTED sạch sẽ
            try (E2eFixtures.UserSession normal = E2eFixtures.openUser(h)) {
                E2eFixtures.registerAndLogin(normal, "clean_out");
                normal.api().logout().get(8, TimeUnit.SECONDS);
                normal.awaitState(UserPushListener.ConnectionState.DISCONNECTED, Duration.ofSeconds(5));
            }
        }
    }

    static void llmFourStylesValidationAndErrorPaths(CleanRoomE2EHarness h) throws Exception {
        try (E2eFixtures.UserSession u = E2eFixtures.openUser(h)) {
            E2eFixtures.registerAndLogin(u, "llm_p1");
            for (String style : List.of("Lịch sự hơn", "Ngắn gọn", "Mở rộng", "Gợi ý trả lời")) {
                LlmSuggestResponseDTO res = u.api().suggestLlm(
                        new LlmSuggestRequestDTO("nhap test", style, "Ban: cho minh hoi")).get(8, TimeUnit.SECONDS);
                assertNotNull(res.suggestionText());
                assertFalse(res.suggestionText().isBlank());
            }

            // Nháp trống + ngữ cảnh trống -> từ chối
            ExecutionException blankErr = assertThrows(ExecutionException.class, () -> u.api().suggestLlm(
                    new LlmSuggestRequestDTO("   ", "Lịch sự hơn", null)).get(8, TimeUnit.SECONDS));
            assertTrue(blankErr.getCause() instanceof UserSocketException);

            // HTTP 500 & JSON lỗi từ provider -> trả lỗi thân thiện, không lộ stack trace
            try {
                h.setLlmNextResponse(500, "{\"error\":\"boom\"}");
                ExecutionException err500 = assertThrows(ExecutionException.class, () -> u.api().suggestLlm(
                        new LlmSuggestRequestDTO("hi", "Ngắn gọn", null)).get(8, TimeUnit.SECONDS));
                assertFalse(err500.getCause().getMessage().contains("Exception"));

                h.setLlmNextResponse(200, "{broken-json");
                assertThrows(ExecutionException.class, () -> u.api().suggestLlm(
                        new LlmSuggestRequestDTO("hi", "Ngắn gọn", null)).get(8, TimeUnit.SECONDS));
            } finally {
                h.resetLlmDefaultResponse();
            }
        }
    }

    static void multiMessageHideAndAdminDateRangeValidation(CleanRoomE2EHarness h) throws Exception {
        try (E2eFixtures.UserSession a = E2eFixtures.openUser(h);
             E2eFixtures.UserSession b = E2eFixtures.openUser(h);
             E2eFixtures.AdminSession admin = E2eFixtures.openAdmin(h)) {
            E2eFixtures.registerAndLogin(a, "mhide_a");
            UserDTO ub = E2eFixtures.registerAndLogin(b, "mhide_b");
            admin.loginDefault();

            List<Long> toHide = new ArrayList<>();
            for (int i = 0; i < 3; i++) {
                toHide.add(a.api().sendDirectMessage(ub.id(), "Batch " + i).get(8, TimeUnit.SECONDS).id());
            }
            DirectMessageDTO keep = a.api().sendDirectMessage(ub.id(), "Keep").get(8, TimeUnit.SECONDS);

            int count = a.api().hideDmMessages(ub.id(), toHide).get(8, TimeUnit.SECONDS);
            assertEquals(3, count);
            List<DirectMessageDTO> remaining = a.api().getDmHistory(ub.id(), 20, null).get(8, TimeUnit.SECONDS);
            assertEquals(1, remaining.size());
            assertEquals(keep.id(), remaining.get(0).id());

            // Admin khoảng ngày ngược (from > to) bị từ chối rõ ràng
            LocalDate today = LocalDate.now();
            ExecutionException badSpam = assertThrows(ExecutionException.class,
                    () -> admin.api().listSpamReports(today, today.minusDays(5)).get(8, TimeUnit.SECONDS));
            assertTrue(badSpam.getCause() instanceof AdminClientException);
            assertThrows(ExecutionException.class,
                    () -> admin.api().newUsers(today, today.minusDays(5)).get(8, TimeUnit.SECONDS));
            assertThrows(ExecutionException.class,
                    () -> admin.api().activeUsers(today, today.minusDays(5)).get(8, TimeUnit.SECONDS));
        }
    }
}
