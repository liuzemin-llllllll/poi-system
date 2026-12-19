package com.example.poisystem.service;

import com.example.poisystem.dto.CrawlRequest;
import com.example.poisystem.dto.PageResult;
import com.example.poisystem.entity.CrawlTask;
import com.example.poisystem.entity.QueryHot;
import com.example.poisystem.exception.BusinessException;
import com.example.poisystem.mapper.CrawlTaskMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class CrawlTaskService {
    private static final Logger log = LoggerFactory.getLogger(CrawlTaskService.class);

    private final CrawlTaskMapper crawlTaskMapper;
    private final CrawlExecutionService crawlExecutionService;
    private final QueryHotService queryHotService;
    private final Map<String, Long> recentAutoCrawlGrids = new ConcurrentHashMap<String, Long>();
    private static final long AUTO_CRAWL_INTERVAL_MS = 10 * 60 * 1000L;

    public CrawlTaskService(CrawlTaskMapper crawlTaskMapper,
                            CrawlExecutionService crawlExecutionService,
                            QueryHotService queryHotService) {
        this.crawlTaskMapper = crawlTaskMapper;
        this.crawlExecutionService = crawlExecutionService;
        this.queryHotService = queryHotService;
    }

    public CrawlTask createManual(CrawlRequest request) {
        CrawlTask task = new CrawlTask();
        task.setCenterLng(request.getLng());
        task.setCenterLat(request.getLat());
        task.setRadius(request.getRadius() == null ? 1000 : request.getRadius());
        task.setTaskType(request.getTaskType() == null ? 1 : request.getTaskType());
        task.setKeyword(trimToNull(request.getKeyword()));
        task.setStatus(0);
        task.setTriggerType(1);
        task.setRequestedCount(0);
        task.setInsertedCount(0);
        task.setUpdatedCount(0);
        crawlTaskMapper.insert(task);
        crawlExecutionService.executeAsync(task.getId());
        return crawlTaskMapper.selectById(task.getId());
    }

    /**
     * 地图浏览时自动补充当前视野：无需管理员令牌，但同一约 1km 网格 10 分钟内只触发一次。
     */
    public CrawlTask autoCrawl(BigDecimal lng, BigDecimal lat, int radius) {
        if (lng == null || lat == null
                || lng.doubleValue() < -180 || lng.doubleValue() > 180
                || lat.doubleValue() < -90 || lat.doubleValue() > 90) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "坐标超出范围");
        }
        String grid = lng.setScale(2, RoundingMode.HALF_UP).toPlainString()
                + ":" + lat.setScale(2, RoundingMode.HALF_UP).toPlainString();
        long now = System.currentTimeMillis();
        Long last = recentAutoCrawlGrids.get(grid);
        if (last != null && now - last < AUTO_CRAWL_INTERVAL_MS) {
            throw new BusinessException(HttpStatus.TOO_MANY_REQUESTS, "该区域刚刚更新过，请稍后再试");
        }
        recentAutoCrawlGrids.put(grid, now);
        if (recentAutoCrawlGrids.size() > 500) {
            recentAutoCrawlGrids.entrySet().removeIf(entry -> now - entry.getValue() > AUTO_CRAWL_INTERVAL_MS);
        }

        CrawlTask task = new CrawlTask();
        task.setCenterLng(lng);
        task.setCenterLat(lat);
        task.setRadius(Math.min(2000, Math.max(500, radius)));
        task.setTaskType(3);
        task.setTriggerType(4);
        task.setStatus(0);
        task.setRequestedCount(0);
        task.setInsertedCount(0);
        task.setUpdatedCount(0);
        crawlTaskMapper.insert(task);
        crawlExecutionService.executeAsync(task.getId());
        log.info("Auto crawl created from map viewport: grid={}, task={}", grid, task.getId());
        return crawlTaskMapper.selectById(task.getId());
    }

    public CrawlTask createPending(CrawlTask task) {
        task.setStatus(0);
        task.setTriggerType(3);
        task.setRequestedCount(0);
        task.setInsertedCount(0);
        task.setUpdatedCount(0);
        crawlTaskMapper.insert(task);
        return crawlTaskMapper.selectById(task.getId());
    }

    /**
     * 查询热点驱动抓取：按热点类型分别生成银行/小区任务。
     * 同一网格已有待执行或运行中任务时跳过，避免重复调度。
     *
     * @param limit   取前 N 个热点
     * @param execute true 时立即异步执行；false 时只生成待执行任务，便于初赛演示
     */
    public List<CrawlTask> createHotspotTasks(int limit, boolean execute) {
        List<QueryHot> hotspots = queryHotService.top(limit);
        List<CrawlTask> created = new ArrayList<CrawlTask>();
        for (QueryHot hotspot : hotspots) {
            for (int taskType : resolveTaskTypes(hotspot.getTargetType())) {
                if (crawlTaskMapper.countActiveByGrid(
                        hotspot.getLng(), hotspot.getLat(), taskType) > 0) {
                    continue;
                }
                CrawlTask task = new CrawlTask();
                task.setCenterLng(hotspot.getLng());
                task.setCenterLat(hotspot.getLat());
                task.setRadius(1500);
                task.setTaskType(taskType);
                task.setKeyword(taskType == QueryHotService.TARGET_COMMUNITY ? "小区" : "银行");
                CrawlTask saved = createPending(task);
                created.add(saved);
                if (execute) {
                    crawlExecutionService.executeAsync(saved.getId());
                }
            }
        }
        log.info("Hotspot refresh created {} tasks from {} hotspots", created.size(), hotspots.size());
        return created;
    }

    public CrawlTask run(Long id) {
        CrawlTask task = get(id);
        if (task.getStatus() != 0) {
            throw new BusinessException(HttpStatus.CONFLICT, "只有待执行任务可以运行");
        }
        crawlExecutionService.executeAsync(id);
        return get(id);
    }

    public CrawlTask get(Long id) {
        CrawlTask task = crawlTaskMapper.selectById(id);
        if (task == null) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "抓取任务不存在");
        }
        return task;
    }

    public PageResult<CrawlTask> list(int page, int size) {
        int safePage = Math.max(1, page);
        int safeSize = Math.min(100, Math.max(1, size));
        List<CrawlTask> records = crawlTaskMapper.findPage(safeSize, (safePage - 1) * safeSize);
        return new PageResult<CrawlTask>(
                records, crawlTaskMapper.countAll(), safePage, safeSize);
    }

    private int[] resolveTaskTypes(Integer targetType) {
        if (targetType != null && targetType == QueryHotService.TARGET_BANK) {
            return new int[]{QueryHotService.TARGET_BANK};
        }
        if (targetType != null && targetType == QueryHotService.TARGET_COMMUNITY) {
            return new int[]{QueryHotService.TARGET_COMMUNITY};
        }
        return new int[]{QueryHotService.TARGET_BANK, QueryHotService.TARGET_COMMUNITY};
    }

    private String trimToNull(String value) {
        if (value == null || value.trim().isEmpty()) {
            return null;
        }
        return value.trim();
    }
}
