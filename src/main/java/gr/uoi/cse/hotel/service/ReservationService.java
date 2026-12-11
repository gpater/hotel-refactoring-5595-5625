package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.dto.PriceBreakdown;
import gr.uoi.cse.hotel.dto.*;
import gr.uoi.cse.hotel.model.*;
import gr.uoi.cse.hotel.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

@Service
@Transactional
public class ReservationService {

    //private static final Set<String> VALID_SOURCES = Set.of("DIRECT", "PHONE", "BOOKING_SITE", "AGENCY");
    private static final int MAX_SPECIAL_REQUESTS_LENGTH = 1000;
    private static final DateTimeFormatter CODE_FORMATTER = DateTimeFormatter.ofPattern("yyMMddHHmmss");

    private final ReservationRepository reservations;
    private final GuestRepository guests;
    private final RoomRepository rooms;
    private final PricingService pricingService;
    private final EventService eventService;
    private final NotificationService notificationService;
    private final PaymentService paymentService;


    public ReservationService(ReservationRepository reservations,
                              GuestRepository guests,
                              RoomRepository rooms,
                              PricingService pricingService,
                              EventService eventService,
                              NotificationService notificationService,
                              PaymentService paymentService) {
        this.reservations = reservations;
        this.guests = guests;
        this.rooms = rooms;
        this.pricingService = pricingService;
        this.eventService = eventService;
        this.notificationService = notificationService;
        this.paymentService = paymentService;
    }

    public List<Reservation> searchReservations(String query, String status, LocalDate from, LocalDate to,
                                                String source, boolean unpaidOnly) {

        List<Reservation> result = new ArrayList<>(reservations.findAllByOrderByCheckInDateDesc());

        if (query != null && !query.isBlank()) {
            String q = query.trim().toLowerCase();
            result = result.stream()
                    .filter(x -> matchesQuery(x, q)).toList();

        }

        if (status != null && !status.isBlank() && !status.equals("ALL")) {
            ReservationStatus s = ReservationStatus.valueOf(status);
            result = result.stream().filter(x -> x.getStatus() == s).toList();

        }

        if (from != null)
            result = result.stream().filter(x -> !x.getCheckOutDate().isBefore(from)).toList();

        if (to != null)
            result = result.stream().filter(x -> !x.getCheckInDate().isAfter(to)).toList();

        if (source != null && !source.isBlank() && !source.equals("ALL"))
            result = result.stream().filter(x -> source.equalsIgnoreCase(x.getSource())).toList();

        if (unpaidOnly)
            result = result.stream().filter(
                            x -> x.getPaymentStatus() != PaymentStatus.PAID && x.getStatus() != ReservationStatus.CANCELLED)
                    .toList();

        return result;

    }

    private boolean matchesQuery(Reservation reservation, String query) {
        return reservation.getCode().toLowerCase().contains(query)
                || reservation.getGuest().getFullName().toLowerCase().contains(query)
                || reservation.getGuest().getEmail().toLowerCase().contains(query)
                || reservation.getRoom().getNumber().toLowerCase().contains(query);
    }

    private static final Set<String> VALID_SOURCES = Set.of("DIRECT", "PHONE", "BOOKING_SITE", "AGENCY");

    private void validateReservationInput(ReservationRequest details, boolean requireGuest) {
        if (details == null) {
            throw new IllegalArgumentException("Reservation details are required");
        }

        List<String> errors = new ArrayList<>();
        validateIds(details, requireGuest, errors);
        validateDates(details.checkIn(), details.checkOut(), errors);
        validateGuestCounts(details, errors);
        validateMetadata(details, errors);

        if (!errors.isEmpty()) {
            throw new IllegalArgumentException(String.join("; ", errors));
        }
    }

    private void validateIds(ReservationRequest details, boolean requireGuest, List<String> errors) {
        if (requireGuest && details.guestId() == null) errors.add("Guest is required");
        if (details.roomId() == null) errors.add("Room is required");
    }

