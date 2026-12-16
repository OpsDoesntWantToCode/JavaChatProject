package e2e;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.api.extension.TestWatcher;

/**
 * Bộ kiểm thử End-to-End Clean-Room viết lại theo hướng thực tế & độc lập:
 * chạy trên 3 Fat JAR thật ({@code Server.jar}, {@code Admin.jar}, {@code User.jar}) + PostgreSQL {@code java_chat_e2e_test},
 * phủ toàn bộ 21/21 nhóm yêu cầu đề bài ({@code A1a–A9}, {@code U1–U12g}) và đồng bộ chéo User <-> Admin.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class SystemCriticalJourneysE2ETest {
    private CleanRoomE2EHarness harness;

    @RegisterExtension
    final TestWatcher failureArtifactDumper = new TestWatcher() {
        @Override
        public void testFailed(ExtensionContext context, Throwable cause) {
            if (harness != null) {
                harness.dumpFailureArtifacts(context.getDisplayName(), cause);
            }
        }
    };

    @BeforeAll
    void startEnvironment() throws Exception {
        harness = CleanRoomE2EHarness.start(CleanRoomE2EHarness.ProviderMode.LOOPBACK);
    }

    @AfterAll
    void stopEnvironment() {
        if (harness != null) {
            harness.close();
        }
    }

    @BeforeEach
    void initScenario(TestInfo info) {
        harness.clearLogsForNewScenario(info.getDisplayName());
    }

    @Nested
    class JarLaunch {
        @Test
        @Tag("e2e-smoke")
        void allThreeFatJarsBootCleanlyOnCustomPort() throws Exception {
            JarLaunchJourneys.verifyAllThreeJarsBoot(harness);
        }
    }

    @Nested
    class Auth {
        @Test
        @Tag("e2e-smoke")
        void u1RegisterAndDuplicateGuards() throws Exception {
            AuthJourneys.registerAndDuplicateGuards(harness);
        }

        @Test
        @Tag("e2e-smoke")
        void u5LoginErrorsAndActivityIdempotency() throws Exception {
            AuthJourneys.loginErrorPathsAndActivityIdempotency(harness);
        }

        @Test
        @Tag("e2e-full")
        void u2UpdateProfilePersistsAcrossRelogin() throws Exception {
            AuthJourneys.updateProfilePersistsAcrossRelogin(harness);
        }

        @Test
        @Tag("e2e-full")
        void u4ChangePasswordWrongAndRightOld() throws Exception {
            AuthJourneys.changePasswordWrongAndRightOld(harness);
        }

        @Test
        @Tag("e2e-full")
        void u3ForgotPasswordLoopbackRoundTrip() throws Exception {
            AuthJourneys.forgotPasswordLoopbackRoundTrip(harness);
        }
    }

    @Nested
    class FriendsAndDm {
        @Test
        @Tag("e2e-full")
        void u6u7FriendRequestRejectAcceptFilterAndUnfriend() throws Exception {
            FriendDmJourneys.friendRequestRejectAcceptFilterAndUnfriend(harness);
        }

        @Test
        @Tag("e2e-full")
        void u8u9OnlineListAndSearchExcludesBlocker() throws Exception {
            FriendDmJourneys.onlineListAndSearchExcludesBlocker(harness);
        }

        @Test
        @Tag("e2e-smoke")
        void u6dBlockRemovesFriendshipCancelsPendingAndBlocksDm() throws Exception {
            FriendDmJourneys.blockRemovesFriendshipCancelsPendingAndBlocksDmAndReadd(harness);
        }

        @Test
        @Tag("e2e-smoke")
        void u11abcDmRealtimeAndOfflineDeliveryPersistence() throws Exception {
            FriendDmJourneys.dmRealtimeAndOfflineDeliveryPersistence(harness);
        }

        @Test
        @Tag("e2e-full")
        void u11deDmHideMessagesAndClearAllAreOneSided() throws Exception {
            FriendDmJourneys.dmHideMessagesAndClearAllAreOneSided(harness);
        }

        @Test
        @Tag("e2e-full")
        void u11fgDmLocalAndGlobalSearchExcludeHidden() throws Exception {
            FriendDmJourneys.dmLocalAndGlobalSearchExcludeHiddenAndCleared(harness);
        }

        @Test
        @Tag("e2e-full")
        void u10SpamReportSubmissionPersists() throws Exception {
            FriendDmJourneys.spamReportSubmissionPersists(harness);
        }
    }

    @Nested
    class GroupsAndCrypto {
        @Test
        @Tag("e2e-full")
        void u12afgCreateGroupAndEncryptedAesGcmRoundTrip() throws Exception {
            GroupCryptoJourneys.createGroupValidationAndEncryptedAesGcmRoundTrip(harness);
        }

        @Test
        @Tag("e2e-full")
        void u12bcdeRenameAddAssignAdminAndRemoveRbac() throws Exception {
            GroupCryptoJourneys.renameAddAssignAdminAndRemoveRbac(harness);
        }

        @Test
        @Tag("e2e-full")
        void nonMemberBlockedAndLastAdminLeaveSuccession() throws Exception {
            GroupCryptoJourneys.nonMemberBlockedAndLastAdminLeaveSuccession(harness);
        }
    }

    @Nested
    class AdminAndCrossSync {
        @Test
        @Tag("e2e-smoke")
        void a1AdminRbacAndLastActiveAdminGuard() throws Exception {
            AdminSyncJourneys.adminRbacAndLastActiveAdminGuard(harness);
        }

        @Test
        @Tag("e2e-full")
        void a1bcdAdminCrudSyncResetPasswordLockUnlockDelete() throws Exception {
            AdminSyncJourneys.adminCrudUpdateSyncResetPasswordLockUnlockDelete(harness);
        }

        @Test
        @Tag("e2e-full")
        void a1aefAdminUserFilterSortHistoryAndFriends() throws Exception {
            AdminSyncJourneys.adminUserFilterSortHistoryAndFriends(harness);
        }

        @Test
        @Tag("e2e-full")
        void a2a3AdminGlobalLoginHistoryAndGroupsDetail() throws Exception {
            AdminSyncJourneys.adminGlobalLoginHistoryAndGroupsDetail(harness);
        }

        @Test
        @Tag("e2e-full")
        void a4AdminSpamListDateRangeAndLiveLockKick() throws Exception {
            AdminSyncJourneys.adminSpamListDateRangeAndLiveSpamLockKick(harness);
        }

        @Test
        @Tag("e2e-full")
        void a5a6AdminNewUsersAndRegistrationChart12Months() throws Exception {
            AdminSyncJourneys.adminNewUsersAndRegistrationChart12Months(harness);
        }

        @Test
        @Tag("e2e-full")
        void a7AdminFriendStatsFofTriad() throws Exception {
            AdminSyncJourneys.adminFriendStatsFofTriad(harness);
        }

        @Test
        @Tag("e2e-full")
        void a8a9AdminActiveUsersAndActivityChart12Months() throws Exception {
            AdminSyncJourneys.adminActiveUsersAndActivityChart12Months(harness);
        }
    }

    @Nested
    class ExtraFeatures {
        @Test
        @Tag("e2e-full")
        void x1x2RichTextAndEmojiRoundTrip() throws Exception {
            ExtraFeaturesJourneys.richTextAndEmojiRoundTripDmAndEncryptedGroup(harness);
        }

        @Test
        @Tag("e2e-full")
        void x3ImageAttachmentAndOversizedGuard() throws Exception {
            ExtraFeaturesJourneys.imageAttachmentRoundTripAndOversizedRejection(harness);
        }

        @Test
        @Tag("e2e-full")
        void x4ReplyPayloadAndHiddenParentGraceful() throws Exception {
            ExtraFeaturesJourneys.replyPayloadAndHiddenParentGraceful(harness);
        }

        @Test
        @Tag("e2e-full")
        void x5UnreadCounterMarkReadAndOrder() throws Exception {
            ExtraFeaturesJourneys.unreadCounterMarkReadAndConversationOrder(harness);
        }

        @Test
        @Tag("e2e-full")
        void x6DmAndGroupCursorPagination() throws Exception {
            ExtraFeaturesJourneys.dmAndGroupHistoryCursorPagination(harness);
        }

        @Test
        @Tag("e2e-full")
        void x7PresencePushAndAbruptDisconnect() throws Exception {
            ExtraFeaturesJourneys.friendPresencePushAndAbruptDisconnect(harness);
        }

        @Test
        @Tag("e2e-full")
        void x8GroupUpdatedPushAndLastMemberLeave() throws Exception {
            ExtraFeaturesJourneys.groupUpdatedPushAndLastMemberLeave(harness);
        }

        @Test
        @Tag("e2e-full")
        void x9AccountLockedNoAutoReconnectAndLogoutClean() throws Exception {
            ExtraFeaturesJourneys.accountLockedNoAutoReconnectAndLogoutNoRace(harness);
        }

        @Test
        @Tag("e2e-full")
        void x10LlmFourStylesAndErrorPaths() throws Exception {
            ExtraFeaturesJourneys.llmFourStylesValidationAndErrorPaths(harness);
        }

        @Test
        @Tag("e2e-full")
        void x13x14MultiHideAndAdminDateRangeGuards() throws Exception {
            ExtraFeaturesJourneys.multiMessageHideAndAdminDateRangeValidation(harness);
        }
    }
}
