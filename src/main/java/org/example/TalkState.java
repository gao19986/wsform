package org.example;

public enum TalkState {
    IDLE,
    LISTENING,     // 麦克风开启
    RESPONDING     // AI 播放中（麦克风关闭）
}