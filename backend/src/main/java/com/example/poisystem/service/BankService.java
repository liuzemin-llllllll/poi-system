package com.example.poisystem.service;

import com.example.poisystem.dto.PageResult;
import com.example.poisystem.entity.Bank;
import com.example.poisystem.exception.BusinessException;
import com.example.poisystem.mapper.BankMapper;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@Service
public class BankService {
    private final BankMapper bankMapper;

    public BankService(BankMapper bankMapper) {
        this.bankMapper = bankMapper;
    }

    public PageResult<Bank> list(String keyword, String serviceType,
                                 BigDecimal minLng, BigDecimal maxLng,
                                 BigDecimal minLat, BigDecimal maxLat,
                                 String sort, int page, int size) {
        int safePage = Math.max(1, page);
        int safeSize = Math.min(100, Math.max(1, size));
        String orderBy = resolveOrder(sort);
        List<Bank> records = bankMapper.findPage(
                emptyToNull(keyword), emptyToNull(serviceType),
                minLng, maxLng, minLat, maxLat,
                orderBy, safeSize, (safePage - 1) * safeSize);
        long total = bankMapper.countPage(
                emptyToNull(keyword), emptyToNull(serviceType),
                minLng, maxLng, minLat, maxLat);
        return new PageResult<Bank>(records, total, safePage, safeSize);
    }

    public Bank get(Long id) {
        Bank bank = bankMapper.selectById(id);
        if (bank == null) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "银行网点不存在");
        }
        return bank;
    }

    public List<Bank> all(int limit) {
        return bankMapper.selectAll(Math.min(500, Math.max(1, limit)));
    }

    public List<Map<String, Object>> nearby(BigDecimal lng, BigDecimal lat, int radius, int limit) {
        return nearby(lng, lat, radius, limit, null);
    }

    /**
     * serviceType 为空时返回全部银行；传入 ATM 可支持“小区 1 公里内所有 ATM”场景。
     */
    public List<Map<String, Object>> nearby(BigDecimal lng, BigDecimal lat, int radius,
                                            int limit, String serviceType) {
        int safeRadius = Math.min(5000, Math.max(100, radius));
        String safeType = emptyToNull(serviceType);
        return bankMapper.findNearby(lng, lat, safeRadius,
                Math.min(100, Math.max(1, limit)), safeType);
    }

    private String resolveOrder(String sort) {
        if ("name".equals(sort)) {
            return "name ASC";
        }
        if ("oldest".equals(sort)) {
            return "create_time ASC";
        }
        return "update_time DESC";
    }

    private String emptyToNull(String value) {
        return value == null || value.trim().isEmpty() ? null : value.trim();
    }
}

