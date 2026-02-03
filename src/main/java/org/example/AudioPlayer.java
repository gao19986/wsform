package org.example;

import io.github.jaredmdobson.concentus.OpusDecoder;

import javax.sound.sampled.*;

public class AudioPlayer {

    private static final int SAMPLE_RATE = 48000;
    private static final int CHANNELS = 1;
    private static final int FRAME_MS = 60;
    private static final int MAX_SAMPLES = SAMPLE_RATE * FRAME_MS / 1000; // 1440

    private final SourceDataLine line;
    private final OpusDecoder opusDecoder;

    private Runnable onFinished;

    public AudioPlayer() throws Exception {
        AudioFormat format = new AudioFormat(
                AudioFormat.Encoding.PCM_SIGNED,
                SAMPLE_RATE,
                16,
                CHANNELS,
                CHANNELS * 2,
                SAMPLE_RATE,
                false   // little endian
        );

        DataLine.Info info = new DataLine.Info(SourceDataLine.class, format);
        line = (SourceDataLine) AudioSystem.getLine(info);

        // ⭐ 足够大的缓冲，防止 underrun（≈1 秒）
        line.open(format, SAMPLE_RATE * 2);
        line.start();

        // ⭐ Opus 解码器（必须与百炼一致）
        opusDecoder = new OpusDecoder(SAMPLE_RATE, CHANNELS);
    }

    /**
     * ✅ 播放 PCM（16bit little-endian）
     */
    public void onPcm(byte[] pcm) {
        if (pcm == null || pcm.length == 0) return;
        line.write(pcm, 0, pcm.length);
    }

    /**
     * ✅ 播放 raw-opus（百炼 TTS 下行）
     */
    public void onOpus(byte[] opus) {
        try {
            if (opus == null || opus.length == 0) return;

            short[] pcm = new short[MAX_SAMPLES];
            int samples = opusDecoder.decode(
                    opus, 0, opus.length,
                    pcm, 0, pcm.length,
                    false
            );

            if (samples <= 0) return;

            byte[] pcmBytes = new byte[samples * 2];
            for (int i = 0; i < samples; i++) {
                pcmBytes[i * 2]     = (byte) (pcm[i] & 0xff);
                pcmBytes[i * 2 + 1] = (byte) ((pcm[i] >> 8) & 0xff);
            }

            line.write(pcmBytes, 0, pcmBytes.length);

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    /**
     * ⭐ TTS stop：等声卡真正播完
     */
    public void onTtsStop() {
        line.drain();   // 播完 buffer
        if (onFinished != null) {
            onFinished.run();
        }
    }

    public void setOnFinished(Runnable r) {
        this.onFinished = r;
    }

    /**
     * ⭐ 立即打断播放并清空缓冲
     */
    public synchronized void abortNow() {
        try {
            line.flush();   // ⭐ 清空未播放的数据（核心）
        } catch (Exception ignored) {}
    }

    public void close() {
        line.drain();
        line.stop();
        line.close();
    }
}