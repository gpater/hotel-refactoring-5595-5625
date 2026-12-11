package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.model.Payment;
import gr.uoi.cse.hotel.model.PaymentStatus;
import gr.uoi.cse.hotel.model.Reservation;
import gr.uoi.cse.hotel.model.ReservationStatus;
import gr.uoi.cse.hotel.repository.PaymentRepository;
import gr.uoi.cse.hotel.repository.ReservationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

@Service
@Transactional
public class PaymentService {

    private static final Set<String> VALID_PAYMENT_METHODS = Set.of("CASH", "CARD", "BANK_TRANSFER");

    private final PaymentRepository payments;
    private final ReservationRepository reservations;
    private final EventService eventService;
    private final NotificationService notificationService;

    public PaymentService(PaymentRepository payments,
                          ReservationRepository reservations,
                          EventService eventService,
                          NotificationService notificationService) {
        this.payments = payments;
        this.reservations = reservations;
        this.eventService = eventService;
        this.notificationService = notificationService;
    }

    public Payment recordPayment(Long reservationId, BigDecimal amount, String method, String reference,
                                 String actor, boolean sendReceipt) {
        Reservation r = reservations.findById(reservationId)
                .orElseThrow(() -> new IllegalArgumentException("Reservation not found"));
        Payment p = recordPayment(r, amount, method, reference, actor);
        if (sendReceipt) {
            notificationService.send(r.getGuest().getEmail(), "Payment receipt",
                    "Received EUR " + amount + " for " + r.getCode());
        }
        return p;
    }

    public Payment recordPayment(Reservation r, BigDecimal amount, String method, String reference,
                                 String actor) {
        validatePayment(amount, method, reference);

        Payment p = payments.save(new Payment(r, amount, method, reference.trim(), LocalDateTime.now(), false));
        r.setPaidAmount(r.getPaidAmount().add(amount));
        r.setPaymentStatus(r.getPaidAmount().compareTo(r.getTotalAmount()) >= 0 ? PaymentStatus.PAID
                : PaymentStatus.PARTIALLY_PAID);
        if (r.getStatus() == ReservationStatus.PENDING)
            r.setStatus(ReservationStatus.CONFIRMED);
        reservations.save(r);

        eventService.log("PAYMENT", p.getId(), "RECEIVED", actor,
                "reservation=" + r.getCode() + ", amount=" + amount,LocalDateTime.now());
        return p;
    }

    public void refund(Reservation r, BigDecimal amount) {
        payments.save(new Payment(r, amount.negate(), "REFUND", "CANCEL-" + r.getCode(),
                LocalDateTime.now(), true));
        r.setPaidAmount(r.getPaidAmount().subtract(amount));
        r.setPaymentStatus(PaymentStatus.REFUNDED);
    }

    public List<Payment> getPayments(Long reservationId) {
        return payments.findByReservationIdOrderByPaidAt(reservationId);
    }

    private void validatePayment(BigDecimal amount, String method, String reference) {
        if (amount == null || amount.signum() <= 0)
            throw new IllegalArgumentException("Payment amount must be positive");
        if (method == null || !VALID_PAYMENT_METHODS.contains(method))
            throw new IllegalArgumentException("Invalid payment method");
        if (reference == null || reference.isBlank())
            throw new IllegalArgumentException("Payment reference is required");
    }
}