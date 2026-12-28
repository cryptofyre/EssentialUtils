package org.cryptofyre.essentialUtils.radio;

import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * Binary framing protocol shared between SakiNET (PlasmoBroadcastClient) and EssentialUtils.
 *
 * Frame layout:
 *   [0..3] ASCII magic "SAKI"
 *   [4]    Protocol version (0x01)
 *   [5]    Frame type
 *   [6..9] uint32 big-endian payload length
 *   [10..] payload bytes
 */
public final class RadioFrameProtocol {
    public static final byte[] MAGIC = new byte[]{'S', 'A', 'K', 'I'};
    public static final byte VERSION = 0x01;

    public static final byte TYPE_HELLO = 0x01;
    public static final byte TYPE_OPUS_FRAME = 0x02;
    public static final byte TYPE_NOW_PLAYING = 0x03;
    public static final byte TYPE_END_OF_STREAM = 0x04;
    public static final byte TYPE_HEARTBEAT = 0x05;

    public static final byte REPLY_OK = 0x00;
    public static final byte REPLY_UNAUTHORIZED = 0x01;

    public static final int MAX_PAYLOAD_BYTES = 16 * 1024;
    public static final int MAX_OPUS_FRAME_BYTES = 1500;

    private RadioFrameProtocol() {}

    public record Frame(byte type, byte[] payload) {}

    public record HelloPayload(String token, String station, boolean stereo) {}

    public record OpusPacket(long sequence, byte[] data) {}

    public static Frame readFrame(DataInputStream in) throws IOException {
        byte[] header = new byte[10];
        try {
            in.readFully(header);
        } catch (EOFException eof) {
            return null;
        }

        for (int i = 0; i < 4; i++) {
            if (header[i] != MAGIC[i]) {
                throw new IOException("Invalid radio frame magic");
            }
        }
        if (header[4] != VERSION) {
            throw new IOException("Unsupported radio protocol version: " + header[4]);
        }

        byte type = header[5];
        int length = ((header[6] & 0xFF) << 24)
            | ((header[7] & 0xFF) << 16)
            | ((header[8] & 0xFF) << 8)
            | (header[9] & 0xFF);

        if (length < 0 || length > MAX_PAYLOAD_BYTES) {
            throw new IOException("Radio frame payload length out of bounds: " + length);
        }

        byte[] payload = new byte[length];
        if (length > 0) {
            in.readFully(payload);
        }
        return new Frame(type, payload);
    }

    public static OpusPacket parseOpusPacket(byte[] payload) throws IOException {
        if (payload.length < 6) {
            throw new IOException("OPUS_FRAME payload too short");
        }
        long seq = ((long) (payload[0] & 0xFF) << 24)
            | ((long) (payload[1] & 0xFF) << 16)
            | ((long) (payload[2] & 0xFF) << 8)
            | ((long) (payload[3] & 0xFF));
        int len = ((payload[4] & 0xFF) << 8) | (payload[5] & 0xFF);
        if (len <= 0 || len > MAX_OPUS_FRAME_BYTES || 6 + len != payload.length) {
            throw new IOException("Invalid OPUS_FRAME length: " + len);
        }
        byte[] opus = new byte[len];
        System.arraycopy(payload, 6, opus, 0, len);
        return new OpusPacket(seq, opus);
    }

    public static HelloPayload parseHello(byte[] payload) {
        String json = new String(payload, StandardCharsets.UTF_8);
        String token = extractJsonString(json, "token");
        String station = extractJsonString(json, "station");
        boolean stereo = extractJsonBoolean(json, "stereo", true);
        return new HelloPayload(token, station, stereo);
    }

    public static RadioTrackInfo parseNowPlaying(byte[] payload) {
        String json = new String(payload, StandardCharsets.UTF_8);
        return new RadioTrackInfo(
            extractJsonString(json, "title"),
            extractJsonString(json, "artist"),
            extractJsonString(json, "album"),
            extractJsonString(json, "station"),
            extractJsonBoolean(json, "playing", true)
        );
    }

    public static boolean constantTimeEquals(String expected, String provided) {
        if (expected == null || expected.isEmpty() || provided == null) {
            return false;
        }
        return MessageDigest.isEqual(
            expected.getBytes(StandardCharsets.UTF_8),
            provided.getBytes(StandardCharsets.UTF_8)
        );
    }

    static String extractJsonString(String json, String key) {
        String marker = "\"" + key + "\"";
        int idx = json.indexOf(marker);
        if (idx < 0) return "";
        int colon = json.indexOf(':', idx + marker.length());
        if (colon < 0) return "";
        int start = colon + 1;
        while (start < json.length() && Character.isWhitespace(json.charAt(start))) {
            start++;
        }
        if (start >= json.length() || json.charAt(start) != '"') return "";
        StringBuilder sb = new StringBuilder();
        for (int i = start + 1; i < json.length(); i++) {
            char c = json.charAt(i);
            if (c == '\\' && i + 1 < json.length()) {
                char next = json.charAt(++i);
                switch (next) {
                    case '"' -> sb.append('"');
                    case '\\' -> sb.append('\\');
                    case '/' -> sb.append('/');
                    case 'n' -> sb.append('\n');
                    case 'r' -> sb.append('\r');
                    case 't' -> sb.append('\t');
                    case 'u' -> {
                        if (i + 4 < json.length()) {
                            String hex = json.substring(i + 1, i + 5);
                            try {
                                sb.append((char) Integer.parseInt(hex, 16));
                                i += 4;
                            } catch (NumberFormatException ignored) {
                                sb.append('?');
                            }
                        }
                    }
                    default -> sb.append(next);
                }
            } else if (c == '"') {
                break;
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    static boolean extractJsonBoolean(String json, String key, boolean fallback) {
        String marker = "\"" + key + "\"";
        int idx = json.indexOf(marker);
        if (idx < 0) return fallback;
        int colon = json.indexOf(':', idx + marker.length());
        if (colon < 0) return fallback;
        int start = colon + 1;
        while (start < json.length() && Character.isWhitespace(json.charAt(start))) {
            start++;
        }
        if (json.startsWith("true", start)) return true;
        if (json.startsWith("false", start)) return false;
        return fallback;
    }
}
