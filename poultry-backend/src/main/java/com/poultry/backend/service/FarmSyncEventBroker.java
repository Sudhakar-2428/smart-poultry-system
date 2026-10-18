package com.poultry.backend.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;

@Slf4j
@Component
public class FarmSyncEventBroker {

    private final Map<Long, List<SseEmitter>> emittersByFarm = new ConcurrentHashMap<>();
    private final Map<Long, AtomicLong> versionByFarm = new ConcurrentHashMap<>();

    public SseEmitter subscribe(Long farmId) {
        // 30 minute timeout
        SseEmitter emitter = new SseEmitter(1800000L);
        emittersByFarm.computeIfAbsent(farmId, k -> new CopyOnWriteArrayList<>()).add(emitter);

        emitter.onCompletion(() -> removeEmitter(farmId, emitter));
        emitter.onTimeout(() -> removeEmitter(farmId, emitter));
        emitter.onError((e) -> removeEmitter(farmId, emitter));

        try {
            long currentVer = getVersion(farmId);
            emitter.send(SseEmitter.event()
                    .name("INIT")
                    .data(Map.of("farmId", farmId, "version", currentVer, "message", "Connected to SmartPoultry sync stream")));
        } catch (IOException e) {
            removeEmitter(farmId, emitter);
        }

        return emitter;
    }

    private void removeEmitter(Long farmId, SseEmitter emitter) {
        List<SseEmitter> list = emittersByFarm.get(farmId);
        if (list != null) {
            list.remove(emitter);
        }
    }

    public long getVersion(Long farmId) {
        return versionByFarm.computeIfAbsent(farmId, k -> new AtomicLong(1)).get();
    }

    public void publishEvent(Long farmId, String eventType, Object payload) {
        long newVersion = versionByFarm.computeIfAbsent(farmId, k -> new AtomicLong(0)).incrementAndGet();

        List<SseEmitter> emitters = emittersByFarm.get(farmId);
        if (emitters == null || emitters.isEmpty()) {
            log.debug("No active SSE listeners for Farm ID {}", farmId);
            return;
        }

        Map<String, Object> eventData = Map.of(
                "farmId", farmId,
                "eventType", eventType,
                "version", newVersion,
                "payload", payload != null ? payload : Map.of(),
                "timestamp", System.currentTimeMillis()
        );

        for (SseEmitter emitter : emitters) {
            try {
                emitter.send(SseEmitter.event()
                        .name(eventType)
                        .data(eventData));
            } catch (Exception ex) {
                removeEmitter(farmId, emitter);
            }
        }
    }
}
