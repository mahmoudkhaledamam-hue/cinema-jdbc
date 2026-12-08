package com.cinema.dao;

import com.cinema.db.DBConnection;
import com.cinema.model.Seat;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class SeatDAO {

    public List<Seat> findAvailable(int showtimeId) throws SQLException {
        String sql = "SELECT seat_id, row_label, seat_number, seat_type, price "
                   + "FROM v_available_seats WHERE showtime_id = ? ORDER BY row_label, seat_number";
        List<Seat> list = new ArrayList<>();
        try (Connection c = DBConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, showtimeId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(new Seat(
                            rs.getInt("seat_id"),
                            rs.getString("row_label"),
                            rs.getInt("seat_number"),
                            rs.getString("seat_type"),
                            rs.getBigDecimal("price")));
                }
            }
        }
        return list;
    }
}
