package com.example.poisystem.dto;

import javax.validation.constraints.NotBlank;
import java.util.List;
import java.util.Map;

public class AiChatRequest {
    @NotBlank(message = "问题不能为空")
    private String prompt;

    private List<Map<String, String>> history;

    public String getPrompt() {
        return prompt;
    }

    public void setPrompt(String prompt) {
        this.prompt = prompt;
    }

    public List<Map<String, String>> getHistory() {
        return history;
    }

    public void setHistory(List<Map<String, String>> history) {
        this.history = history;
    }
}
