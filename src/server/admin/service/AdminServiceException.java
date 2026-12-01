package server.admin.service;

/** Lỗi nghiệp vụ Admin mang thông điệp tiếng Việt an toàn để trả thẳng cho client. */
public class AdminServiceException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    public AdminServiceException(String message) {
        super(message);
    }
}
