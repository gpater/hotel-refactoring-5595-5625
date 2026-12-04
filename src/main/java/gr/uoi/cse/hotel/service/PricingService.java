package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.dto.PriceBreakdown;
import gr.uoi.cse.hotel.model.Room;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;

@Service
public class PricingService {

    private static final BigDecimal PEAK_SEASON_MULTIPLIER = new BigDecimal("1.40");
    private static final BigDecimal SHOULDER_SEASON_MULTIPLIER = new BigDecimal("1.20");
    private static final BigDecimal WEEKEND_MULTIPLIER = new BigDecimal("1.15");

    private static final int BREAKFAST_PRICE_PER_PERSON = 12;
    private static final int PARKING_PRICE_PER_NIGHT = 8;
    private static final BigDecimal AIRPORT_TRANSFER_PRICE = new BigDecimal("45");

    private static final BigDecimal VIP_DISCOUNT_RATE = new BigDecimal("0.10");
    private static final BigDecimal PROMO_DISCOUNT_RATE = new BigDecimal("0.10");
    private static final BigDecimal LONG_STAY_DISCOUNT_RATE = new BigDecimal("0.07");
    private static final int LONG_STAY_MIN_NIGHTS = 7;
    private static final String SUMMER_PROMO_CODE = "SUMMER10";

    public PriceBreakdown calculatePrice(Room room, LocalDate checkIn, LocalDate checkOut,
                                         int adults, int children, boolean breakfast,
                                         boolean parking, boolean airportTransfer,
                                         String promoCode, boolean vip) {
        long nights = Duration.between(checkIn.atStartOfDay(), checkOut.atStartOfDay()).toDays();

        BigDecimal roomAmount = calculateRoomAmount(room.getBasePrice(), checkIn, nights);
        BigDecimal extras = calculateExtras(adults + children, nights, breakfast, parking, airportTransfer);
        BigDecimal subtotal = roomAmount.add(extras);
        BigDecimal discount = calculateDiscount(roomAmount, subtotal, nights, promoCode, vip);
        BigDecimal total = subtotal.subtract(discount).setScale(2, RoundingMode.HALF_UP);

        return new PriceBreakdown(
                roomAmount.setScale(2, RoundingMode.HALF_UP),
                extras,
                discount.setScale(2, RoundingMode.HALF_UP),
                total
        );
    }

    private BigDecimal calculateRoomAmount(BigDecimal basePrice, LocalDate checkIn, long nights) {
        BigDecimal total = BigDecimal.ZERO;
        for (int i = 0; i < nights; i++) {
            total = total.add(calculateNightlyRate(basePrice, checkIn.plusDays(i)));
        }
        return total;
    }

    private BigDecimal calculateNightlyRate(BigDecimal basePrice, LocalDate day) {
        BigDecimal rate = basePrice;
        int month = day.getMonthValue();

        if (month == 7 || month == 8) {
            rate = rate.multiply(PEAK_SEASON_MULTIPLIER);
        } else if (month == 6 || month == 9) {
            rate = rate.multiply(SHOULDER_SEASON_MULTIPLIER);
        }

        if (day.getDayOfWeek() == DayOfWeek.FRIDAY || day.getDayOfWeek() == DayOfWeek.SATURDAY) {
            rate = rate.multiply(WEEKEND_MULTIPLIER);
        }

        return rate;
    }

    private BigDecimal calculateExtras(int totalGuests, long nights,
                                       boolean breakfast, boolean parking, boolean airportTransfer) {
        BigDecimal extras = BigDecimal.ZERO;
        if (breakfast) {
            extras = extras.add(BigDecimal.valueOf((long) BREAKFAST_PRICE_PER_PERSON * totalGuests * nights));
        }
        if (parking) {
            extras = extras.add(BigDecimal.valueOf((long) PARKING_PRICE_PER_NIGHT * nights));
        }
        if (airportTransfer) {
            extras = extras.add(AIRPORT_TRANSFER_PRICE);
        }
        return extras;
    }

    private BigDecimal calculateDiscount(BigDecimal roomAmount, BigDecimal subtotal,
                                         long nights, String promoCode, boolean vip) {
        BigDecimal discount = BigDecimal.ZERO;
        if (vip) {
            discount = discount.add(subtotal.multiply(VIP_DISCOUNT_RATE));
        }
        if (SUMMER_PROMO_CODE.equalsIgnoreCase(promoCode)) {
            discount = discount.add(roomAmount.multiply(PROMO_DISCOUNT_RATE));
        }
        if (nights >= LONG_STAY_MIN_NIGHTS) {
            discount = discount.add(roomAmount.multiply(LONG_STAY_DISCOUNT_RATE));
        }
        return discount;
    }
}