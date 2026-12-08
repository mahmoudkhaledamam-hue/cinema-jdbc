package com.cinema.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record TicketInfo(int bookingId, String bookingStatus, String movieTitle,
                         LocalDateTime startTime, String seat, BigDecimal price) {
}
