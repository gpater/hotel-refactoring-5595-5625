package gr.uoi.cse.hotel.dto;

public record GuestInfo(
        String firstName,
        String lastName,
        String email,
        String phone,
        String country,
        String documentNumber,
        boolean vip
) {}
