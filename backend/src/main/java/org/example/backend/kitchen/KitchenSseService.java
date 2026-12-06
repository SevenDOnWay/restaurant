package org.example.backend.kitchen;

import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** Tells connected kitchen screens that tickets changed. Works for a single server instance. */
@Service
public class KitchenSseService {

    private final List<SseEmitter> emitters = new CopyOnWriteArrayList<>();

    public SseEmitter subscribe() {
        SseEmitter emitter = new SseEmitter(30 * 60 * 1000L);
        emitters.add(emitter);
        emitter.onCompletion(() -> emitters.remove(emitter));
        emitter.onTimeout(() -> emitters.remove(emitter));
        emitter.onError(e -> emitters.remove(emitter));
        send(emitter, "connected");
        return emitter;
    }

    public void broadcastTickets() {
        emitters.forEach(emitter -> send(emitter, "tickets-changed"));
    }

    private void send(SseEmitter emitter, String event) {
        try {
            emitter.send(SseEmitter.event().name(event).data(event));
        } catch (IOException | IllegalStateException e) {
            emitters.remove(emitter);
        }
    }
}
