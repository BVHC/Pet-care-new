package com.petcare.module.ai.service;

import java.time.Instant;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.petcare.module.ai.repository.AiRecoEventRepository;

/**
 * Xóa sự kiện gợi ý quá hạn lưu theo lô (ST25, BR-AI-38, docs/adr/0167). Mỗi lời gọi là một transaction riêng.
 */
@Service
public class RecoEventCleanupService {

    private final AiRecoEventRepository events;

    public RecoEventCleanupService(AiRecoEventRepository events) {
        this.events = events;
    }

    @Transactional
    public int deleteExpiredBatch(Instant cutoff, int limit) {
        return events.deleteExpiredBefore(cutoff, limit);
    }
}

