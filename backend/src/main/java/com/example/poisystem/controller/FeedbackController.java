package com.example.poisystem.controller;

import com.example.poisystem.dto.ApiResponse;
import com.example.poisystem.dto.AuditRequest;
import com.example.poisystem.dto.FeedbackRequest;
import com.example.poisystem.dto.PageResult;
import com.example.poisystem.entity.CrawlTask;
import com.example.poisystem.entity.Feedback;
import com.example.poisystem.exception.BusinessException;
import com.example.poisystem.service.FeedbackService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;

@RestController
@RequestMapping("/api/feedback")
public class FeedbackController {
    private final FeedbackService feedbackService;

    public FeedbackController(FeedbackService feedbackService) {
        this.feedbackService = feedbackService;
    }

    @PostMapping("/submit")
    public ApiResponse<Feedback> submit(@Valid @RequestBody FeedbackRequest request) {
        return ApiResponse.ok("反馈提交成功，等待管理员审核",
                feedbackService.submit(request));
    }

    @PostMapping("/audit")
    public ApiResponse<CrawlTask> auditLegacy(@Valid @RequestBody AuditRequest request) {
        if (request.getFeedbackId() == null) {
            throw new BusinessException("反馈ID不能为空");
        }
        return audit(request.getFeedbackId(), request);
    }

    @PostMapping("/{id}/audit")
    public ApiResponse<CrawlTask> audit(@PathVariable Long id,
                                        @Valid @RequestBody AuditRequest request) {
        CrawlTask task = feedbackService.audit(id, request);
        String message = request.getStatus() == 1
                ? "审核通过，已生成待执行抓取任务"
                : "反馈已驳回";
        return ApiResponse.ok(message, task);
    }

    @GetMapping("/list")
    public ApiResponse<PageResult<Feedback>> list(
            @RequestParam(required = false) Integer status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(feedbackService.list(status, page, size));
    }
}

