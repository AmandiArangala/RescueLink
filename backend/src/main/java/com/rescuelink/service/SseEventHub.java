package com.rescuelink.service;

import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

@Service
public class SseEventHub {
    private final List<OperatorSubscription> operatorSubscriptions = new CopyOnWriteArrayList<>();

    public SseEmitter subscribe(String role, String ambulanceId) {
        SseEmitter emitter = new SseEmitter(0L);
        operatorSubscriptions.add(new OperatorSubscription(role, ambulanceId, emitter));
        emitter.onCompletion(() -> remove(emitter));
        emitter.onTimeout(() -> remove(emitter));
        return emitter;
    }

    public void publish(String role, String ambulanceId, String eventName, Object data) {
        for (OperatorSubscription subscription : operatorSubscriptions) {
            if (!"OPERATOR".equals(subscription.role()) || ambulanceId != null
                    && !ambulanceId.equals(subscription.ambulanceId())) {
                continue;
            }
            try {
                subscription.emitter().send(SseEmitter.event().name(eventName).data(data));
            } catch (IOException | IllegalStateException exception) {
                remove(subscription.emitter());
            }
        }
    }

    private void remove(SseEmitter emitter) {
        operatorSubscriptions.removeIf(subscription -> subscription.emitter() == emitter);
    }

    private record OperatorSubscription(String role, String ambulanceId, SseEmitter emitter) {}
}
