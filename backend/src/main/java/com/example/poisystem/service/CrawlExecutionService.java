package com.example.poisystem.service;

import com.example.poisystem.entity.Bank;
import com.example.poisystem.entity.Community;
import com.example.poisystem.entity.CrawlTask;
import com.example.poisystem.entity.DataUpdateLog;
import com.example.poisystem.mapper.BankMapper;
import com.example.poisystem.mapper.CommunityMapper;
import com.example.poisystem.mapper.CrawlTaskMapper;
import com.example.poisystem.mapper.DataUpdateLogMapper;
import com.example.poisystem.util.AmapPoi;
import com.example.poisystem.util.AmapPoiClient;
import com.example.poisystem.util.PoiDataCleaner;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
public class CrawlExecutionService {
    private static final Logger log = LoggerFactory.getLogger(CrawlExecutionService.class);

    private final CrawlTaskMapper crawlTaskMapper;
    private final BankMapper bankMapper;
    private final CommunityMapper communityMapper;
    private final DataUpdateLogMapper updateLogMapper;
    private final AmapPoiClient amapPoiClient;

    @Value("${app.crawl.min-interval-ms:350}")
    private long minIntervalMs;

    @Value("${app.crawl.page-size:25}")
    private int pageSize;

    @Value("${app.crawl.max-pages:40}")
    private int maxPages;

    public CrawlExecutionService(CrawlTaskMapper crawlTaskMapper,
                                 BankMapper bankMapper,
                                 CommunityMapper communityMapper,
                                 DataUpdateLogMapper updateLogMapper,
                                 AmapPoiClient amapPoiClient) {
        this.crawlTaskMapper = crawlTaskMapper;
        this.bankMapper = bankMapper;
        this.communityMapper = communityMapper;
        this.updateLogMapper = updateLogMapper;
        this.amapPoiClient = amapPoiClient;
    }

    @Async("crawlExecutor")
    public void executeAsync(Long taskId) {
        CrawlTask task = crawlTaskMapper.selectById(taskId);
        if (task == null || task.getStatus() == null || task.getStatus() != 0) {
            return;
        }
        if (crawlTaskMapper.markRunning(taskId) != 1) {
            return;
        }

        int requested = 0;
        int inserted = 0;
        int updated = 0;
        try {
            List<String> keywords = resolveKeywords(task);
            for (int index = 0; index < keywords.size(); index++) {
                String keyword = keywords.get(index);
                boolean communitySearch = task.getTaskType() != null
                        && (task.getTaskType() == 2
                        || (task.getTaskType() == 3 && "小区".equals(keyword)));
                String typeCode = communitySearch ? "120300" : "160100|160300";
                boolean hasMore = true;
                int pageLimit = task.getTriggerType() != null && task.getTriggerType() == 4
                        ? Math.min(2, maxPages) : maxPages;
                for (int page = 1; page <= pageLimit && hasMore; page++) {
                    if (index > 0 || page > 1) {
                        paceRequests();
                    }
                    List<AmapPoi> pois = amapPoiClient.search(
                            task.getCenterLng(), task.getCenterLat(),
                            task.getRadius(), keyword, typeCode, page, pageSize);
                    requested += pois.size();
                    for (AmapPoi poi : pois) {
                        if (communitySearch) {
                            if (!PoiDataCleaner.isResidentialCommunity(poi)) {
                                continue;
                            }
                            int result = upsertCommunity(poi);
                            inserted += result == 1 ? 1 : 0;
                            updated += result == 2 ? 1 : 0;
                        } else {
                            if (!PoiDataCleaner.isBankPoi(poi)) {
                                continue;
                            }
                            int result = upsertBank(poi);
                            inserted += result == 1 ? 1 : 0;
                            updated += result == 2 ? 1 : 0;
                        }
                    }
                    hasMore = pois.size() >= pageSize;
                }
            }
            crawlTaskMapper.markSuccess(taskId, requested, inserted, updated);
            log.info("Crawl task {} completed: requested={}, inserted={}, updated={}",
                    taskId, requested, inserted, updated);
        } catch (Exception exception) {
            String message = exception.getMessage() == null
                    ? exception.getClass().getSimpleName()
                    : exception.getMessage();
            crawlTaskMapper.markFailed(taskId, truncate(message, 1000));
            log.warn("Crawl task {} failed: {}", taskId, message);
        }
    }

    private int upsertBank(AmapPoi poi) {
        Bank existing = poi.getSourcePoiId() == null ? null
                : bankMapper.selectBySourcePoiId("高德POI", poi.getSourcePoiId());
        if (existing == null) {
            existing = bankMapper.selectByNameAddr(poi.getName(), poi.getAddress());
        }
        Bank bank = new Bank();
        bank.setName(poi.getName());
        bank.setAddress(poi.getAddress());
        bank.setLng(poi.getLng());
        bank.setLat(poi.getLat());
        bank.setPhone(poi.getPhone());
        bank.setOpenTime(poi.getOpenTime());
        bank.setServiceType(PoiDataCleaner.bankServiceType(poi));
        bank.setSource("高德POI");
        bank.setSourcePoiId(poi.getSourcePoiId());
        if (existing == null) {
            bankMapper.insert(bank);
            writeLog(1, bank.getId(), "INSERT", bank.getSource(), bank.getName());
            return 1;
        }
        bank.setId(existing.getId());
        bankMapper.update(bank);
        writeLog(1, bank.getId(), "UPDATE", bank.getSource(), "增量刷新：" + bank.getName());
        return 2;
    }

    private int upsertCommunity(AmapPoi poi) {
        Community existing = poi.getSourcePoiId() == null ? null
                : communityMapper.selectBySourcePoiId("高德POI", poi.getSourcePoiId());
        if (existing == null) {
            existing = communityMapper.selectByNameAddr(poi.getName(), poi.getAddress());
        }
        Community community = new Community();
        community.setName(poi.getName());
        community.setAddress(poi.getAddress());
        community.setLng(poi.getLng());
        community.setLat(poi.getLat());
        community.setSource("高德POI");
        community.setSourcePoiId(poi.getSourcePoiId());
        if (existing == null) {
            communityMapper.insert(community);
            writeLog(2, community.getId(), "INSERT", community.getSource(), community.getName());
            return 1;
        }
        community.setId(existing.getId());
        community.setBuildYear(existing.getBuildYear());
        community.setAvgPrice(existing.getAvgPrice());
        communityMapper.update(community);
        writeLog(2, community.getId(), "UPDATE", community.getSource(), "增量刷新：" + community.getName());
        return 2;
    }

    private List<String> resolveKeywords(CrawlTask task) {
        List<String> keywords = new ArrayList<String>();
        if (task.getTaskType() == null || task.getTaskType() == 3) {
            keywords.add("银行");
            keywords.add("小区");
        } else if (task.getTaskType() == 2) {
            keywords.add(task.getKeyword() == null ? "小区" : task.getKeyword());
        } else {
            keywords.add(task.getKeyword() == null ? "银行" : task.getKeyword());
        }
        return keywords;
    }

    private void writeLog(int type, Long dataId, String operation, String source, String summary) {
        DataUpdateLog updateLog = new DataUpdateLog();
        updateLog.setDataType(type);
        updateLog.setDataId(dataId);
        updateLog.setOperationType(operation);
        updateLog.setSource(source);
        updateLog.setChangeSummary(truncate(summary, 1000));
        updateLogMapper.insert(updateLog);
    }

    private void paceRequests() {
        if (minIntervalMs <= 0) {
            return;
        }
        try {
            Thread.sleep(minIntervalMs);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }

    private String truncate(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength);
    }
}

