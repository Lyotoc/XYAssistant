package com.feijimiao.xianyuassistant.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.test.util.ReflectionTestUtils;

import javax.sql.DataSource;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DatabaseConfigTest {

    @TempDir
    Path tempDir;

    @Test
    void configuresEveryConnectionForConcurrentAccess() throws Exception {
        DatabaseConfig config = new DatabaseConfig();
        ReflectionTestUtils.setField(config, "databaseUrl",
                "jdbc:sqlite:" + tempDir.resolve("test.db"));
        ReflectionTestUtils.setField(config, "busyTimeout", 5000);

        DataSource dataSource = config.dataSource();

        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {
            assertEquals("wal", queryString(statement, "PRAGMA journal_mode"));
            assertEquals(1, queryInt(statement, "PRAGMA synchronous"));
            assertEquals(5000, queryInt(statement, "PRAGMA busy_timeout"));
        }
    }

    private String queryString(Statement statement, String sql) throws Exception {
        try (ResultSet resultSet = statement.executeQuery(sql)) {
            return resultSet.getString(1);
        }
    }

    private int queryInt(Statement statement, String sql) throws Exception {
        try (ResultSet resultSet = statement.executeQuery(sql)) {
            return resultSet.getInt(1);
        }
    }
}
