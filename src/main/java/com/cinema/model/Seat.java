package com.cinema.model;

import java.math.BigDecimal;

public record Seat(int id, String row, int number, String type, BigDecimal price) {
}
