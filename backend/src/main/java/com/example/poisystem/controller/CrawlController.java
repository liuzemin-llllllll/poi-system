package com.example.poisystem.controller;

import com.example.poisystem.dto.ApiResponse;
import com.example.poisystem.dto.CrawlRequest;
import com.example.poisystem.dto.PageResult;
import com.example.poisystem.entity.CrawlTask;
import com.example.poisystem.service.CrawlTaskService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;
import java.util.List;

@RestController
@RequestMapping("/api/crawl")
public class CrawlController {
    private final CrawlTaskService crawlTaskService;

    public CrawlController(CrawlTaskService crawlTaskService) {
        this.crawlTaskService = crawlTaskService;
    }

    @PostMapping("/manual")
    public ApiResponse<CrawlTask> manual(@Valid @RequestBody CrawlRequest request) {
        return ApiResponse.ok("抓取任务已提交后台执行",
                crawlTaskService.createManual(request));
    }

    @GetMapping("/tasks")
    public ApiResponse<PageResult<CrawlTask>> tasks(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(crawlTaskService.list(page, size));
    }

    @GetMapping("/tasks/{id}")
    public ApiResponse<CrawlTask> task(@PathVariable Long id) {
        return ApiResponse.ok(crawlTaskService.get(id));
    }

    @PostMapping("/tasks/{id}/run")
    public ApiResponse<CrawlTask> run(@PathVariable Long id) {
        return ApiResponse.ok("任务已进入执行队列", crawlTaskService.run(id));
    }

    /**
     * 手动触发一次“查询热点 -> 抓取任务”调度，便于演示和运维补跑。
     * execute=false 时只生成待执行任务，不立即调用高德接口。
     */
    @PostMapping("/hotspots/refresh")
    public ApiResponse<List<CrawlTask>> refreshHotspots(
            @RequestParam(defaultValue = "5") int limit,
            @RequestParam(defaultValue = "false") boolean execute) {
        return ApiResponse.ok("热点任务已生成",
                crawlTaskService.createHotspotTasks(limit, execute));
    }
}

