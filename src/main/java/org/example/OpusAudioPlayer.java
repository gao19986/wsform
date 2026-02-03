package org.example;


import io.github.jaredmdobson.concentus.OpusDecoder;
import io.github.jaredmdobson.concentus.OpusException;

import javax.sound.sampled.*;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;

public class OpusAudioPlayer {

    // ====== 固定参数（必须和百炼一致） ======
    private static final int SAMPLE_RATE = 24000;
    private static final int CHANNELS = 1;
    private static final int FRAME_MS = 60;
    private static final int MAX_SAMPLES = SAMPLE_RATE * FRAME_MS / 1000; // 1440

    private final OpusDecoder decoder;
    private final SourceDataLine line;
    private final BlockingQueue<byte[]> queue = new LinkedBlockingQueue<>();

    private volatile boolean running = false;
    private Thread playThread;

    public OpusAudioPlayer() throws Exception {
        // 1️⃣ Opus decoder
        decoder = new OpusDecoder(SAMPLE_RATE, CHANNELS);

        // 2️⃣ Audio format（锁死）
        AudioFormat format = new AudioFormat(
                SAMPLE_RATE,
                16,
                CHANNELS,
                true,
                false   // little-endian
        );

        // 3️⃣ Output line
        DataLine.Info info = new DataLine.Info(SourceDataLine.class, format);
        line = (SourceDataLine) AudioSystem.getLine(info);
        line.open(format);
        line.start();
    }

    // ====== 外部调用：喂一帧 raw-opus ======
    public void feed(byte[] opusFrame) {
        if (running && opusFrame != null && opusFrame.length > 0) {
            queue.offer(opusFrame);
        }
    }

    // ====== 开始播放 ======
    public void start() {
        if (running) return;
        running = true;

        playThread = new Thread(this::playLoop, "opus-player");
        playThread.start();
    }

    // ====== 停止播放 ======
    public void stop() {
        running = false;
        queue.clear();
        try {
            line.flush();
        } catch (Exception ignored) {}
    }

    // ====== 核心播放循环 ======
    private void playLoop() {
        short[] pcm = new short[MAX_SAMPLES];
        byte[] pcmBytes = new byte[MAX_SAMPLES * 2];

        try {
            while (running) {
                byte[] opus = queue.take(); // 阻塞等帧

                int samples = decoder.decode(
                        opus, 0, opus.length,
                        pcm, 0, pcm.length,
                        false
                );

                if (samples <= 0) continue;

                // short[] → little-endian byte[]
                for (int i = 0; i < samples; i++) {
                    pcmBytes[i * 2] = (byte) (pcm[i] & 0xff);
                    pcmBytes[i * 2 + 1] = (byte) ((pcm[i] >> 8) & 0xff);
                }

                line.write(pcmBytes, 0, samples * 2);
            }
        } catch (InterruptedException ignored) {
        } catch (OpusException e) {
            throw new RuntimeException(e);
        }
    }
}