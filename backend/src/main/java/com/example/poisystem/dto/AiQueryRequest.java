package com.example.poisystem.dto;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;

public class AiQueryRequest {
    @NotBlank(message = "查询内容不能为空")
    @Size(max = 500, message = "查询内容不能超过500字")
    private String prompt;

    public String getPrompt() {
        return prompt;
    }

    public void setPrompt(String prompt) {
        this.prompt = prompt;
    }
}

