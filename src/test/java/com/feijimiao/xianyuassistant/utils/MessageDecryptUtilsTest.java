package com.feijimiao.xianyuassistant.utils;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.msgpack.core.MessageBufferPacker;
import org.msgpack.core.MessagePack;

import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;

class MessageDecryptUtilsTest {
    @Test
    @DisplayName("合法 MessagePack 消息可解密为 JSON")
    void MessageDecryptUtils_validMessage_decrypts() throws Exception {
        byte[] packed;
        try (MessageBufferPacker packer = MessagePack.newDefaultBufferPacker()) {
            packer.packMapHeader(2).packString("msg").packString("你好").packString("count").packInt(2);
            packed = packer.toByteArray();
        }
        assertEquals("{\"msg\":\"你好\",\"count\":2}",
                MessageDecryptUtils.decrypt(Base64.getEncoder().encodeToString(packed)));
    }

    @Test
    @DisplayName("非法消息由工具内部处理并返回 null")
    void MessageDecryptUtils_invalidMessage_throws() {
        assertDoesNotThrow(() -> MessageDecryptUtils.decrypt("%%%not-base64%%%"));
        assertNull(MessageDecryptUtils.decrypt("%%%not-base64%%%"));
    }
}
