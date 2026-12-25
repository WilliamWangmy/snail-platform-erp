package com.snail.platform.framework.test;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * 需要 Docker 的真实 MySQL 8.4 容器验收，默认被 docker 标签排除，仅在显式启用时运行。
 */
@Tag("docker")
@Testcontainers
class TestcontainersSupportDockerTest {

    /** 由 Testcontainers JUnit 5 扩展在每个测试类开始前启动、全部用例结束后停止的容器。 */
    @Container
    static final MySQLContainer<?> MYSQL = TestcontainersSupport.mysql();

    @Test
    void startsRealMysql84AndProvidesWorkingJdbcConnection() throws Exception {
        assertThat(MYSQL.isRunning()).isTrue();
        assertThat(MYSQL.getDockerImageName()).isEqualTo("mysql:8.4");

        try (Connection connection = DriverManager.getConnection(
                MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())) {
            DatabaseMetaData metadata = connection.getMetaData();
            assertThat(metadata.getDatabaseProductName()).isEqualToIgnoringCase("MySQL");
            assertThat(metadata.getDatabaseProductVersion()).startsWith("8.4");

            try (Statement statement = connection.createStatement();
                 ResultSet resultSet = statement.executeQuery("SELECT DATABASE()")) {
                assertThat(resultSet.next()).isTrue();
                assertThat(resultSet.getString(1)).isEqualTo("snail_test");
            }
        }
    }
}
