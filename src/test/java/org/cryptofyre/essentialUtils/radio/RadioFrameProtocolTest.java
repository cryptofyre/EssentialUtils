package org.cryptofyre.essentialUtils.radio;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RadioFrameProtocolTest {
    private static byte[] encodeFrame(byte type, byte[] payload) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        DataOutputStream dos = new DataOutputStream(baos);
        dos.write(RadioFrameProtocol.MAGIC);
        dos.writeByte(RadioFrameProtocol.VERSION);
        dos.writeByte(type);
        dos.writeInt(payload.length);
        dos.write(payload);
        dos.flush();
        return baos.toByteArray();
    }

    @Test
    void parsesHelloOpusAndNowPlayingFrames() throws IOException {
        byte[] helloJson = "{\"token\":\"secret123\",\"station\":\"Cider FM\",\"stereo\":true}".getBytes(StandardCharsets.UTF_8);
        RadioFrameProtocol.Frame helloFrame = RadioFrameProtocol.readFrame(
            new DataInputStream(new ByteArrayInputStream(encodeFrame(RadioFrameProtocol.TYPE_HELLO, helloJson)))
        );
        assertEquals(RadioFrameProtocol.TYPE_HELLO, helloFrame.type());
        RadioFrameProtocol.HelloPayload hello = RadioFrameProtocol.parseHello(helloFrame.payload());
        assertEquals("secret123", hello.token());
        assertEquals("Cider FM", hello.station());
        assertTrue(hello.stereo());

        byte[] sampleOpus = new byte[]{0x48, 0x01, 0x02, 0x03, 0x04};
        ByteArrayOutputStream opusPayload = new ByteArrayOutputStream();
        DataOutputStream dos = new DataOutputStream(opusPayload);
        dos.writeInt(42);
        dos.writeShort(sampleOpus.length);
        dos.write(sampleOpus);
        RadioFrameProtocol.OpusPacket pkt = RadioFrameProtocol.parseOpusPacket(opusPayload.toByteArray());
        assertEquals(42L, pkt.sequence());
        assertArrayEquals(sampleOpus, pkt.data());

        byte[] metaJson = "{\"title\":\"Neverender\",\"artist\":\"Justice\",\"album\":\"Hyperdrama\",\"station\":\"Cider FM\",\"playing\":true}".getBytes(StandardCharsets.UTF_8);
        RadioTrackInfo info = RadioFrameProtocol.parseNowPlaying(metaJson);
        assertEquals("Neverender", info.title());
        assertEquals("Justice", info.artist());
        assertEquals("Hyperdrama", info.album());
        assertTrue(info.playing());
        assertEquals("Neverender — Justice", info.formatDisplayLine());
    }

    @Test
    void rejectsBadMagicVersionAndOversizedFrames() throws IOException {
        byte[] badMagic = encodeFrame(RadioFrameProtocol.TYPE_HEARTBEAT, new byte[0]);
        badMagic[0] = 'X';
        assertThrows(IOException.class, () -> RadioFrameProtocol.readFrame(
            new DataInputStream(new ByteArrayInputStream(badMagic))
        ));

        byte[] badVersion = encodeFrame(RadioFrameProtocol.TYPE_HEARTBEAT, new byte[0]);
        badVersion[4] = 99;
        assertThrows(IOException.class, () -> RadioFrameProtocol.readFrame(
            new DataInputStream(new ByteArrayInputStream(badVersion))
        ));

        ByteArrayOutputStream huge = new ByteArrayOutputStream();
        DataOutputStream dos = new DataOutputStream(huge);
        dos.write(RadioFrameProtocol.MAGIC);
        dos.writeByte(RadioFrameProtocol.VERSION);
        dos.writeByte(RadioFrameProtocol.TYPE_OPUS_FRAME);
        dos.writeInt(RadioFrameProtocol.MAX_PAYLOAD_BYTES + 1);
        assertThrows(IOException.class, () -> RadioFrameProtocol.readFrame(
            new DataInputStream(new ByteArrayInputStream(huge.toByteArray()))
        ));

        assertNull(RadioFrameProtocol.readFrame(new DataInputStream(new ByteArrayInputStream(new byte[0]))));
    }

    @Test
    void constantTimeTokenCheck() {
        assertTrue(RadioFrameProtocol.constantTimeEquals("abc-token", "abc-token"));
        assertFalse(RadioFrameProtocol.constantTimeEquals("abc-token", "abc-tokeN"));
        assertFalse(RadioFrameProtocol.constantTimeEquals("", ""));
        assertFalse(RadioFrameProtocol.constantTimeEquals("abc", null));
    }
}
