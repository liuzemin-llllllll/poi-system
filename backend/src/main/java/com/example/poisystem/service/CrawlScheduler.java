package com.example.poisystem.service;

import com.example.poisystem.entity.CrawlTask;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@ConditionalOnProperty(name = "app.crawl.scheduled-enabled", havingValue = "true")
public class CrawlScheduler {
    private static final Logger log = LoggerFactory.getLogger(CrawlScheduler.class);

    private final CrawlTaskService crawlTaskService;

    @Value("${app.crawl.hotspot-limit:5}")
    private int hotspotLimit;

    public CrawlScheduler(CrawlTaskService crawlTaskService) {
        this.crawlTaskService = crawlTaskService;
    }

    /**
     * 每天 02:30 按查询热度刷新：银行热点生成银行任务，小区热点生成小区任务。
     * 可通过 CRAWL_SCHEDULED_ENABLED=true 与 CRAWL_HOT_CRON 调整。
     */
    @Scheduled(cron = "${app.crawl.hot-cron:0 30 2 * * *}", zone = "Asia/Shanghai")
    public void refreshHotspots() {
        List<CrawlTask> created = crawlTaskService.createHotspotTasks(hotspotLimit, true);
        log.info("Scheduled hotspot refresh created {} tasks (limit={})",
                created.size(), hotspotLimit);
    }
}
