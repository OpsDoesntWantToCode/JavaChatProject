package admin.presentation;

/** Trang trong sidebar Admin: được tải lại mỗi lần hiện và khi bấm Làm mới. */
interface AdminPage {
    void reload();

    /** Dọn timer/tác vụ nền khi chuyển sang trang khác hoặc đăng xuất. */
    default void deactivate() {
    }
}
