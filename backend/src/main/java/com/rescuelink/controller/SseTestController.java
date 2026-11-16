package com.rescuelink.controller;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.Instant;
import java.util.Map;

/**
 * Setup check: GET /api/events/test sends one test event, then closes.
 * The real event hub (GET /api/events) is Member 5's module.
 */
@RestController
public class SseTestController {

    @GetMapping(path = "/events/test", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter testStream() throws IOException {
        SseEmitter emitter = new SseEmitter(10_000L);
        emitter.send(SseEmitter.event()
                .name("test")
                .data(Map.of("message", "SSE connected", "timestamp", Instant.now().toString())));
        emitter.complete();
        return emitter;
    }
}
