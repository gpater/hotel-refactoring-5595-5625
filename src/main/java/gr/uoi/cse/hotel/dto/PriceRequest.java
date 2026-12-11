package gr.uoi.cse.hotel.dto;

import java.time.LocalDate;

public record PriceRequest(
        LocalDate checkIn,
        LocalDate checkOut,
        int adults,
        int children,
        boolean breakfast,
        boolean parking,
        boolean airportTransfer,
        String promoCode,
        boolean vip
) {}