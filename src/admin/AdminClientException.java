package admin;

/**
 * Lỗi phía client Admin. {@code networkError = true} cho lỗi kết nối/timeout/phản hồi hỏng,
 * {@code false} cho lỗi nghiệp vụ do Server trả về. Thông điệp luôn là tiếng Việt hiển thị được.
 */
public final class AdminClientException extends RuntimeException {
    private final boolean networkError;

    public AdminClientException(String message, boolean networkError) {
        super(message);
        this.networkError = networkError;
    }

    public boolean networkError() {
        return networkError;
    }
}
