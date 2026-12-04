package gr.uoi.cse.hotel.service;
import gr.uoi.cse.hotel.model.Guest;
import gr.uoi.cse.hotel.model.HotelEvent;
import gr.uoi.cse.hotel.repository.GuestRepository;
import gr.uoi.cse.hotel.repository.NotificationService;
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

    public Guest createGuest(GuestInfo details, String actor, boolean sendWelcome) {
        List<String> e = new ArrayList<>();
        if (firstName == null || firstName.trim().length() < 2)
            e.add("First name must contain at least 2 characters");
        if (lastName == null || lastName.trim().length() < 2)
            e.add("Last name must contain at least 2 characters");
        if (email == null || !email.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$"))
            e.add("Valid email is required");
        if (email != null && guests.findByEmailIgnoreCase(email.trim()).isPresent())
            e.add("Email already registered");
        if (phone != null && !phone.isBlank() && !phone.matches("[+0-9 ()-]{7,25}"))
            e.add("Invalid phone");
        if (country == null || country.isBlank())
            e.add("Country is required");
        if (!e.isEmpty())
            throw new IllegalArgumentException(String.join("; ", e));
        Guest g = new Guest(firstName.trim(), lastName.trim(), email.trim().toLowerCase(), clean(phone), country.trim(),
                clean(documentNumber));
        g.setVip(vip);
        g = guests.save(g);
        events.save(new HotelEvent("GUEST", g.getId(), "CREATED", actor, "email=" + g.getEmail() + ", vip=" + vip,
                LocalDateTime.now()));
        if (sendWelcome)
            outbox.add("TO=" + g.getEmail() + "|SUBJECT=Welcome|BODY=Welcome " + g.getFirstName());
        return g;

    }
    //guestManager
    public Guest updateGuest(Long id, String firstName, String lastName, String email, String phone, String country,
                             String documentNumber, boolean vip, String actor, boolean sendNotice) {
        Guest g = getGuest(id);
        List<String> e = new ArrayList<>();
        if (firstName == null || firstName.trim().length() < 2)
            e.add("First name must contain at least 2 characters");
        if (lastName == null || lastName.trim().length() < 2)
            e.add("Last name must contain at least 2 characters");
        if (email == null || !email.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$"))
            e.add("Valid email is required");
        Optional<Guest> old = email == null ? Optional.empty() : guests.findByEmailIgnoreCase(email.trim());
        if (old.isPresent() && !old.get().getId().equals(id))
            e.add("Email already registered");
        if (phone != null && !phone.isBlank() && !phone.matches("[+0-9 ()-]{7,25}"))
            e.add("Invalid phone");
        if (country == null || country.isBlank())
            e.add("Country is required");
        if (!e.isEmpty())
            throw new IllegalArgumentException(String.join("; ", e));
        String changes = g.getEmail() + "->" + email;
        g.setFirstName(firstName.trim());
        g.setLastName(lastName.trim());
        g.setEmail(email.trim().toLowerCase());
        g.setPhone(clean(phone));
        g.setCountry(country.trim());
        g.setDocumentNumber(clean(documentNumber));
        g.setVip(vip);
        guests.save(g);
        events.save(new HotelEvent("GUEST", id, "UPDATED", actor, changes, LocalDateTime.now()));
        if (sendNotice)
            outbox.add("TO=" + g.getEmail() + "|SUBJECT=Profile updated|BODY=Your guest profile was updated");
        return g;

    }

}