package org.example;

import org.java_websocket.client.WebSocketClient;
import org.java_websocket.handshake.ServerHandshake;

import javax.swing.*;
import java.net.URI;
import java.nio.ByteBuffer;

public class AliAgentWsClient extends WebSocketClient {

    private final JTextArea log;
    private final AudioPlayer player;
    private final AudioCapture capture;   // ⭐ 新增
    public AliAgentWsClient(String url, JTextArea log, AudioPlayer player, AudioCapture capture) {
        super(URI.create(url));
        this.log = log;
        this.player = player;
        this.capture = capture;
    }

    @Override
    public void onOpen(ServerHandshake handshakedata) {
        log.append("WS OPEN\n");
    }

    @Override
    public void onMessage(String message) {
        String formatted = WsMessageFormatter.format(message);
        SwingUtilities.invokeLater(() -> log.append(formatted));
        // 🔊 TTS START → 关麦克风
        if (message.contains("\"type\":\"tts\"")
                && message.contains("\"state\":\"start\"")) {

            if (capture.isRunning()) {
                capture.stop();
                log.append("🔇 MIC OFF (TTS)\n");
            }
            return;
        }

        // 🔊 TTS STOP → 等播放器播完再开麦
        if (message.contains("\"type\":\"tts\"")
                && message.contains("\"state\":\"stop\"")) {

            player.onTtsStop();   // 播放 drain
            return;
        }
    }

    @Override
    public void onMessage(ByteBuffer bytes) {
        byte[] opus = new byte[bytes.remaining()];
        bytes.get(opus);
//        SwingUtilities.invokeLater(() ->
//                log.append("[TTS ▸ AUDIO] frame=60ms size=" + opus.length + " bytes\n")
//        );
        player.onOpus(opus);
    }

    @Override
    public void onClose(int code, String reason, boolean remote) {
        log.append("WS CLOSE\n");
    }

    @Override
    public void onError(Exception ex) {
        log.append("WS ERROR: " + ex.getMessage() + "\n");
    }
}