package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.model.Room;
import gr.uoi.cse.hotel.repository.RoomRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static java.time.LocalDateTime.now;

@Service
@Transactional
public class RoomService {
    private final RoomRepository rooms;
    private final EventService eventService;

    public RoomService(RoomRepository rooms, EventService eventService) {
        this.rooms = rooms;
        this.eventService = eventService;
    }

    public void markRoomClean(Long id, boolean inspected, String employee) {
        Room r = rooms.findById(id).orElseThrow(() -> new IllegalArgumentException("Room not found"));
        if (!inspected)
            throw new IllegalArgumentException("Room inspection is required");
        r.setClean(true);
        rooms.save(r);
        eventService.log("ROOM", id, "CLEANED", employee, "room=" + r.getNumber(), now());

    }
}