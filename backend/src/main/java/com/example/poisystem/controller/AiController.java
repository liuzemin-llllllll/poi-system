package com.example.poisystem.controller;

import com.example.poisystem.dto.AiChatRequest;
import com.example.poisystem.dto.AiQueryRequest;
import com.example.poisystem.dto.ApiResponse;
import com.example.poisystem.service.AiAssistantService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;
import java.util.Map;

@RestController
@RequestMapping("/api/ai")
public class AiController {
    private final AiAssistantService aiAssistantService;

    public AiController(AiAssistantService aiAssistantService) {
        this.aiAssistantService = aiAssistantService;
    }

    @GetMapping("/status")
    public ApiResponse<Map<String, Object>> status() {
        return ApiResponse.ok(aiAssistantService.status());
    }

    @PostMapping("/search")
    public ApiResponse<Map<String, Object>> search(
            @Valid @RequestBody AiQueryRequest request) {
        return ApiResponse.ok(aiAssistantService.search(request.getPrompt()));
    }

    @PostMapping("/chat")
    public ApiResponse<Map<String, Object>> chat(
            @Valid @RequestBody AiChatRequest request) {
        return ApiResponse.ok(aiAssistantService.chat(request.getPrompt(), request.getHistory()));
    }
}

