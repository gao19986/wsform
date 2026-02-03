package org.example;



import io.github.jaredmdobson.concentus.OpusApplication;
import io.github.jaredmdobson.concentus.OpusEncoder;

import javax.sound.sampled.*;
import java.util.function.Consumer;

public class AudioCapture {

    private static final int SAMPLE_RATE = 48000;
    private static final int FRAME_MS = 60;
    private static final int FRAME_SAMPLES = SAMPLE_RATE * FRAME_MS / 1000;

    private final Consumer<byte[]> onOpus;
    private TargetDataLine mic;
    private Thread thread;
    private volatile boolean running;

    public AudioCapture(Consumer<byte[]> onOpus) {
        this.onOpus = onOpus;
    }

    public synchronized void start() {
        if (running) return;
        running = true;

        thread = new Thread(this::loop, "mic-loop");
        thread.start();
    }

    public synchronized void stop() {
        running = false;

        try {
            if (mic != null) {
                mic.stop();   // ⭐ 立即让 read() 返回
                mic.close();  // ⭐ 释放底层设备
                mic = null;
            }
        } catch (Exception ignored) {}

        if (thread != null) {
            thread.interrupt(); // ⭐ 防止 sleep / read 卡住
            thread = null;
        }
    }

    public boolean isRunning() {
        return running;
    }

    private void loop() {
        try {
            AudioFormat fmt = new AudioFormat(
                    SAMPLE_RATE, 16, 1, true, false
            );
            mic = AudioSystem.getTargetDataLine(fmt);
            mic.open(fmt);
            mic.start();

            OpusEncoder encoder = new OpusEncoder(
                    SAMPLE_RATE, 1, OpusApplication.OPUS_APPLICATION_AUDIO
            );

            byte[] pcmBytes = new byte[FRAME_SAMPLES * 2];
            short[] pcmShorts = new short[FRAME_SAMPLES];
            byte[] opus = new byte[1500];

            while (running && !Thread.currentThread().isInterrupted()) {
                int read = mic.read(pcmBytes, 0, pcmBytes.length);
                if (read <= 0) continue;

                for (int i = 0; i < FRAME_SAMPLES; i++) {
                    pcmShorts[i] = (short) (
                            (pcmBytes[i * 2] & 0xff) |
                                    (pcmBytes[i * 2 + 1] << 8)
                    );
                }

                int len = encoder.encode(
                        pcmShorts, 0, FRAME_SAMPLES,
                        opus, 0, opus.length
                );

                if (len > 0 && running) {   // ⭐ stop 后不再发送
                    byte[] frame = new byte[len];
                    System.arraycopy(opus, 0, frame, 0, len);
                    onOpus.accept(frame);
                }
            }

            mic.stop();
            mic.close();

        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}