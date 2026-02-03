package org.example;

import javax.swing.*;
import java.awt.*;
import java.util.concurrent.atomic.AtomicReference;

public class AliAgentSwingApp {

    private static final AtomicReference<AliAgentWsClient> clientRef =
            new AtomicReference<>();

    public static void main(String[] args) {
        SwingUtilities.invokeLater(AliAgentSwingApp::new);
    }

    public AliAgentSwingApp() {
        JFrame frame = new JFrame("AliAgent 音频测试");
        frame.setSize(1000, 400);
        frame.setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);

        JButton connect = new JButton("CONNECT");
        JButton disconnect = new JButton("DISCONNECT");
        JButton start = new JButton("LISTEN START");
        JButton stop = new JButton("LISTEN STOP");
        JButton abort = new JButton("ABORT");

        // ✅ WS 下拉框（两条地址）
        JComboBox<String> wsUrlCombo = new JComboBox<>(new String[]{
                "wss://yfb.qidiandev.cn/aiurl/aliagent",
                "ws://localhost:9010/aliagent"
        });
        wsUrlCombo.setEditable(true);                 // 可选：允许手填
        wsUrlCombo.setPreferredSize(new Dimension(360, 26));

        JTextField deviceField = new JTextField("123456", 12);

        JTextArea log = new JTextArea();
        log.setEditable(false);
        JScrollPane scroll = new JScrollPane(log);

        // ✅ 顶部两行：第一行输入，第二行按钮
        JPanel top = new JPanel(new GridLayout(2, 1, 0, 6)); // 两行，中间留点间距

        JPanel row1 = new JPanel(new FlowLayout(FlowLayout.LEFT));
        row1.add(new JLabel("WS:"));
        row1.add(wsUrlCombo);
        row1.add(new JLabel("设备号:"));
        row1.add(deviceField);

        JPanel row2 = new JPanel(new FlowLayout(FlowLayout.LEFT));
        row2.add(connect);
        row2.add(disconnect);
        row2.add(start);
        row2.add(stop);
        row2.add(abort);

        top.add(row1);
        top.add(row2);

        frame.add(top, BorderLayout.NORTH);
        frame.add(scroll, BorderLayout.CENTER);
        frame.setVisible(true);

        // 初始按钮状态（可选）
        disconnect.setEnabled(true); // 也可以默认 false，看你习惯
        // start/stop/abort 是否禁用你自己决定，这里不强行改

        AudioPlayer player;
        try {
            player = new AudioPlayer();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }

        AudioCapture capture = new AudioCapture(opus -> {
            AliAgentWsClient c = clientRef.get();
            if (c != null && c.isOpen()) {
                c.send(opus);
            }
        });

        player.setOnFinished(() -> {
            log.append("🔊 TTS END\n");

            if (!capture.isRunning()) {
                capture.start();
                log.append("🎤 MIC ON (AUTO)\n");
            }
        });

        AudioPlayer finalPlayer = player;

        // ✅ CONNECT
        connect.addActionListener(e -> {
            try {
                // 先断开旧连接（避免重复连导致资源泄露）
                safeDisconnect(log, capture, finalPlayer);

                String wsUrl = String.valueOf(wsUrlCombo.getSelectedItem()).trim();
                String deviceNo = deviceField.getText().trim();

                if (wsUrl.isEmpty() || deviceNo.isEmpty()) {
                    log.append("❌ WS 地址或设备号不能为空\n");
                    return;
                }

                AliAgentWsClient c = new AliAgentWsClient(
                        wsUrl,
                        log,
                        finalPlayer,
                        capture
                );

                c.connectBlocking();
                clientRef.set(c);

                c.send(String.format(
                        "{\"type\":\"AUTH\",\"clientId\":\"%s\",\"equipmentNumber\":\"%s\"}",
                        deviceNo, deviceNo
                ));

                log.append("✅ CONNECTED\n");
                log.append("📡 WS = " + wsUrl + "\n");
                log.append("📟 设备号 = " + deviceNo + "\n");

            } catch (Exception ex) {
                log.append("❌ CONNECT ERROR: " + ex.getMessage() + "\n");
                ex.printStackTrace();
            }
        });

        // ✅ DISCONNECT（新增）
        disconnect.addActionListener(e -> safeDisconnect(log, capture, finalPlayer));

        // LISTEN START
        start.addActionListener(e -> {
            capture.start();
            AliAgentWsClient c = clientRef.get();
            if (c != null && c.isOpen()) {
                c.send("{\"type\":\"LISTEN\",\"state\":\"start\"}");
                log.append("🎤 LISTEN START\n");
            } else {
                log.append("⚠️ 未连接 WS，无法 LISTEN START\n");
            }
        });

        // LISTEN STOP
        stop.addActionListener(e -> {
            capture.stop();
            AliAgentWsClient c = clientRef.get();
            if (c != null && c.isOpen()) {
                c.send("{\"type\":\"LISTEN\",\"state\":\"stop\"}");
                log.append("🛑 LISTEN STOP\n");
                // 本地立刻清空正在播放的音频
                finalPlayer.abortNow();
            } else {
                log.append("⚠️ 未连接 WS，已停止本地麦克风/播放\n");
                finalPlayer.abortNow();
            }
        });

        // ABORT
        abort.addActionListener(e -> {
            // 1️⃣ 关麦
            capture.stop();

            // 2️⃣ 本地立刻清空正在播放的音频
            finalPlayer.abortNow();

            // 3️⃣ 通知服务端
            AliAgentWsClient c = clientRef.get();
            if (c != null && c.isOpen()) {
                c.send("{\"type\":\"ABORT\"}");
            }

            log.append("⚡ ABORT (audio cleared)\n");
        });
    }

    /**
     * ✅ 安全断开：停麦 + 清播放 + 关闭 WS + 清引用
     */
    private static void safeDisconnect(JTextArea log, AudioCapture capture, AudioPlayer player) {
        try {
            // 停麦
            if (capture != null && capture.isRunning()) {
                capture.stop();
                log.append("🎤 MIC OFF\n");
            }

            // 清播放
            if (player != null) {
                player.abortNow();
                log.append("🔇 AUDIO CLEARED\n");
            }

            // 关 WS
            AliAgentWsClient old = clientRef.getAndSet(null);
            if (old != null) {
                try {
                    // 如果你 AliAgentWsClient 有 closeBlocking()/close() 用哪个都行
                    old.closeBlocking();
                } catch (Throwable t) {
                    // 某些实现可能是 close() / disconnect()，这里保底一下
                    try { old.close(); } catch (Throwable ignored) {}
                }
                log.append("🔌 DISCONNECTED\n");
            } else {
                log.append("ℹ️ 当前没有连接\n");
            }
        } catch (Exception ex) {
            log.append("❌ DISCONNECT ERROR: " + ex.getMessage() + "\n");
        }
    }
}