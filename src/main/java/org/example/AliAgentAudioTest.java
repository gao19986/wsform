package org.example;

import io.github.jaredmdobson.concentus.OpusApplication;
import io.github.jaredmdobson.concentus.OpusEncoder;
import org.java_websocket.client.WebSocketClient;
import org.java_websocket.handshake.ServerHandshake;

import javax.sound.sampled.*;
import java.net.URI;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.Scanner;
import java.util.concurrent.atomic.AtomicBoolean;

public class AliAgentAudioTest {

    // ================= 配置 =================
    static final String WS_URL = "ws://localhost:9010/aliagent";
    static final String CLIENT_ID = "java_test_001";
    static final String EQUIPMENT = "java_test_001";

    static final int SAMPLE_RATE = 24000;
    static final int CHANNELS = 1;
    static final int FRAME_MS = 60;
    static final int FRAME_SAMPLES = SAMPLE_RATE * FRAME_MS / 1000; // 1440
    static final int FRAME_BYTES = FRAME_SAMPLES * 2;

    // ================= 状态 =================
    static WebSocketClient ws;
    static TargetDataLine mic;
    static OpusEncoder encoder;

    static AtomicBoolean running = new AtomicBoolean(false);

    // ================= main =================
    public static void main(String[] args) throws Exception {

        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            System.err.println("❌ 未捕获线程异常: " + t.getName());
            e.printStackTrace();
        });

        connectWs();
        initAudio();

        System.out.println("""
                命令：
                1 = AUTH
                2 = LISTEN start
                3 = LISTEN stop
                4 = ABORT
                q = quit
                """);

        Scanner sc = new Scanner(System.in);
        while (true) {
            String cmd = sc.nextLine().trim();
            if (cmd.equals("1")) sendAuth();
            else if (cmd.equals("2")) startListen();
            else if (cmd.equals("3")) stopListen();
            else if (cmd.equals("4")) abort();
            else if (cmd.equals("q")) break;
        }

        shutdown();
    }

    // ================= WebSocket =================
    static void connectWs() throws Exception {
        ws = new WebSocketClient(new URI(WS_URL)) {
            @Override
            public void onOpen(ServerHandshake handshake) {
                log("WS connected");
            }

            @Override
            public void onMessage(String message) {
                log("TEXT <= " + message);
            }

            @Override
            public void onMessage(ByteBuffer bytes) {
                log("BINARY <= " + bytes.remaining() + " bytes");
            }

            @Override
            public void onClose(int code, String reason, boolean remote) {
                log("WS closed");
            }

            @Override
            public void onError(Exception ex) {
                log("WS error: " + ex.getMessage());
            }
        };
        ws.connectBlocking();
    }

    static void sendAuth() {
        sendJson("""
                {
                  "type":"AUTH",
                  "clientId":"%s",
                  "equipmentNumber":"%s"
                }
                """.formatted(CLIENT_ID, EQUIPMENT));
    }

    static void startListen() {
        sendJson("""
                {
                  "type":"LISTEN",
                  "state":"start",
                  "clientId":"%s",
                  "equipmentNumber":"%s"
                }
                """.formatted(CLIENT_ID, EQUIPMENT));

        if (running.compareAndSet(false, true)) {
            new Thread(AliAgentAudioTest::captureLoop, "audio-loop").start();
        }
    }

    static void stopListen() {
        sendJson("""
                {
                  "type":"LISTEN",
                  "state":"stop",
                  "clientId":"%s",
                  "equipmentNumber":"%s"
                }
                """.formatted(CLIENT_ID, EQUIPMENT));

        running.set(false);
    }

    static void abort() {
        sendJson("""
                {
                  "type":"ABORT",
                  "clientId":"%s",
                  "equipmentNumber":"%s"
                }
                """.formatted(CLIENT_ID, EQUIPMENT));

        running.set(false);
    }

    static void sendJson(String json) {
        ws.send(json);
        log("SEND => " + json.replaceAll("\\s+", " "));
    }

    // ================= Audio =================
    static void initAudio() throws Exception {
        AudioFormat fmt = new AudioFormat(
                SAMPLE_RATE,
                16,
                CHANNELS,
                true,
                false
        );

        mic = AudioSystem.getTargetDataLine(fmt);
        mic.open(fmt, FRAME_BYTES * 4);
        mic.start();

        encoder = new OpusEncoder(SAMPLE_RATE, CHANNELS, OpusApplication.OPUS_APPLICATION_AUDIO);

        log("Audio initialized");
    }

    static void captureLoop() {
        byte[] pcmBytes = new byte[FRAME_BYTES];
        short[] pcmShorts = new short[FRAME_SAMPLES];
        byte[] opusBuf = new byte[1500];

        try {
            while (running.get()) {

                int read = mic.read(pcmBytes, 0, pcmBytes.length);
                if (read != pcmBytes.length) continue;

                for (int i = 0; i < FRAME_SAMPLES; i++) {
                    pcmShorts[i] = (short) (
                            (pcmBytes[i * 2] & 0xff) |
                                    (pcmBytes[i * 2 + 1] << 8)
                    );
                }

                int len = encoder.encode(
                        pcmShorts,
                        0,
                        FRAME_SAMPLES,
                        opusBuf,
                        0,
                        opusBuf.length
                );

                if (len > 0 && ws.isOpen()) {
                    ws.send(Arrays.copyOf(opusBuf, len));
                    log("🎤 opus " + len + " bytes");
                }
            }
        } catch (Throwable t) {
            log("❌ audio-loop error: " + t.getMessage());
            t.printStackTrace();
        } finally {
            log("🎧 audio-loop exit");
        }
    }

    // ================= util =================
    static void shutdown() {
        running.set(false);
        try { mic.stop(); mic.close(); } catch (Exception ignored) {}
        try { ws.close(); } catch (Exception ignored) {}
        log("Bye");
    }

    static void log(String s) {
        System.out.println("[TEST] " + s);
    }
}