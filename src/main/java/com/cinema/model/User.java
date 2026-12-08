package com.cinema.model;

public record User(int id, String name, String email, String role) {
    public boolean isAdmin() {
        return "ADMIN".equals(role);
    }
}
