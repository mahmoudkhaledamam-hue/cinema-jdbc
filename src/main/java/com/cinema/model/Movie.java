package com.cinema.model;

import java.time.LocalDate;

public record Movie(int id, String title, String description,
                    int durationMinutes, String ageRating, LocalDate releaseDate) {
}
