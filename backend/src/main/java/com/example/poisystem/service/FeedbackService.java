package com.example.poisystem.service;

import com.example.poisystem.dto.AuditRequest;
import com.example.poisystem.dto.FeedbackRequest;
import com.example.poisystem.dto.PageResult;
import com.example.poisystem.entity.Bank;
import com.example.poisystem.entity.Community;
import com.example.poisystem.entity.CrawlTask;
import com.example.poisystem.entity.Feedback;
import com.example.poisystem.exception.BusinessException;
import com.example.poisystem.mapper.BankMapper;
import com.example.poisystem.mapper.CommunityMapper;
import com.example.poisystem.mapper.CrawlTaskMapper;
import com.example.poisystem.mapper.FeedbackMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.util.List;

@Service
public class FeedbackService {
    private final FeedbackMapper feedbackMapper;
    private final CrawlTaskMapper crawlTaskMapper;
    private final BankMapper bankMapper;
    private final CommunityMapper communityMapper;
    private final CrawlExecutionService crawlExecutionService;

    @Value("${app.crawl.execute-after-feedback:false}")
    private boolean executeAfterFeedback;

    public FeedbackService(FeedbackMapper feedbackMapper,
                           CrawlTaskMapper crawlTaskMapper,
                           BankMapper bankMapper,
                           CommunityMapper communityMapper,
                           CrawlExecutionService crawlExecutionService) {
        this.feedbackMapper = feedbackMapper;
        this.crawlTaskMapper = crawlTaskMapper;
        this.bankMapper = bankMapper;
        this.communityMapper = communityMapper;
        this.crawlExecutionService = crawlExecutionService;
    }

    @Transactional
    public Feedback submit(FeedbackRequest request) {
        BigDecimal[] coordinates = resolveCoordinates(request);
        Feedback feedback = new Feedback();
        feedback.setTargetType(request.getTargetType());
        feedback.setTargetId(request.getTargetId());
        feedback.setActionType(request.getActionType() == null ? 1 : request.getActionType());
        feedback.setContent(request.getContent().trim());
        feedback.setLng(coordinates[0]);
        feedback.setLat(coordinates[1]);
        feedback.setStatus(0);
        feedbackMapper.insert(feedback);
        return feedbackMapper.selectById(feedback.getId());
    }

    @Transactional
    public CrawlTask audit(Long feedbackId, AuditRequest request) {
        Feedback feedback = feedbackMapper.selectById(feedbackId);
        if (feedback == null) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "反馈记录不存在");
        }
        if (feedback.getStatus() != null && feedback.getStatus() != 0) {
            throw new BusinessException(HttpStatus.CONFLICT, "该反馈已经审核，不能重复处理");
        }

        int affected = feedbackMapper.audit(feedbackId, request.getStatus(),
                trimToNull(request.getAuditNote()));
        if (affected != 1) {
            throw new BusinessException(HttpStatus.CONFLICT, "审核状态已变更，请刷新后重试");
        }
        if (request.getStatus() != 1) {
            return null;
        }

        CrawlTask task = new CrawlTask();
        task.setCenterLng(feedback.getLng());
        task.setCenterLat(feedback.getLat());
        task.setRadius(1000);
        task.setKeyword(feedback.getTargetType() == 1 ? "银行" : "小区");
        task.setTaskType(feedback.getTargetType());
        task.setStatus(0);
        task.setTriggerType(2);
        task.setFeedbackId(feedbackId);
        task.setRequestedCount(0);
        task.setInsertedCount(0);
        task.setUpdatedCount(0);
        crawlTaskMapper.insert(task);

        if (executeAfterFeedback && task.getCenterLng() != null && task.getCenterLat() != null) {
            runAfterCommit(task.getId());
        }
        return crawlTaskMapper.selectById(task.getId());
    }

    public PageResult<Feedback> list(Integer status, int page, int size) {
        int safePage = Math.max(1, page);
        int safeSize = Math.min(100, Math.max(1, size));
        List<Feedback> records = feedbackMapper.findPage(
                status, safeSize, (safePage - 1) * safeSize);
        return new PageResult<Feedback>(
                records, feedbackMapper.countPage(status), safePage, safeSize);
    }

    private BigDecimal[] resolveCoordinates(FeedbackRequest request) {
        BigDecimal lng = request.getLng();
        BigDecimal lat = request.getLat();
        if (request.getTargetId() != null) {
            if (request.getTargetType() == 1) {
                Bank bank = bankMapper.selectById(request.getTargetId());
                if (bank == null) {
                    throw new BusinessException(HttpStatus.NOT_FOUND, "反馈对应的银行不存在");
                }
                if (lng == null) {
                    lng = bank.getLng();
                }
                if (lat == null) {
                    lat = bank.getLat();
                }
            } else {
                Community community = communityMapper.selectById(request.getTargetId());
                if (community == null) {
                    throw new BusinessException(HttpStatus.NOT_FOUND, "反馈对应的小区不存在");
                }
                if (lng == null) {
                    lng = community.getLng();
                }
                if (lat == null) {
                    lat = community.getLat();
                }
            }
        }
        if (lng == null || lat == null) {
            throw new BusinessException("新增 POI 反馈必须提供经纬度");
        }
        return new BigDecimal[]{lng, lat};
    }

    private void runAfterCommit(final Long taskId) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                crawlExecutionService.executeAsync(taskId);
            }
        });
    }

    private String trimToNull(String value) {
        if (value == null || value.trim().isEmpty()) {
            return null;
        }
        return value.trim();
    }
}

