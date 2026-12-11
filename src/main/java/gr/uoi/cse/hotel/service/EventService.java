package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.model.HotelEvent;
import gr.uoi.cse.hotel.repository.EventRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@Transactional
public class EventService {

    private final EventRepository events;

    public EventService(EventRepository events) {
        this.events = events;
    }

    public void log(String entityType, Long entityId, String action, String actor, String details, LocalDateTime now) {
        events.save(new HotelEvent(entityType, entityId, action, actor, details, LocalDateTime.now()));
    }

    public List<HotelEvent> latestEvents() {
        return events.findTop100ByOrderByOccurredAtDesc();
    }


}