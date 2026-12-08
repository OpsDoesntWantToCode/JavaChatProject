package admin.network;

import shared.dto.AccountLockedPushDTO;

/** Sự kiện kết nối của Admin Client. Được gọi từ luồng nền; UI tự bọc {@code Platform.runLater}. */
public interface AdminConnectionListener {
    void onAccountLocked(AccountLockedPushDTO dto);

    void onConnectionLost(String message);
}
