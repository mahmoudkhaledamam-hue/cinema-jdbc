package com.cinema.dao;

import com.cinema.db.DBConnection;
import com.cinema.model.Showtime;

import java.math.BigDecimal;
import java.sql.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public class ShowtimeDAO {

    public List<Showtime> findAll() throws SQLException {
        String sql = "SELECT showtime_id, title, hall, start_time, end_time, base_price "
                   + "FROM v_showtime_details ORDER BY start_time";
        List<Showtime> list = new ArrayList<>();
        try (Connection c = DBConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(new Showtime(
                        rs.getInt("showtime_id"),
                        rs.getString("title"),
                        rs.getString("hall"),
                        rs.getObject("start_time", LocalDateTime.class),
                        rs.getObject("end_time", LocalDateTime.class),
                        rs.getBigDecimal("base_price")));
            }
        }
        return list;
    }

    /** The database trigger rejects a showtime that overlaps another one in the same hall. */
    public int add(int movieId, int hallId, LocalDateTime start, LocalDateTime end, BigDecimal price)
            throws SQLException {
        String sql = "INSERT INTO showtimes (movie_id, hall_id, start_time, end_time, base_price) "
                   + "VALUES (?, ?, ?, ?, ?)";
        try (Connection c = DBConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, movieId);
            ps.setInt(2, hallId);
            ps.setObject(3, start);
            ps.setObject(4, end);
            ps.setBigDecimal(5, price);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                return keys.getInt(1);
            }
        }
    }
}
