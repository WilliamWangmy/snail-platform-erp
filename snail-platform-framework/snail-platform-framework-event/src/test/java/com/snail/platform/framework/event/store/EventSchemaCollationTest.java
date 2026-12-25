package com.snail.platform.framework.event.store;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class EventSchemaCollationTest {

    @Test
    void consumerNameIsCaseSensitiveInBothMysqlTables() throws IOException {
        for (String resource : new String[]{
                "META-INF/snail-event/outbox-mysql.sql", "META-INF/snail-event/inbox-mysql.sql"}) {
            try (InputStream stream = getClass().getClassLoader().getResourceAsStream(resource)) {
                assertThat(stream).as(resource).isNotNull();
                String ddl = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
                assertThat(ddl).as(resource)
                        .contains("consumer_name VARCHAR(128) COLLATE utf8mb4_0900_as_cs NOT NULL");
            }
        }
    }
}
