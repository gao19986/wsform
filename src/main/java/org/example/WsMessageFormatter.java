package org.example;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

public class WsMessageFormatter {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    public static String format(String json) {
        try {
            JsonNode root = MAPPER.readTree(json);

            // === TTS 控制 ===
            if (root.has("type") && "tts".equals(root.get("type").asText())) {
                String state = root.path("state").asText();
                return state.equals("start")
                        ? "\n[TTS ▸ START]\n  🔇 MIC OFF\n"
                        : "\n[TTS ▸ STOP]\n  🔊 MIC ON\n";
            }

            // === OpenAI-style choices ===
            if (root.has("choices")) {
                JsonNode delta = root.at("/choices/0/delta");
                String deltaType = delta.path("type").asText();
                String content = delta.path("content").asText("");

                switch (deltaType) {
                    case "asr_text":
                        return "\n[ASR]\n  " + content + "\n";
                    case "text":
                        return "\n[AI ▸ TEXT]\n  " + content + "\n";
                    default:
                        return "\n[" + deltaType.toUpperCase() + "]\n  " + content + "\n";
                }
            }

            // === fallback ===
            return "\n[RAW]\n  " + json + "\n";

        } catch (Exception e) {
            return "\n[INVALID JSON]\n  " + json + "\n";
        }
    }
}