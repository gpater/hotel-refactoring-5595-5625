/*package gr.uoi.cse.hotel.service;


///////////////////
https://claude.ai/share/430cb38d-bc41-44a2-b1d6-e8e5a381861d
///////////////////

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


public class ReservationManager {
    private final ReservationRepository reservations;
    private final GuestRepository guests;

    public ReservationManager(ReservationRepository reservationRepository, GuestRepository guestRepository){
        reservations = reservationRepository;
        guests = guestRepository;
    }

    public List<Reservation> searchReservations(String query, String status, LocalDate from, LocalDate to,
                                                String source, boolean unpaidOnly) {

        List<Reservation> result = new ArrayList<>(reservations.findAllByOrderByCheckInDateDesc());

        if (query != null && !query.isBlank()) {
            String q = query.trim().toLowerCase();
            result = result.stream()
                    .filter(x -> matchesQuery(x,q)).toList();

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

    private boolean matchesQuery(Reservation reservation , String query){
        return reservation.getCode().toLowerCase().contains(query)
                || reservation.getGuest().getFullName().toLowerCase().contains(query)
                || reservation.getGuest().getEmail().toLowerCase().contains(query)
                || reservation.getRoom().getNumber().toLowerCase().contains(query);
    }

    private void validateReservationInput(Long roomId, LocalDate checkIn, LocalDate checkOut,
                                         int adults, int children, String specialRequests, String source){

        List<String> errors = new ArrayList<>();


        if (roomId == null)
            errors.add("Room is required");
        if (checkIn == null)
            errors.add("Check-in date is required");
        if (checkOut == null)
            errors.add("Check-out date is required");

        if (checkIn != null && checkOut != null && !checkOut.isAfter(checkIn))
            errors.add("Check-out must be after check-in");

        if (checkIn != null && checkIn.isBefore(LocalDate.now()))
            errors.add("Check-in cannot be in the past");

        if (adults < 1)
            errors.add("At least one adult is required");
        if (children < 0)
            errors.add("Children cannot be negative");

        if (specialRequests != null && specialRequests.length() > 1000)
            errors.add("Special requests must not exceed 1000 characters");

        if (source == null || !List.of("DIRECT", "PHONE", "BOOKING_SITE", "AGENCY").contains(source))
            errors.add("A valid source is required");

        if (!errors.isEmpty())
            throw new IllegalArgumentException(String.join("; ", errors));
    }

    public Reservation createReservation(Long guestId, Long roomId, LocalDate checkIn, LocalDate checkOut, int adults,
                                         int children, boolean breakfast, boolean parking, boolean airportTransfer, String specialRequests,
                                         String source, String promoCode, BigDecimal deposit, String paymentMethod, String actor,
                                         boolean sendConfirmation) {

        List<String> errors = new ArrayList<>();

        if (guestId == null)
            errors.add("Guest is required");

        validateReservationInput(roomId, checkIn, checkOut, adults, children, specialRequests, source);


        Guest guest = guests.findById(guestId).orElseThrow(() -> new IllegalArgumentException("Guest not found"));
        Room room = rooms.findById(roomId).orElseThrow(() -> new IllegalArgumentException("Room not found"));

        if (!room.isActive())
            throw new IllegalStateException("Inactive room cannot be reserved");
        if (adults + children > room.getCapacity())
            throw new IllegalArgumentException("Guest count exceeds room capacity");

        if (!reservations.overlapping(roomId, checkIn, checkOut).isEmpty())
            throw new IllegalStateException("Room is not available for these dates");

        long nights = Duration.between(checkIn.atStartOfDay(), checkOut.atStartOfDay()).toDays();
        BigDecimal roomAmount = BigDecimal.ZERO;

        for (int i = 0; i < nights; i++) {
            LocalDate day = checkIn.plusDays(i);
            BigDecimal rate = room.getBasePrice();
            int month = day.getMonthValue();
            if (month == 7 || month == 8)
                rate = rate.multiply(new BigDecimal("1.40"));
            else if (month == 6 || month == 9)
                rate = rate.multiply(new BigDecimal("1.20"));
            if (day.getDayOfWeek() == DayOfWeek.FRIDAY || day.getDayOfWeek() == DayOfWeek.SATURDAY)
                rate = rate.multiply(new BigDecimal("1.15"));
            roomAmount = roomAmount.add(rate);

        }

        BigDecimal extras = BigDecimal.ZERO;
        if (breakfast)
            extras = extras.add(new BigDecimal(12 * (adults + children) * nights));
        if (parking)
            extras = extras.add(new BigDecimal(8 * nights));
        if (airportTransfer)
            extras = extras.add(new BigDecimal("45"));

        BigDecimal subtotal = roomAmount.add(extras);
        BigDecimal discount = BigDecimal.ZERO;
        if (guest.isVip())
            discount = discount.add(subtotal.multiply(new BigDecimal("0.10")));
        if ("SUMMER10".equalsIgnoreCase(promoCode))
            discount = discount.add(roomAmount.multiply(new BigDecimal("0.10")));
        if (nights >= 7)
            discount = discount.add(roomAmount.multiply(new BigDecimal("0.07")));
        BigDecimal total = subtotal.subtract(discount).setScale(2, RoundingMode.HALF_UP);

        LocalDateTime now = LocalDateTime.now();
        Reservation r = new Reservation();
        r.setCode("RSV-" + now.format(DateTimeFormatter.ofPattern("yyMMddHHmmss")) + "-" + (reservations.count() + 1));
        r.setGuest(guest);
        r.setRoom(room);
        r.setCheckInDate(checkIn);
        r.setCheckOutDate(checkOut);
        r.setAdults(adults);
        r.setChildren(children);
        r.setBreakfast(breakfast);
        r.setParking(parking);
        r.setAirportTransfer(airportTransfer);
        r.setSpecialRequests(clean(specialRequests));
        r.setSource(source);
        r.setRoomAmount(roomAmount.setScale(2, RoundingMode.HALF_UP));
        r.setExtrasAmount(extras);
        r.setDiscountAmount(discount.setScale(2, RoundingMode.HALF_UP));
        r.setTotalAmount(total);
        r.setPaidAmount(BigDecimal.ZERO);
        r.setPaymentStatus(PaymentStatus.UNPAID);
        r.setStatus(deposit != null && deposit.compareTo(BigDecimal.ZERO) > 0 ? ReservationStatus.CONFIRMED
                : ReservationStatus.PENDING);
        r.setCreatedAt(now);
        r.setUpdatedAt(now);
        r = reservations.save(r);

        if (deposit != null && deposit.compareTo(BigDecimal.ZERO) > 0)
            recordPaymentInternal(r, deposit, paymentMethod, "DEPOSIT-" + r.getCode(), actor);

        events.save(new HotelEvent("RESERVATION", r.getId(), "CREATED", actor,
                "room=" + room.getNumber() + ", total=" + total, now));

        if (sendConfirmation)
            outbox.add("TO=" + guest.getEmail() + "|SUBJECT=Reservation " + r.getCode() + "|BODY=Stay " + checkIn
                    + " to " + checkOut + ", total EUR " + total);

        return r;

    }

}
*/