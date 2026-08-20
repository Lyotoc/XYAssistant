package com.feijimiao.xianyuassistant.config;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class MessageCacheSchemaTest {

    @Test
    void schemaMigrationParserDiscoversMessageSourceColumnAndPollIndex() {
        var schema = new SqlSchemaParser().parseSchemaFile("sql/schema.sql");
        var messageTable = schema.getTables().get("xianyu_chat_message");

        assertTrue(messageTable.getColumns().stream()
                .anyMatch(column -> "message_source".equals(column.getName())
                        && column.getDefinition().contains("DEFAULT 'WEBSOCKET'")));
        assertTrue(schema.getIndexes().containsKey("idx_chat_message_poll"));
    }
}
