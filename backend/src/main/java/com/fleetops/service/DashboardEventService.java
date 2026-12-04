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

    public SseEmitter subscribe() {
        SseEmitter emitter = new SseEmitter(EMITTER_TIMEOUT_MS);
        emitters.add(emitter);

        emitter.onCompletion(() -> emitters.remove(emitter));
        emitter.onTimeout(() -> {
            emitters.remove(emitter);
            emitter.complete();
        });
        emitter.onError(ex -> emitters.remove(emitter));

        try {
            emitter.send(SseEmitter.event()
                    .name("connected")
                    .data(Map.of("status", "connected", "timestamp", LocalDateTime.now().toString())));
        } catch (IOException e) {
            emitters.remove(emitter);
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
        if (emitters.isEmpty()) {
            return;
        }
        Map<String, Object> payload = Map.of(
                "type", eventType,
                "entityId", entityId != null ? entityId : "",
                "timestamp", LocalDateTime.now().toString()
        );
        for (SseEmitter emitter : emitters) {
            try {
                emitter.send(SseEmitter.event().name("ops-update").data(payload));
            } catch (Exception ex) {
                emitters.remove(emitter);
            }
        }
    }
}
