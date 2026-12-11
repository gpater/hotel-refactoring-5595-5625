package gr.uoi.cse.hotel.service;

import org.springframework.stereotype.Service;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

@Service
public class NotificationService {

    private final List<String> outbox = new CopyOnWriteArrayList<>();

    public void send(String to, String subject, String body) {
        outbox.add("TO=" + to + "|SUBJECT=" + subject + "|BODY=" + body);
    }

    public List<String> outbox() {
        return List.copyOf(outbox);
    }

    public void clearOutbox() {
        outbox.clear();
    }
}