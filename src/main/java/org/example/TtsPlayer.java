package org.example;


import io.github.jaredmdobson.concentus.OpusDecoder;
import io.github.jaredmdobson.concentus.OpusException;

import javax.sound.sampled.*;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;

public class TtsPlayer {

    private static final int SAMPLE_RATE = 24000;
    private static final int CHANNELS = 1;

    private final BlockingQueue<byte[]> queue = new LinkedBlockingQueue<>();
    private final OpusDecoder decoder;
    private final SourceDataLine speaker;

    private volatile boolean running = true;

    public TtsPlayer() throws Exception {
        decoder = new OpusDecoder(SAMPLE_RATE, CHANNELS);

        AudioFormat format = new AudioFormat(
                SAMPLE_RATE,
                16,
                CHANNELS,
                true,
                false
        );

        speaker = (SourceDataLine) AudioSystem.getLine(
                new DataLine.Info(SourceDataLine.class, format)
        );
        speaker.open(format);
        speaker.start();

        new Thread(this::loop, "tts-player").start();
    }

    public void push(byte[] opus) {
        queue.offer(opus);
    }

    private void loop() {
        short[] pcm = new short[4096];

        while (running) {
            try {
                byte[] opus = queue.take();
                int samples = decoder.decode(opus, 0, opus.length, pcm, 0, pcm.length, false);

                if (samples > 0) {
                    byte[] out = new byte[samples * 2];
                    for (int i = 0; i < samples; i++) {
                        out[i * 2] = (byte) (pcm[i] & 0xff);
                        out[i * 2 + 1] = (byte) ((pcm[i] >> 8) & 0xff);
                    }
                    speaker.write(out, 0, out.length);
                }
            } catch (InterruptedException | OpusException ignored) {
            }
        }
    }

    public void softStop() {
        // 播完队列
    }

    public void forceStop() {
        queue.clear();
        speaker.flush();
    }

    public void close() {
        running = false;
        queue.clear();
        speaker.stop();
        speaker.close();
    }
}