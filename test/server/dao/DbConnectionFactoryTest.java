package server.dao;

import org.junit.jupiter.api.Test;
import server.config.ServerConfig;

import java.io.IOException;
import java.net.ServerSocket;
import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Kiểm thử dựng URL JDBC, kiểm tra tham số đầu vào và cơ chế thất bại nhanh của {@link DbConnectionFactory}.
 */
class DbConnectionFactoryTest {

    @Test
    void buildsJdbcUrlFromServerConfig() {
        ServerConfig config = ServerConfig.defaults();
        DbConnectionFactory factory = new DbConnectionFactory(config);

        assertEquals("jdbc:postgresql://localhost:5432/java_chat_db", factory.jdbcUrl());
        assertEquals("postgres", factory.username());
    }

    @Test
    void rejectsInvalidConstructorArguments() {
        assertThrows(NullPointerException.class, () -> new DbConnectionFactory((ServerConfig) null));
        assertThrows(NullPointerException.class, () -> new DbConnectionFactory((ServerConfig.DbConfig) null));
        assertThrows(IllegalArgumentException.class, () -> new DbConnectionFactory(" ", "postgres", "pw"));
        assertThrows(IllegalArgumentException.class,
                () -> new DbConnectionFactory("jdbc:mysql://localhost:3306/db", "postgres", "pw"));
        assertThrows(IllegalArgumentException.class,
                () -> new DbConnectionFactory("jdbc:postgresql://localhost:5432/db", "   ", "pw"));
    }

    @Test
    void failsFastWhenPostgresPortIsUnavailable() throws IOException {
        int unusedPort;
        try (ServerSocket socket = new ServerSocket(0)) {
            unusedPort = socket.getLocalPort();
        }
        DbConnectionFactory factory = new DbConnectionFactory(
                "jdbc:postgresql://127.0.0.1:" + unusedPort + "/java_chat_db",
                "postgres",
                "invalid"
        );

        assertThrows(SQLException.class, factory::verifyConnection);
    }
}
