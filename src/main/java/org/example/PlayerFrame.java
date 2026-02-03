package org.example;

import javax.swing.*;
import java.awt.*;

public class PlayerFrame extends JFrame {

    private OpusAudioPlayer player;

    public PlayerFrame() {
        setTitle("Raw-Opus 24000Hz 播放器（百炼）");
        setSize(420, 200);
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setLocationRelativeTo(null);

        JButton startBtn = new JButton("Start");
        JButton stopBtn = new JButton("Stop");

        startBtn.addActionListener(e -> startPlayer());
        stopBtn.addActionListener(e -> stopPlayer());

        JPanel panel = new JPanel();
        panel.add(startBtn);
        panel.add(stopBtn);

        add(panel, BorderLayout.CENTER);
    }

    private void startPlayer() {
        try {
            if (player == null) {
                player = new OpusAudioPlayer();
            }
            player.start();
            System.out.println("▶ 播放开始");
        } catch (Exception ex) {
            ex.printStackTrace();
        }
    }

    private void stopPlayer() {
        if (player != null) {
            player.stop();
            System.out.println("⏹ 停止播放");
        }
    }

    // ====== 你从 WebSocket 收到 raw-opus 后，直接调用这个 ======
    public void onOpusFrame(byte[] opus) {
        if (player != null) {
            player.feed(opus);
        }
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            new PlayerFrame().setVisible(true);
        });
    }
}