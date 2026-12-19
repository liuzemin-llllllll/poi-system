package com.example.poisystem.dto;

import java.util.List;
import java.util.Map;

public class StatsResponse {
    private final long bankCount;
    private final long communityCount;
    private final long pendingFeedbackCount;
    private final long pendingTaskCount;
    private final Map<String, Long> bankTypeDistribution;
    private final List<Map<String, Object>> priceDistribution;

    public StatsResponse(long bankCount, long communityCount, long pendingFeedbackCount,
                         long pendingTaskCount, Map<String, Long> bankTypeDistribution,
                         List<Map<String, Object>> priceDistribution) {
        this.bankCount = bankCount;
        this.communityCount = communityCount;
        this.pendingFeedbackCount = pendingFeedbackCount;
        this.pendingTaskCount = pendingTaskCount;
        this.bankTypeDistribution = bankTypeDistribution;
        this.priceDistribution = priceDistribution;
    }

    public long getBankCount() {
        return bankCount;
    }

    public long getCommunityCount() {
        return communityCount;
    }

    public long getPendingFeedbackCount() {
        return pendingFeedbackCount;
    }

    public long getPendingTaskCount() {
        return pendingTaskCount;
    }

    public Map<String, Long> getBankTypeDistribution() {
        return bankTypeDistribution;
    }

    public List<Map<String, Object>> getPriceDistribution() {
        return priceDistribution;
    }
}

