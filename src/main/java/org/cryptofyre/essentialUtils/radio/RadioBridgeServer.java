package org.cryptofyre.essentialUtils.radio;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.logging.Logger;

/**
 * Authenticated single-connection TCP receiver accepting framed 20ms Opus streams
 * and Now Playing metadata from SakiNET.
 */
public final class RadioBridgeServer {
    private final String bindHost;
    private final int port;
    private final String authToken;
    private final Consumer<byte[]> opusConsumer;
    private final Consumer<RadioTrackInfo> trackConsumer;
    private final Runnable endOfStreamCallback;
    private final Logger logger;

    private final AtomicBoolean running = new AtomicBoolean(false);
    private final AtomicBoolean connected = new AtomicBoolean(false);
    private volatile ServerSocket serverSocket;
    private volatile Socket clientSocket;
    private Thread acceptThread;

    public RadioBridgeServer(
        String bindHost,
        int port,
        String authToken,
        Consumer<byte[]> opusConsumer,
        Consumer<RadioTrackInfo> trackConsumer,
        Runnable endOfStreamCallback,
        Logger logger
    ) {
        this.bindHost = (bindHost == null || bindHost.isBlank()) ? "127.0.0.1" : bindHost;
        this.port = port;
        this.authToken = authToken == null ? "" : authToken;
        this.opusConsumer = opusConsumer;
        this.trackConsumer = trackConsumer;
        this.endOfStreamCallback = endOfStreamCallback;
        this.logger = logger;
    }

    public synchronized void start() throws IOException {
        if (!running.compareAndSet(false, true)) {
            return;
        }
        ServerSocket ss = new ServerSocket();
        ss.setReuseAddress(true);
        ss.bind(new InetSocketAddress(bindHost, port));
        this.serverSocket = ss;

        this.acceptThread = Thread.ofPlatform()
            .daemon(true)
            .name("eutils-radio-bridge")
            .start(this::acceptLoop);
        logger.info("[Radio] Bridge listening on " + bindHost + ":" + ss.getLocalPort());
    }

    public int getLocalPort() {
        ServerSocket ss = this.serverSocket;
        return ss != null ? ss.getLocalPort() : port;
    }

    public boolean isConnected() {
        return connected.get();
    }

    public synchronized void stop() {
        if (!running.compareAndSet(true, false)) {
            return;
        }
        closeQuietly(clientSocket);
        closeQuietly(serverSocket);
        if (acceptThread != null) {
            try {
                acceptThread.join(1000);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
            acceptThread = null;
        }
    }

    private void acceptLoop() {
        while (running.get()) {
            ServerSocket ss = this.serverSocket;
            if (ss == null || ss.isClosed()) {
                break;
            }
            try (Socket socket = ss.accept()) {
                this.clientSocket = socket;
                socket.setSoTimeout(15_000);
                socket.setTcpNoDelay(true);
                handleClient(socket);
            } catch (IOException ex) {
                if (running.get()) {
                    logger.fine("[Radio] Bridge client error: " + ex.getMessage());
                }
            } finally {
                connected.set(false);
                this.clientSocket = null;
                endOfStreamCallback.run();
            }
        }
    }

    private void handleClient(Socket socket) throws IOException {
        DataInputStream in = new DataInputStream(new BufferedInputStream(socket.getInputStream(), 8192));
        OutputStream out = socket.getOutputStream();

        RadioFrameProtocol.Frame helloFrame = RadioFrameProtocol.readFrame(in);
        if (helloFrame == null || helloFrame.type() != RadioFrameProtocol.TYPE_HELLO) {
            out.write(RadioFrameProtocol.REPLY_UNAUTHORIZED);
            out.flush();
            return;
        }

        RadioFrameProtocol.HelloPayload hello = RadioFrameProtocol.parseHello(helloFrame.payload());
        if (!RadioFrameProtocol.constantTimeEquals(authToken, hello.token())) {
            out.write(RadioFrameProtocol.REPLY_UNAUTHORIZED);
            out.flush();
            logger.warning("[Radio] Rejected unauthorized bridge client from " + socket.getRemoteSocketAddress());
            return;
        }

        out.write(RadioFrameProtocol.REPLY_OK);
        out.flush();
        connected.set(true);
        logger.info("[Radio] SakiNET connected (station=" + hello.station() + ").");

        while (running.get()) {
            RadioFrameProtocol.Frame frame;
            try {
                frame = RadioFrameProtocol.readFrame(in);
            } catch (SocketTimeoutException timeout) {
                break;
            }
            if (frame == null) {
                break;
            }
            switch (frame.type()) {
                case RadioFrameProtocol.TYPE_OPUS_FRAME -> {
                    RadioFrameProtocol.OpusPacket pkt = RadioFrameProtocol.parseOpusPacket(frame.payload());
                    opusConsumer.accept(pkt.data());
                }
                case RadioFrameProtocol.TYPE_NOW_PLAYING -> {
                    RadioTrackInfo info = RadioFrameProtocol.parseNowPlaying(frame.payload());
                    trackConsumer.accept(info);
                }
                case RadioFrameProtocol.TYPE_END_OF_STREAM -> {
                    endOfStreamCallback.run();
                    trackConsumer.accept(RadioTrackInfo.IDLE);
                }
                case RadioFrameProtocol.TYPE_HEARTBEAT -> {
                    // keepalive
                }
                default -> {
                    // ignore unknown frame types for forward compatibility
                }
            }
        }
    }

    private static void closeQuietly(AutoCloseable closeable) {
        if (closeable == null) return;
        try {
            closeable.close();
        } catch (Exception ignored) {
        }
    }
}
