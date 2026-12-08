package com.cinema.dao;

import com.cinema.db.DBConnection;
import com.cinema.model.Movie;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** CRUD operations on the movies table. */
public class MovieDAO {

    public int add(Movie m) throws SQLException {
        String sql = "INSERT INTO movies (title, description, duration_minutes, age_rating, release_date) "
                   + "VALUES (?, ?, ?, ?, ?)";
        try (Connection c = DBConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, m.title());
            ps.setString(2, m.description());
            ps.setInt(3, m.durationMinutes());
            ps.setString(4, m.ageRating());
            ps.setObject(5, m.releaseDate());          // LocalDate (or null)
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                return keys.getInt(1);
            }
        }
    }

    public List<Movie> findAll() throws SQLException {
        return query("SELECT * FROM movies ORDER BY title", null);
    }

    public List<Movie> searchByTitle(String text) throws SQLException {
        return query("SELECT * FROM movies WHERE title LIKE ? ORDER BY title", "%" + text + "%");
    }

    public Optional<Movie> findById(int id) throws SQLException {
        String sql = "SELECT * FROM movies WHERE id = ?";
        try (Connection c = DBConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        }
    }

    public boolean update(Movie m) throws SQLException {
        String sql = "UPDATE movies SET title = ?, description = ?, duration_minutes = ?, "
                   + "age_rating = ?, release_date = ? WHERE id = ?";
        try (Connection c = DBConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, m.title());
            ps.setString(2, m.description());
            ps.setInt(3, m.durationMinutes());
            ps.setString(4, m.ageRating());
            ps.setObject(5, m.releaseDate());
            ps.setInt(6, m.id());
            return ps.executeUpdate() == 1;
        }
    }

    /** Fails with SQLException if the movie still has showtimes (foreign key). */
    public boolean delete(int id) throws SQLException {
        String sql = "DELETE FROM movies WHERE id = ?";
        try (Connection c = DBConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, id);
            return ps.executeUpdate() == 1;
        }
    }

    // ---------- helpers ----------

    private List<Movie> query(String sql, String param) throws SQLException {
        List<Movie> list = new ArrayList<>();
        try (Connection c = DBConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            if (param != null) {
                ps.setString(1, param);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(map(rs));
                }
            }
        }
        return list;
    }

    private Movie map(ResultSet rs) throws SQLException {
        Date d = rs.getDate("release_date");
        return new Movie(
                rs.getInt("id"),
                rs.getString("title"),
                rs.getString("description"),
                rs.getInt("duration_minutes"),
                rs.getString("age_rating"),
                d == null ? null : d.toLocalDate());
    }
}
