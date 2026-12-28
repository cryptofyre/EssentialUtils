package org.cryptofyre.essentialUtils.radio;

import org.jetbrains.annotations.NotNull;
import su.plo.voice.api.server.audio.provider.AudioFrameProvider;
import su.plo.voice.api.server.audio.provider.AudioFrameResult;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.UnaryOperator;

/**
 * Bounded lock-friendly jitter buffer supplying encrypted 20ms Opus frames to PlasmoVoice.
 */
public final class LiveOpusFrameProvider implements AudioFrameProvider {
    public static final int DEFAULT_CAPACITY = 25;

    private final ArrayBlockingQueue<byte[]> queue;
    private final UnaryOperator<byte[]> encryptor;
    private final AtomicBoolean closed = new AtomicBoolean(false);
    private final AtomicBoolean endPending = new AtomicBoolean(false);

    public LiveOpusFrameProvider(int capacity, UnaryOperator<byte[]> encryptor) {
        this.queue = new ArrayBlockingQueue<>(Math.max(4, capacity));
        this.encryptor = encryptor;
    }

    public void pushRawOpus(byte[] opusFrame) {
        if (closed.get() || opusFrame == null || opusFrame.length == 0) {
            return;
        }
        byte[] sealed = encryptor.apply(opusFrame);
        if (sealed == null || sealed.length == 0) {
            return;
        }
        while (!queue.offer(sealed)) {
            queue.poll();
        }
    }

    public void markEndOfStream() {
        queue.clear();
        endPending.set(true);
    }

    public void clear() {
        queue.clear();
        endPending.set(false);
    }

    public void close() {
        closed.set(true);
        queue.clear();
    }

    public int bufferedFrames() {
        return queue.size();
    }

    @Override
    public @NotNull AudioFrameResult provide20ms() {
        if (closed.get()) {
            return AudioFrameResult.Finished.INSTANCE;
        }
        byte[] frame = queue.poll();
        if (frame != null) {
            return new AudioFrameResult.Provided(frame);
        }
        if (endPending.compareAndSet(true, false)) {
            return AudioFrameResult.EndOfStream.INSTANCE;
        }
        return new AudioFrameResult.Provided(null);
    }
}
