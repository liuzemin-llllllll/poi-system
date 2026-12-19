package com.example.poisystem.controller;

import com.example.poisystem.dto.ApiResponse;
import com.example.poisystem.entity.CrawlTask;
import com.example.poisystem.service.CrawlTaskService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;

@RestController
@RequestMapping("/api/auto-crawl")
public class AutoCrawlController {
    private final CrawlTaskService crawlTaskService;

    public AutoCrawlController(CrawlTaskService crawlTaskService) {
        this.crawlTaskService = crawlTaskService;
    }

    @PostMapping
    public ApiResponse<CrawlTask> autoCrawl(
            @RequestParam BigDecimal lng,
            @RequestParam BigDecimal lat,
            @RequestParam(defaultValue = "1500") int radius) {
        return ApiResponse.ok("已开始补充当前区域", crawlTaskService.autoCrawl(lng, lat, radius));
    }

    @GetMapping("/{id}")
    public ApiResponse<CrawlTask> status(@PathVariable Long id) {
        return ApiResponse.ok(crawlTaskService.get(id));
    }
}
