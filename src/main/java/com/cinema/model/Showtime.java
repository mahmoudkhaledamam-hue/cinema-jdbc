package com.cinema.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record Showtime(int id, String movieTitle, String hall,
                       LocalDateTime startTime, LocalDateTime endTime, BigDecimal basePrice) {
}
