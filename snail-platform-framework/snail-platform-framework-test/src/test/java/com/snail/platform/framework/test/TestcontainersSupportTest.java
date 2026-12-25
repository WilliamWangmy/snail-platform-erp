package com.snail.platform.framework.test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.Test;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * 验证 MySQL 容器工厂的未启动配置、默认镜像、测试凭据、随机端口和版本校验，不触发 Docker。
 */
class TestcontainersSupportTest {

    @Test
    void createsUnstartedMysql84ContainerWithTestCredentialsAndNoReuse() {
        MySQLContainer<?> container = TestcontainersSupport.mysql();

        assertThat(TestcontainersSupport.DEFAULT_MYSQL_IMAGE).isEqualTo("mysql:8.4");
        assertThat(container.getDatabaseName()).isEqualTo("snail_test");
        assertThat(container.getUsername()).isEqualTo("snail_test");
        assertThat(container.getPassword()).isEqualTo("snail_test");
        assertThat(container.getExposedPorts()).contains(3306);
        assertThat(container.getPortBindings()).isEmpty();
        assertThat(container.isShouldBeReused()).isFalse();
    }

    @Test
    void returnsNewContainerInstanceForEveryFactoryCall() {
        MySQLContainer<?> first = TestcontainersSupport.mysql();
        MySQLContainer<?> second = TestcontainersSupport.mysql();

        assertThat(second).isNotSameAs(first);
        assertThat(second.isShouldBeReused()).isFalse();
    }

    @Test
    void acceptsExplicitMysql8ImagesFromInternalRegistry() {
        for (String image : new String[] {
                "mysql:8",
                "mysql:8.4.6",
                "mysql:8.4.6-oraclelinux9",
                "docker.io/library/mysql:8.4.0",
                "registry.example.com:5000/team/mysql:8.4.2"
        }) {
            MySQLContainer<?> container = TestcontainersSupport.mysql(image);
            DockerImageName configured = TestcontainersSupport.mysqlImage(image);

            assertThat(configured.getVersionPart()).as("configured image [%s]", image)
                    .isEqualTo(DockerImageName.parse(image).getVersionPart());
            assertThat(configured.isCompatibleWith(DockerImageName.parse("mysql"))).isTrue();
            assertThat(container.isShouldBeReused()).isFalse();
        }
    }

    @Test
    void rejectsBlankNullAndNonMysql8ImageVersions() {
        for (String image : new String[] {
                "mysql",
                "mysql:latest",
                "mysql:9.4",
                "mysql:8x",
                "mysql:5.7"
        }) {
            assertThatIllegalArgumentException()
                    .as("configured image [%s]", image)
                    .isThrownBy(() -> TestcontainersSupport.mysql(image))
                    .withMessageContaining("major version 8");
        }
        assertThatIllegalArgumentException()
                .isThrownBy(() -> TestcontainersSupport.mysql(null))
                .withMessageContaining("must not be blank");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> TestcontainersSupport.mysql("   "))
                .withMessageContaining("must not be blank");
    }
}
