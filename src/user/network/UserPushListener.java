package user.network;

import shared.dto.AccountLockedPushDTO;
import shared.dto.DirectMessageDTO;
import shared.dto.FriendRequestDTO;
import shared.dto.FriendStatusPushDTO;
import shared.dto.GroupMessageDTO;
import shared.dto.GroupUpdatedPushDTO;
import shared.dto.UserDTO;

/**
 * Giao diện lắng nghe các sự kiện đẩy realtime (PUSH_*) và trạng thái kết nối từ {@link UserSocketClient}.
 * Các phương thức được gọi từ luồng nền; lớp UI cần bọc cập nhật giao diện trong {@code Platform.runLater}.
 */
public interface UserPushListener {

    enum ConnectionState {
        DISCONNECTED,
        CONNECTING,
        CONNECTED,
        RECONNECTING
    }

    default void onDmNew(DirectMessageDTO message) {
    }

    default void onGroupMessageNew(GroupMessageDTO message) {
    }

    default void onFriendRequest(FriendRequestDTO request) {
    }

    default void onFriendStatus(FriendStatusPushDTO status) {
    }

    default void onGroupUpdated(GroupUpdatedPushDTO update) {
    }

    default void onAccountLocked(AccountLockedPushDTO locked) {
    }

    default void onConnectionStateChanged(ConnectionState state, String detail) {
    }

    default void onReconnected(UserDTO refreshedUser) {
    }

    default void onSessionExpired(String reason) {
    }
}
