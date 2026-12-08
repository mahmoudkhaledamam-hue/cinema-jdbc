package com.cinema.dao;

import com.cinema.db.DBConnection;
import com.cinema.model.User;

import java.sql.*;
import java.util.Optional;

public class UserDAO {

    public Optional<User> findByEmail(String email) throws SQLException {
        String sql = "SELECT id, name, email, role FROM users WHERE email = ?";
        try (Connection c = DBConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, email);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(new User(rs.getInt("id"), rs.getString("name"),
                            rs.getString("email"), rs.getString("role")));
                }
                return Optional.empty();
            }
        }
    }

    /** Console demo only: no real password yet (real authentication comes later with Spring Security). */
    public User register(String name, String email) throws SQLException {
        String sql = "INSERT INTO users (name, email, password_hash) VALUES (?, ?, 'console-demo-no-password')";
        try (Connection c = DBConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, name);
            ps.setString(2, email);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                return new User(keys.getInt(1), name, email, "CUSTOMER");
            }
        }
    }
}
