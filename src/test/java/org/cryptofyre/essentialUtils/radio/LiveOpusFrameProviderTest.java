package org.cryptofyre.essentialUtils.radio;

import org.junit.jupiter.api.Test;
import su.plo.voice.api.server.audio.provider.AudioFrameResult;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;

class LiveOpusFrameProviderTest {
    @Test
    void buffersEncryptsDropsOldestAndEndsCleanly() {
        LiveOpusFrameProvider provider = new LiveOpusFrameProvider(4, frame -> {
            byte[] out = new byte[frame.length];
            for (int i = 0; i < frame.length; i++) {
                out[i] = (byte) (frame[i] ^ 0x5A);
            }
            return out;
        });

        for (byte i = 1; i <= 6; i++) {
            provider.pushRawOpus(new byte[]{i});
        }
        assertEquals(4, provider.bufferedFrames());

        AudioFrameResult.Provided first = assertInstanceOf(AudioFrameResult.Provided.class, provider.provide20ms());
        assertEquals((byte) (3 ^ 0x5A), first.getFrame()[0]);

        provider.provide20ms();
        provider.provide20ms();
        provider.provide20ms();

        AudioFrameResult.Provided empty = assertInstanceOf(AudioFrameResult.Provided.class, provider.provide20ms());
        assertNull(empty.getFrame());

        provider.markEndOfStream();
        assertInstanceOf(AudioFrameResult.EndOfStream.class, provider.provide20ms());

        provider.close();
        assertInstanceOf(AudioFrameResult.Finished.class, provider.provide20ms());
    }
}