    private void validateDates(LocalDate checkIn, LocalDate checkOut, List<String> errors) {
        if (checkIn == null) errors.add("Check-in date is required");
        if (checkOut == null) errors.add("Check-out date is required");
        if (checkIn != null && checkOut != null && !checkOut.isAfter(checkIn))
            errors.add("Check-out must be after check-in");
        if (checkIn != null && checkIn.isBefore(LocalDate.now()))
            errors.add("Check-in cannot be in the past");
    }

    private void validateGuestCounts(ReservationRequest details, List<String> errors) {
        if (details.adults() < 1) errors.add("At least one adult is required");
        if (details.children() < 0) errors.add("Children cannot be negative");
    }

    private void validateMetadata(ReservationRequest details, List<String> errors) {
        if (details.specialRequests() != null && details.specialRequests().length() > 1000)
            errors.add("Special requests must not exceed 1000 characters");
        if (details.source() == null || !VALID_SOURCES.contains(details.source()))
            errors.add("A valid source is required");
    }


    public Reservation createReservation(ReservationRequest details) {
        validateReservationInput(details, true);

        Guest guest = guests.findById(details.guestId())
                .orElseThrow(() -> new IllegalArgumentException("Guest not found"));
        Room room = getAvailableRoom(details, null);
        PriceRequest pack = new PriceRequest(
                details.checkIn(),
                details.checkOut(),
                details.adults(),
                details.children(),
                details.breakfast(),
                details.parking(),
                details.airportTransfer(),
                details.promoCode(),
                guest.isVip());
        PriceBreakdown price = pricingService.calculatePrice(
                room, pack
        );

        Reservation reservation = buildReservation(details, guest, room, price);
        reservation = reservations.save(reservation);

        handlePostCreation(reservation, details);

        return reservation;
    }

    public Reservation updateReservation(Long id, ReservationRequest details) {
        Reservation r = getReservation(id);
        validateReservationInput(details, false);

        if (r.getStatus() == ReservationStatus.CHECKED_OUT || r.getStatus() == ReservationStatus.CANCELLED)
            throw new IllegalStateException("Completed or cancelled reservation cannot be edited");

        Room room = getAvailableRoom(details, id);
        PriceBreakdown price = pricingService.calculatePrice(room, toPriceRequest(details, r.getGuest().isVip()));

        String changes = describeChanges(r, room, details, price);

        r.setRoom(room);
        r.setCheckInDate(details.checkIn());
        r.setCheckOutDate(details.checkOut());
        r.setAdults(details.adults());
        r.setChildren(details.children());
        r.setBreakfast(details.breakfast());
        r.setParking(details.parking());
        r.setAirportTransfer(details.airportTransfer());
        r.setSpecialRequests(clean(details.specialRequests()));
        r.setSource(details.source());
        r.setRoomAmount(price.roomAmount());
        r.setExtrasAmount(price.extrasAmount());
        r.setDiscountAmount(price.discountAmount());
        r.setTotalAmount(price.totalAmount());
        r.setUpdatedAt(LocalDateTime.now());
        reservations.save(r);

        eventService.log("RESERVATION", id, "UPDATED", details.actor(), changes,LocalDateTime.now());

        if (details.sendConfirmation()) {
            notificationService.send(r.getGuest().getEmail(), "Reservation updated", changes);
        }
        return r;
    }

    private String describeChanges(Reservation r, Room newRoom, ReservationRequest details, PriceBreakdown price) {
        return "room=" + r.getRoom().getNumber() + "->" + newRoom.getNumber()
                + ", dates=" + r.getCheckInDate() + "/" + r.getCheckOutDate()
                + "->" + details.checkIn() + "/" + details.checkOut()
                + ", total=" + r.getTotalAmount() + "->" + price.totalAmount();
    }

    private PriceRequest toPriceRequest(ReservationRequest details, boolean vip) {
        return new PriceRequest(
                details.checkIn(), details.checkOut(),
                details.adults(), details.children(),
                details.breakfast(), details.parking(), details.airportTransfer(),
                details.promoCode(), vip);
    }

