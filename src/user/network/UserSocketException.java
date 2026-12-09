package user.network;

/**
 * Ngoại lệ tầng giao tiếp TCP Socket của User Client.
 * Phân biệt lỗi mạng/timeout ({@code networkError = true}) với lỗi nghiệp vụ từ Server.
 */
public final class UserSocketException extends RuntimeException {
    private final boolean networkError;

    public UserSocketException(String message, boolean networkError) {
        super(message);
        this.networkError = networkError;
    }

    public UserSocketException(String message, boolean networkError, Throwable cause) {
        super(message, cause);
        this.networkError = networkError;
    }

    public boolean isNetworkError() {
        return networkError;
    }
}
