package com.flashcart.order;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
public class AuditLogService {

    // REQUIRES_NEW suspends the current transaction and creates a new one.
    // This means audit logs will be written even if the main order transaction rolls back.
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void logOrderCreation(Long orderId, String userId) {
        log.info("[Audit Log] Order {} created by user {}", orderId, userId);
        // In a real project, you would save this to an audit_logs table
    }
}