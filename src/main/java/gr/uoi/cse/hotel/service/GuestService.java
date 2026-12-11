package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.model.Guest;
import gr.uoi.cse.hotel.repository.GuestRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import gr.uoi.cse.hotel.dto.GuestInfo;


import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Service
@Transactional
public class GuestService {

    private final GuestRepository guests;
    private final EventService eventService;
    private final NotificationService notificationService;

    public GuestService(GuestRepository guests,
                        EventService eventService,
                        NotificationService notificationService) {
        this.guests = guests;
        this.eventService = eventService;
        this.notificationService = notificationService;
    }

    private void validateGuest(GuestInfo details, Long guestId) {
        List<String> errors = new ArrayList<>();

        if (details.firstName() == null || details.firstName().trim().length() < 2)
            errors.add("First name must contain at least 2 characters");
        if (details.lastName() == null || details.lastName().trim().length() < 2)
            errors.add("Last name must contain at least 2 characters");
        if (details.email() == null || !details.email().matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$"))
            errors.add("Valid email is required");
        if (details.email() != null) {
            Optional<Guest> existing = guests.findByEmailIgnoreCase(details.email().trim());
            if (existing.isPresent() && (guestId == null || !existing.get().getId().equals(guestId)))
                errors.add("Email already registered");
        }
        if (details.phone() != null && !details.phone().isBlank() && !details.phone().matches("[+0-9 ()-]{7,25}"))
            errors.add("Invalid phone");
        if (details.country() == null || details.country().isBlank())
            errors.add("Country is required");
        if (!errors.isEmpty())
            throw new IllegalArgumentException(String.join("; ", errors));
    }

    public Guest createGuest(GuestInfo details, String actor, boolean sendWelcome) {
        validateGuest(details, null);
        Guest g = new Guest(details.firstName().trim(), details.lastName().trim(),
                details.email().trim().toLowerCase(), clean(details.phone()), details.country().trim(),
                clean(details.documentNumber()));
        g.setVip(details.vip());
        g = guests.save(g);
        eventService.log("GUEST", g.getId(), "CREATED", actor,
                "email=" + g.getEmail() + ", vip=" + details.vip(), LocalDateTime.now());
        if (sendWelcome)
            notificationService.send(g.getEmail(), "Welcome", "Welcome " + g.getFirstName());
        return g;

    }

    public Guest updateGuest(Long id, GuestInfo details, String actor, boolean sendNotice) {
        Guest g = getGuest(id);
        validateGuest(details, id);

        String email = details.email();
        String changes = g.getEmail() + "->" + email;

        g.setFirstName(details.firstName().trim());
        g.setLastName(details.lastName().trim());
        g.setEmail(email.trim().toLowerCase());
        g.setPhone(clean(details.phone()));
        g.setCountry(details.country().trim());
        g.setDocumentNumber(clean(details.documentNumber()));
        g.setVip(details.vip());

        guests.save(g);
        eventService.log("GUEST", id, "UPDATED", actor, changes, LocalDateTime.now());

        if (sendNotice) {
            notificationService.send(g.getEmail(), "Profile updated", "Your guest profile was updated");
        }

        return g;
    }
    public Guest getGuest(Long id) {
        return guests.findById(id).orElseThrow(() -> new IllegalArgumentException("Guest not found"));

    }
    private String clean(String s) {
        return s == null || s.isBlank() ? null : s.trim();

    }

}