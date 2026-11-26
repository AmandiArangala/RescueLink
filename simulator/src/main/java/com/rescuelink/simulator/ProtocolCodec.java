package com.rescuelink.simulator;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.nio.ByteBuffer;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

public final class ProtocolCodec {
    private final ObjectMapper mapper = new ObjectMapper();

    public ByteBuffer encode(ObjectNode message) {
        try {
            byte[] json = mapper.writeValueAsBytes(message);
            ByteBuffer frame = ByteBuffer.allocate(4 + json.length);
            frame.putInt(json.length);
            frame.put(json);
            frame.flip();
            return frame;
        } catch (Exception exception) {
            throw new IllegalStateException("Unable to encode protocol frame", exception);
        }
    }

    public JsonNode parseFrame(byte[] frame) {
        try {
            return mapper.readTree(frame);
        } catch (Exception exception) {
            throw new IllegalArgumentException("Invalid UTF-8 JSON frame", exception);
        }
    }

    public ObjectNode baseMessage(String type, String ambulanceId) {
        ObjectNode message = mapper.createObjectNode();
        message.put("type", type);
        message.put("ambulanceId", ambulanceId);
        message.put("timestampEpochMs", Instant.now().toEpochMilli());
        return message;
    }

    public static String text(JsonNode message, String field) {
        JsonNode value = message.get(field);
        return value == null || value.isNull() ? null : value.asText();
    }

    public static Long longValue(JsonNode message, String field) {
        JsonNode value = message.get(field);
        return value == null || value.isNull() ? null : value.asLong();
    }

    public static final class FramedReader {
        private final ProtocolCodec codec;
        private byte[] buffered = new byte[0];

        public FramedReader(ProtocolCodec codec) {
            this.codec = codec;
        }

        public List<JsonNode> append(byte[] bytes) {
            byte[] combined = new byte[buffered.length + bytes.length];
            System.arraycopy(buffered, 0, combined, 0, buffered.length);
            System.arraycopy(bytes, 0, combined, buffered.length, bytes.length);
            buffered = combined;

            List<JsonNode> messages = new ArrayList<>();
            int offset = 0;
            while (buffered.length - offset >= 4) {
                int length = ByteBuffer.wrap(buffered, offset, 4).getInt();
                if (length < 0 || length > 16 * 1024 * 1024) {
                    throw new IllegalArgumentException("Invalid frame length: " + length);
                }
                if (buffered.length - offset - 4 < length) {
                    break;
                }
                byte[] json = new byte[length];
                System.arraycopy(buffered, offset + 4, json, 0, length);
                messages.add(codec.parseFrame(json));
                offset += 4 + length;
            }

            if (offset > 0) {
                byte[] remaining = new byte[buffered.length - offset];
                System.arraycopy(buffered, offset, remaining, 0, remaining.length);
                buffered = remaining;
            }
            return messages;
        }
    }
}
