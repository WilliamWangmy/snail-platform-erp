package com.snail.platform.framework.core.util;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

/**
 * HTTP/URL 工具测试。
 */
class HttpUtilsTest {

    @Test
    void shouldBuildBasicAuthAndRejectNullCredentials() {
        assertThat(HttpUtils.basicAuth("user", "pass")).isEqualTo("Basic dXNlcjpwYXNz");
        assertThat(HttpUtils.basicAuth("user", "")).isEqualTo("Basic dXNlcjo=");
        assertThatNullPointerException()
                .isThrownBy(() -> HttpUtils.basicAuth(null, "pass"))
                .withMessage("username must not be null");
        assertThatNullPointerException()
                .isThrownBy(() -> HttpUtils.basicAuth("user", null))
                .withMessage("password must not be null");
    }

    @Test
    void shouldStripAllTrailingSlashesAndKeepRoot() {
        assertThat(HttpUtils.stripTrailingSlash(null)).isNull();
        assertThat(HttpUtils.stripTrailingSlash("")).isEmpty();
        assertThat(HttpUtils.stripTrailingSlash("/")).isEqualTo("/");
        assertThat(HttpUtils.stripTrailingSlash("///")).isEqualTo("/");
        assertThat(HttpUtils.stripTrailingSlash("/api///")).isEqualTo("/api");
        assertThat(HttpUtils.stripTrailingSlash("http://host/api/")).isEqualTo("http://host/api");
        assertThat(HttpUtils.stripTrailingSlash("api")).isEqualTo("api");
    }

    @Test
    void shouldJoinPathsWithoutBreakingRootOrProducingDoubleSlashes() {
        assertThat(HttpUtils.joinPath("/", "users")).isEqualTo("/users");
        assertThat(HttpUtils.joinPath("///", "/users")).isEqualTo("/users");
        assertThat(HttpUtils.joinPath("/api/", "/users")).isEqualTo("/api/users");
        assertThat(HttpUtils.joinPath("http://host///", "//api/")).isEqualTo("http://host/api/");
        assertThat(HttpUtils.joinPath("/api", "")).isEqualTo("/api");
        assertThat(HttpUtils.joinPath("", "/users")).isEqualTo("/users");
        assertThat(HttpUtils.joinPath(null, "users")).isEqualTo("users");
    }
}