    public Reservation getReservation(Long id) {
        return reservations.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Reservation not found"));
    }


    private Room getAvailableRoom(ReservationRequest details, Long excludeReservationId) {
        Room room = rooms.findById(details.roomId())
                .orElseThrow(() -> new IllegalArgumentException("Room not found"));

        if (!room.isActive()) {
            throw new IllegalStateException("Inactive room cannot be reserved");
        }
        if (details.adults() + details.children() > room.getCapacity()) {
            throw new IllegalArgumentException("Guest count exceeds room capacity");
        }

        boolean hasOverlap = reservations.overlapping(details.roomId(), details.checkIn(), details.checkOut())
                .stream()
                .anyMatch(r -> excludeReservationId == null || !r.getId().equals(excludeReservationId));

        if (hasOverlap) {
            throw new IllegalStateException("Room is not available for these dates");
        }

        return room;
    }

    private Reservation buildReservation(ReservationRequest details, Guest guest, Room room, PriceBreakdown price) {
        LocalDateTime now = LocalDateTime.now();
        boolean hasDeposit = hasPositiveDeposit(details.deposit());

        Reservation r = new Reservation();
        r.setCode("RSV-" + now.format(DateTimeFormatter.ofPattern("yyMMddHHmmss")) + "-" + (reservations.count() + 1));
        r.setGuest(guest);
        r.setRoom(room);
        r.setCheckInDate(details.checkIn());
        r.setCheckOutDate(details.checkOut());
        r.setAdults(details.adults());
        r.setChildren(details.children());
        r.setBreakfast(details.breakfast());
        r.setParking(details.parking());
        r.setAirportTransfer(details.airportTransfer());
        r.setSpecialRequests(clean(details.specialRequests()));
        r.setSource(details.source());
        r.setRoomAmount(price.roomAmount());
        r.setExtrasAmount(price.extrasAmount());
        r.setDiscountAmount(price.discountAmount());
        r.setTotalAmount(price.totalAmount());
        r.setPaidAmount(BigDecimal.ZERO);
        r.setPaymentStatus(PaymentStatus.UNPAID);
        r.setStatus(hasDeposit ? ReservationStatus.CONFIRMED : ReservationStatus.PENDING);
        r.setCreatedAt(now);
        r.setUpdatedAt(now);
        return r;
    }

    private void handlePostCreation(Reservation r, ReservationRequest details) {
        if (hasPositiveDeposit(details.deposit())) {
            paymentService.recordPayment(r, details.deposit(), details.paymentMethod(),
                    "DEPOSIT-" + r.getCode(), details.actor());
        }

        eventService.log("RESERVATION", r.getId(), "CREATED", details.actor(),
                "room=" + r.getRoom().getNumber() + ", total=" + r.getTotalAmount(), LocalDateTime.now());

        if (details.sendConfirmation()) {
            notificationService.send(
                    r.getGuest().getEmail(),
                    "Reservation " + r.getCode(),
                    "Stay " + details.checkIn() + " to " + details.checkOut() + ", total EUR " + r.getTotalAmount()
            );
        }
    }

    public BigDecimal quoteReservation(Long roomId, PriceRequest request) {
        if (roomId == null)
            throw new IllegalArgumentException("Room is required");

        if (request.checkIn() == null || request.checkOut() == null || !request.checkOut().isAfter(request.checkIn()))
            throw new IllegalArgumentException("Check-out must be after check-in");

        Room room = rooms.findById(roomId).orElseThrow(() -> new IllegalArgumentException("Room not found"));

        if (request.adults() < 1 || request.adults() + request.children() > room.getCapacity())
            throw new IllegalArgumentException("Guest count exceeds room capacity");

        return pricingService.calculatePrice(room, request).totalAmount();
    }

    private boolean hasPositiveDeposit(BigDecimal deposit) {
        return deposit != null && deposit.compareTo(BigDecimal.ZERO) > 0;
    }

    private String clean(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }


}
