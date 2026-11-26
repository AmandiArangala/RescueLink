package com.rescuelink.tcpserver;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Per-connection attachment state for non-blocking Java NIO SocketChannel communication.
 * Manages frame decoding for the RescueLink protocol:
 *   [4-byte big-endian integer length prefix][UTF-8 JSON payload]
 * Handles TCP fragmentation, stream coalescing, and partial reads matching docs/api-contract.md.
 */
public class ConnectionAttachment {

    public static final int DEFAULT_BUFFER_SIZE = 8192;
    public static final int DEFAULT_MAX_FRAME_SIZE = 65536; // 64 KB

    private final int maxFrameSize;
    private ByteBuffer readBuffer;
    private String ambulanceId;
    private final Instant connectedAt;
    private Instant lastActivityAt;

    public ConnectionAttachment() {
        this(DEFAULT_BUFFER_SIZE, DEFAULT_MAX_FRAME_SIZE);
    }

    public ConnectionAttachment(int initialBufferSize, int maxFrameSize) {
        this.maxFrameSize = maxFrameSize;
        this.readBuffer = ByteBuffer.allocate(Math.max(initialBufferSize, 1024));
        this.connectedAt = Instant.now();
        this.lastActivityAt = this.connectedAt;
    }

    /**
     * Reads available bytes from the socket channel into the accumulator buffer,
     * and decodes all fully arrived framed messages.
     *
     * @param channel the non-blocking SocketChannel ready for OP_READ
     * @return list of complete UTF-8 JSON message strings (empty if partial frame)
     * @throws IOException if channel read encounters an I/O error or EOF (-1)
     * @throws IllegalArgumentException if an invalid or oversized frame length is encountered
     */
    public List<String> readFrames(SocketChannel channel) throws IOException {
        int bytesRead = channel.read(readBuffer);
        if (bytesRead == -1) {
            throw new IOException("Socket channel closed by remote peer (EOF)");
        }

        if (bytesRead > 0) {
            this.lastActivityAt = Instant.now();
        }

        return extractFrames();
    }

    /**
     * Extracts all complete framed messages currently in the read buffer.
     * Safe to invoke with in-memory buffers during unit testing.
     */
    public List<String> extractFrames() {
        readBuffer.flip();
        List<String> messages = new ArrayList<>();

        while (readBuffer.remaining() >= 4) {
            int markPos = readBuffer.position();
            int frameLength = readBuffer.getInt();

            if (frameLength <= 0 || frameLength > maxFrameSize) {
                throw new IllegalArgumentException(
                        "Invalid TCP frame length: " + frameLength + " bytes (allowed range: 1.." + maxFrameSize + ")"
                );
            }

            // Check if buffer capacity needs expansion to hold the incoming frame
            if (frameLength + 4 > readBuffer.capacity()) {
                readBuffer.position(markPos);
                expandBuffer(frameLength + 4);
                break;
            }

            // Check if full payload has arrived
            if (readBuffer.remaining() < frameLength) {
                // Not enough bytes yet; rewind position to before the 4-byte length prefix
                readBuffer.position(markPos);
                break;
            }

            // Extract complete payload
            byte[] payload = new byte[frameLength];
            readBuffer.get(payload);
            messages.add(new String(payload, StandardCharsets.UTF_8));
        }

        readBuffer.compact();
        return messages;
    }

    /**
     * Helper to feed raw bytes directly into the attachment's read buffer (used for testing).
     */
    public void feedBytes(byte[] bytes) {
        if (readBuffer.remaining() < bytes.length) {
            expandBuffer(readBuffer.position() + bytes.length);
        }
        readBuffer.put(bytes);
    }

    private void expandBuffer(int targetCapacity) {
        int newCap = Math.min(Math.max(readBuffer.capacity() * 2, targetCapacity + 1024), maxFrameSize + 4);
        ByteBuffer expanded = ByteBuffer.allocate(newCap);
        readBuffer.flip();
        expanded.put(readBuffer);
        readBuffer = expanded;
    }

    /**
     * Encodes a UTF-8 JSON message into a 4-byte big-endian length-prefixed ByteBuffer.
     */
    public static ByteBuffer encodeFrame(String jsonPayload) {
        byte[] payloadBytes = jsonPayload.getBytes(StandardCharsets.UTF_8);
        ByteBuffer buffer = ByteBuffer.allocate(4 + payloadBytes.length);
        buffer.putInt(payloadBytes.length);
        buffer.put(payloadBytes);
        buffer.flip();
        return buffer;
    }

    public String getAmbulanceId() {
        return ambulanceId;
    }

    public void setAmbulanceId(String ambulanceId) {
        this.ambulanceId = ambulanceId;
    }

    public Instant getConnectedAt() {
        return connectedAt;
    }

    public Instant getLastActivityAt() {
        return lastActivityAt;
    }

    public void updateActivity() {
        this.lastActivityAt = Instant.now();
    }

    public int getMaxFrameSize() {
        return maxFrameSize;
    }
}
