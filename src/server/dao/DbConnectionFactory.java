package server.dao;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Objects;
import java.util.Properties;
import server.config.ServerConfig;

/**
 * Factory cung cấp kết nối JDBC tới PostgreSQL từ cấu hình Server.
 * Người gọi bắt buộc bọc {@link Connection} trong {@code try-with-resources}.
 */
public final class DbConnectionFactory {
    private static final String POSTGRES_PREFIX = "jdbc:postgresql:";
    private static final String CONNECT_TIMEOUT_SECONDS = "5";
    private static final String SOCKET_TIMEOUT_SECONDS = "30";

    private final String jdbcUrl;
    private final String username;
    private final String password;

    public DbConnectionFactory(ServerConfig config) {
        this(Objects.requireNonNull(config, "config").db());
    }

    public DbConnectionFactory(ServerConfig.DbConfig dbConfig) {
        this(
                Objects.requireNonNull(dbConfig, "dbConfig").jdbcUrl(),
                dbConfig.username(),
                dbConfig.password()
        );
    }

    public DbConnectionFactory(String jdbcUrl, String username, String password) {
        if (jdbcUrl == null || jdbcUrl.isBlank() || !jdbcUrl.trim().startsWith(POSTGRES_PREFIX)) {
            throw new IllegalArgumentException("jdbcUrl phải bắt đầu bằng " + POSTGRES_PREFIX);
        }
        if (username == null || username.isBlank()) {
            throw new IllegalArgumentException("db.username không được để trống");
        }
        this.jdbcUrl = jdbcUrl.trim();
        this.username = username.trim();
        this.password = password == null ? "" : password;
    }

    public String jdbcUrl() {
        return jdbcUrl;
    }

    public String username() {
        return username;
    }

    /** Mở một {@link Connection} mới tới PostgreSQL; người gọi chịu trách nhiệm đóng bằng try-with-resources. */
    public Connection getConnection() throws SQLException {
        Properties props = new Properties();
        props.setProperty("user", username);
        props.setProperty("password", password);
        props.setProperty("connectTimeout", CONNECT_TIMEOUT_SECONDS);
        props.setProperty("socketTimeout", SOCKET_TIMEOUT_SECONDS);
        return DriverManager.getConnection(jdbcUrl, props);
    }

    /** Kiểm tra nhanh khả năng bắt tay và xác thực kết nối tới PostgreSQL. */
    public void verifyConnection() throws SQLException {
        try (Connection conn = getConnection()) {
            if (!conn.isValid(3)) {
                throw new SQLException("Kết nối PostgreSQL không phản hồi isValid(3)");
            }
        }
    }
}
