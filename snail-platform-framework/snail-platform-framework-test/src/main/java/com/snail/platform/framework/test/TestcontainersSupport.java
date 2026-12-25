package com.snail.platform.framework.test;

import java.util.regex.Pattern;

import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * 显式集成测试的容器工厂，只提供配置而不会启动容器、建表、迁移或注入 Spring 属性。
 */
public final class TestcontainersSupport {

    /** 默认 MySQL 镜像，固定主版本并采用项目基线的 8.4。 */
    static final String DEFAULT_MYSQL_IMAGE = "mysql:8.4";

    /** 兼容性声明的基准数据库镜像。 */
    private static final String MYSQL_COMPATIBLE_BASE = "mysql";

    /** 仅用于容器内验收的非敏感测试库名。 */
    private static final String TEST_DATABASE = "snail_test";

    /** 仅用于容器内验收的非敏感测试用户名。 */
    private static final String TEST_USERNAME = "snail_test";

    /** 仅用于容器内验收的非敏感测试口令。 */
    private static final String TEST_PASSWORD = "snail_test";

    /** 允许的 MySQL 8 主版本标签前缀。 */
    private static final Pattern MYSQL_8_VERSION = Pattern.compile("^8(?:$|[._+-].*)");

    private TestcontainersSupport() {
    }

    /**
     * 创建默认使用 mysql:8.4 的未启动 MySQL 容器，随机映射端口且禁用 reuse。
     *
     * @return 配置好测试凭据但尚未启动的 MySQLContainer
     */
    public static MySQLContainer<?> mysql() {
        return mysql(DEFAULT_MYSQL_IMAGE);
    }

    /**
     * 创建使用指定 MySQL 8 兼容镜像的未启动容器，适用于显式选择内部镜像仓库的同主版本镜像。
     *
     * <p>调用方负责保证镜像确为 MySQL 8 兼容镜像；本方法校验标签的主版本为 8，
     * 不读取凭据或系统属性，不启动容器。</p>
     *
     * @param dockerImageName MySQL 8 兼容镜像名称，必须带有 8 主版本标签
     * @return 配置好测试凭据、随机端口且禁用 reuse 的 MySQLContainer
     * @throws IllegalArgumentException 镜像名为空、无法解析或主版本不是 8 时抛出
     */
    public static MySQLContainer<?> mysql(String dockerImageName) {
        MySQLContainer<?> container = new MySQLContainer<>(mysqlImage(dockerImageName));
        container.withDatabaseName(TEST_DATABASE)
                .withUsername(TEST_USERNAME)
                .withPassword(TEST_PASSWORD)
                .withReuse(false);
        return container;
    }

    /**
     * 解析并校验测试镜像，独立于容器对象以支持不启动 Docker 的配置测试。
     *
     * @param dockerImageName MySQL 8 兼容镜像名称
     * @return 已声明与 mysql 兼容的镜像名
     */
    static DockerImageName mysqlImage(String dockerImageName) {
        if (dockerImageName == null || dockerImageName.isBlank()) {
            throw new IllegalArgumentException("dockerImageName must not be blank");
        }
        DockerImageName image = DockerImageName.parse(dockerImageName);
        String version = image.getVersionPart();
        if (!MYSQL_8_VERSION.matcher(version).matches()) {
            throw new IllegalArgumentException(
                    "MySQL test image must use major version 8, actual version: " + version);
        }
        return image.asCompatibleSubstituteFor(MYSQL_COMPATIBLE_BASE);
    }
}
