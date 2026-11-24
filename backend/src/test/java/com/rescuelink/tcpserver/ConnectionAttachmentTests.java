package com.rescuelink.tcpserver;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for ConnectionAttachment frame decoding, partial reads, and framing validation.
 */
class ConnectionAttachmentTests {

    private ConnectionAttachment attachment;

    @BeforeEach
    void setUp() {
        attachment = new ConnectionAttachment(1024, 65536);
    }

    @Test
    void defaultConstructor_shouldInitializeTimestamps() {
        ConnectionAttachment defaultAttachment = new ConnectionAttachment();

        assertNotNull(defaultAttachment.getConnectedAt());
        assertNotNull(defaultAttachment.getLastActivityAt());
        assertNull(defaultAttachment.getAmbulanceId());
        assertEquals(ConnectionAttachment.DEFAULT_MAX_FRAME_SIZE, defaultAttachment.getMaxFrameSize());
    }

    @Test
    void singleCompleteFrame_shouldDecodeSuccessfully() {
        String json = "{\"type\":\"HELLO\",\"ambulanceId\":\"AMB-01\"}";
        ByteBuffer frame = ConnectionAttachment.encodeFrame(json);

        attachment.feedBytes(frame.array());
        List<String> messages = attachment.extractFrames();

        assertEquals(1, messages.size());
        assertEquals(json, messages.get(0));
    }

    @Test
    void multipleFramesInSingleRead_shouldDecodeAllFrames() {
        String msg1 = "{\"type\":\"HELLO\",\"ambulanceId\":\"AMB-01\"}";
        String msg2 = "{\"type\":\"DELIVERED\",\"assignmentId\":10}";
        String msg3 = "{\"type\":\"CONFIRM\",\"actionId\":20,\"status\":\"ACCEPTED\"}";

        ByteBuffer buf1 = ConnectionAttachment.encodeFrame(msg1);
        ByteBuffer buf2 = ConnectionAttachment.encodeFrame(msg2);
        ByteBuffer buf3 = ConnectionAttachment.encodeFrame(msg3);

        ByteBuffer combined = ByteBuffer.allocate(buf1.remaining() + buf2.remaining() + buf3.remaining());
        combined.put(buf1).put(buf2).put(buf3);

        attachment.feedBytes(combined.array());
        List<String> messages = attachment.extractFrames();

        assertEquals(3, messages.size());
        assertEquals(msg1, messages.get(0));
        assertEquals(msg2, messages.get(1));
        assertEquals(msg3, messages.get(2));
    }

    @Test
    void fragmentedHeader_shouldWaitUntilHeaderCompletes() {
        String json = "{\"type\":\"HELLO\",\"ambulanceId\":\"AMB-02\"}";
        ByteBuffer frame = ConnectionAttachment.encodeFrame(json);
        byte[] fullBytes = frame.array();

        // Feed only 2 bytes of the 4-byte length prefix
        attachment.feedBytes(new byte[]{fullBytes[0], fullBytes[1]});
        List<String> firstExtraction = attachment.extractFrames();
        assertEquals(0, firstExtraction.size(), "Should not extract anything with partial header");

        // Feed remaining 2 bytes of header + entire payload
        byte[] rest = new byte[fullBytes.length - 2];
        System.arraycopy(fullBytes, 2, rest, 0, rest.length);
        attachment.feedBytes(rest);

        List<String> secondExtraction = attachment.extractFrames();
        assertEquals(1, secondExtraction.size());
        assertEquals(json, secondExtraction.get(0));
    }

    @Test
    void fragmentedPayload_shouldWaitUntilFullPayloadArrives() {
        String json = "{\"type\":\"HELLO\",\"ambulanceId\":\"AMB-03\",\"longNote\":\"Extended description payload text\"}";
        ByteBuffer frame = ConnectionAttachment.encodeFrame(json);
        byte[] fullBytes = frame.array();

        // Feed 4-byte header + first 10 bytes of payload
        byte[] chunk1 = new byte[14];
        System.arraycopy(fullBytes, 0, chunk1, 0, 14);
        attachment.feedBytes(chunk1);

        List<String> firstExtraction = attachment.extractFrames();
        assertEquals(0, firstExtraction.size(), "Partial payload should yield no messages");

        // Feed rest of payload
        byte[] chunk2 = new byte[fullBytes.length - 14];
        System.arraycopy(fullBytes, 14, chunk2, 0, chunk2.length);
        attachment.feedBytes(chunk2);

        List<String> secondExtraction = attachment.extractFrames();
        assertEquals(1, secondExtraction.size());
        assertEquals(json, secondExtraction.get(0));
    }

    @Test
    void invalidLengthPrefix_zeroOrNegative_shouldThrowIllegalArgumentException() {
        ByteBuffer badHeader = ByteBuffer.allocate(4);
        badHeader.putInt(0); // 0 length invalid

        attachment.feedBytes(badHeader.array());
        assertThrows(IllegalArgumentException.class, () -> attachment.extractFrames());
    }

    @Test
    void invalidLengthPrefix_exceedingMax_shouldThrowIllegalArgumentException() {
        ByteBuffer badHeader = ByteBuffer.allocate(4);
        badHeader.putInt(70000); // 70 KB > 64 KB max

        attachment.feedBytes(badHeader.array());
        assertThrows(IllegalArgumentException.class, () -> attachment.extractFrames());
    }

    @Test
    void encodeFrame_producesCorrectBigEndianLengthAndUtf8Bytes() {
        String json = "{\"test\":true}";
        ByteBuffer encoded = ConnectionAttachment.encodeFrame(json);

        int length = encoded.getInt();
        byte[] expectedUtf8 = json.getBytes(StandardCharsets.UTF_8);

        assertEquals(expectedUtf8.length, length);
        byte[] actualPayload = new byte[encoded.remaining()];
        encoded.get(actualPayload);
        assertArrayEquals(expectedUtf8, actualPayload);
    }

    @Test
    void ambulanceId_andActivityTracking() {
        attachment.setAmbulanceId("AMB-01");
        assertEquals("AMB-01", attachment.getAmbulanceId());

        attachment.updateActivity();
        assertNotNull(attachment.getLastActivityAt());
    }
}
