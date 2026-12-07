package com.fleetops.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Lightweight Server-Sent Events hub broadcasting committed operational updates
 * (shipments, vehicles, routes, deliveries, seeding) to subscribed dashboards.
 */
@Slf4j
@Service
public class DashboardEventService {

    private static final long EMITTER_TIMEOUT_MS = 180_000L;
    private final List<SseEmitter> emitters = new CopyOnWriteArrayList<>();
    private final List<SseEmitter> driverEmitters = new CopyOnWriteArrayList<>();

    public SseEmitter subscribe() {
        return registerEmitter(emitters);
    }

    /**
     * Subscribes a driver client to sanitized refresh signals (without cross-driver entity IDs).
     */
    public SseEmitter subscribeDriverStream() {
        return registerEmitter(driverEmitters);
    }

    private SseEmitter registerEmitter(List<SseEmitter> pool) {
        SseEmitter emitter = new SseEmitter(EMITTER_TIMEOUT_MS);
        pool.add(emitter);

        emitter.onCompletion(() -> pool.remove(emitter));
        emitter.onTimeout(() -> {
            pool.remove(emitter);
            emitter.complete();
        });
        emitter.onError(ex -> pool.remove(emitter));

        try {
            synchronized (emitter) {
                emitter.send(SseEmitter.event()
                        .name("connected")
                        .data(Map.of("status", "connected", "timestamp", LocalDateTime.now().toString())));
            }
        } catch (IOException e) {
            pool.remove(emitter);
            emitter.completeWithError(e);
        }
        return emitter;
    }

    public void publishAfterCommit(String eventType, String entityId) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    publish(eventType, entityId);
                }
            });
        } else {
            publish(eventType, entityId);
        }
    }

    public void publish(String eventType, String entityId) {
        String ts = LocalDateTime.now().toString();
        if (!emitters.isEmpty()) {
            Map<String, Object> payload = Map.of(
                    "type", eventType,
                    "entityId", entityId != null ? entityId : "",
                    "timestamp", ts
            );
            broadcastToPool(emitters, payload);
        }
        if (!driverEmitters.isEmpty()) {
            Map<String, Object> driverPayload = Map.of(
                    "type", eventType != null ? eventType : "SYNC_REFRESH",
                    "timestamp", ts
            );
            broadcastToPool(driverEmitters, driverPayload);
        }
    }

    private void broadcastToPool(List<SseEmitter> pool, Map<String, Object> payload) {
        for (SseEmitter emitter : pool) {
            try {
                synchronized (emitter) {
                    emitter.send(SseEmitter.event().name("ops-update").data(payload));
                }
            } catch (Exception ex) {
                pool.remove(emitter);
                try {
                    emitter.completeWithError(ex);
                } catch (Exception ignored) {
                    // Already completed
                }
            }
        }
    }
}
