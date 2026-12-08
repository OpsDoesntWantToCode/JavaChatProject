package admin.network;

import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;

/**
 * Lỗi phía client Admin. {@code networkError = true} cho lỗi kết nối/timeout/phản hồi hỏng,
 * {@code false} cho lỗi nghiệp vụ do Server trả về. Thông điệp luôn là tiếng Việt hiển thị được.
 */
public final class AdminClientException extends RuntimeException {
    private static final String MSG_FAILED = "Thao tác thất bại.";

    private final boolean networkError;

    public AdminClientException(String message, boolean networkError) {
        super(message);
        this.networkError = networkError;
    }

    public boolean networkError() {
        return networkError;
    }

    /** Thông điệp hiển thị cho người dùng; gỡ các lớp bọc của future. */
    public static String messageOf(Throwable error) {
        Throwable cause = unwrap(error);
        if (cause instanceof AdminClientException ex && ex.getMessage() != null && !ex.getMessage().isBlank()) {
            return ex.getMessage();
        }
        return MSG_FAILED;
    }

    /** {@code true} chỉ khi lỗi gốc là {@link AdminClientException} do mạng. */
    public static boolean isNetwork(Throwable error) {
        return unwrap(error) instanceof AdminClientException ex && ex.networkError();
    }

    private static Throwable unwrap(Throwable error) {
        Throwable current = error;
        while ((current instanceof CompletionException || current instanceof ExecutionException)
                && current.getCause() != null) {
            current = current.getCause();
        }
        return current;
    }
}
