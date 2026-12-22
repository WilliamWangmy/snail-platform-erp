package com.snail.platform.framework.i18n;

import com.snail.platform.framework.core.error.CommonErrorCode;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import static org.assertj.core.api.Assertions.assertThat;

class I18nResourcesTest {

    private static final String BASENAME = "i18n/messages";

    @Test
    void shouldKeepBaseSimplifiedChineseAndEnglishResourceKeysAndValuesInSync() throws IOException {
        Map<String, String> base = loadBundle(BASENAME + ".properties");
        Map<String, String> simplifiedChinese = loadBundle(BASENAME + "_zh_CN.properties");
        Map<String, String> americanEnglish = loadBundle(BASENAME + "_en_US.properties");

        assertThat(base).isNotEmpty();
        assertThat(simplifiedChinese.keySet()).containsExactlyInAnyOrderElementsOf(base.keySet());
        assertThat(americanEnglish.keySet()).containsExactlyInAnyOrderElementsOf(base.keySet());
        assertThat(base).isEqualTo(simplifiedChinese);
        for (Map<String, String> bundle : Arrays.asList(base, simplifiedChinese, americanEnglish)) {
            bundle.forEach((key, value) -> assertThat(value)
                    .as("message %s in %s", key, bundle).isNotBlank());
        }
        assertThat(simplifiedChinese.get("snail.common.error.not-found")).isEqualTo("请求的资源不存在");
        assertThat(americanEnglish.get("snail.common.error.not-found")).isEqualTo("The requested resource was not found");
    }

    @Test
    void shouldContainExactlyAllCommonErrorCodeMessageKeysInEveryLocale() throws IOException {
        Set<String> expectedErrorKeys = Arrays.stream(CommonErrorCode.values())
                .map(CommonErrorCode::messageKey)
                .collect(Collectors.toSet());
        for (String suffix : Arrays.asList(".properties", "_zh_CN.properties", "_en_US.properties")) {
            Map<String, String> bundle = loadBundle(BASENAME + suffix);
            Set<String> commonErrorKeys = bundle.keySet().stream()
                    .filter(key -> key.startsWith("snail.common.error."))
                    .collect(Collectors.toSet());

            assertThat(commonErrorKeys)
                    .as("common error keys in %s%s", BASENAME, suffix)
                    .containsExactlyInAnyOrderElementsOf(expectedErrorKeys);
        }
    }

    private static Map<String, String> loadBundle(String classpathLocation) throws IOException {
        ClassPathResource resource = new ClassPathResource(classpathLocation);
        assertThat(resource.exists()).as("resource %s exists", classpathLocation).isTrue();
        Properties properties = new Properties();
        try (InputStream inputStream = resource.getInputStream();
             InputStreamReader reader = new InputStreamReader(inputStream, StandardCharsets.UTF_8)) {
            properties.load(reader);
        }
        Map<String, String> result = new TreeMap<>();
        for (String key : properties.stringPropertyNames()) {
            result.put(key, properties.getProperty(key));
        }
        return result;
    }
}
