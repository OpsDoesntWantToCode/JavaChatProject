package server.service;

/**
 * Ngoại lệ nghiệp vụ phía Server mang thông điệp tiếng Việt an toàn để trả thẳng cho Client.
 */
public class ServiceException extends RuntimeException {
    public ServiceException(String message) {
        super(message);
    }

    public ServiceException(String message, Throwable cause) {
        super(message, cause);
    }
}
