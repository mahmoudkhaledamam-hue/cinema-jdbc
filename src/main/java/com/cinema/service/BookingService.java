package com.cinema.service;

import com.cinema.db.DBConnection;
import com.cinema.model.TicketInfo;

import java.math.BigDecimal;
import java.sql.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Booking logic. Every operation here is ONE transaction:
 * either everything succeeds (commit) or nothing is saved (rollback).
 */
public class BookingService {

    private static final String INSERT_BOOKING =
            "INSERT INTO bookings (user_id, status, expires_at) "
          + "VALUES (?, 'PENDING', DATE_ADD(NOW(), INTERVAL 10 MINUTE))";

    // The price is calculated by the database: base_price * seat type multiplier.
    // If the seat doesn't belong to the showtime's hall, the SELECT returns no rows, so 0 rows are inserted.
    private static final String INSERT_TICKET =
            "INSERT INTO tickets (booking_id, showtime_id, hall_id, seat_id, price) "
          + "SELECT ?, sh.id, sh.hall_id, se.id, ROUND(sh.base_price * st.price_multiplier, 2) "
          + "FROM showtimes sh "
          + "JOIN seats se      ON se.hall_id = sh.hall_id "
          + "JOIN seat_types st ON st.id = se.seat_type_id "
          + "WHERE sh.id = ? AND se.id = ?";

    /** Books the seats, "pays" for them and confirms the booking. Returns the booking id. */
    public int bookSeats(int userId, int showtimeId, List<Integer> seatIds)
            throws SQLException, BookingException {

        Set<Integer> uniqueSeats = new LinkedHashSet<>(seatIds);
        if (uniqueSeats.isEmpty()) {
            throw new BookingException("Choose at least one seat.");
        }

        try (Connection conn = DBConnection.getConnection()) {
            conn.setAutoCommit(false);                       // start the transaction
            try {
                int bookingId = insertBooking(conn, userId);

                for (int seatId : uniqueSeats) {
                    insertTicket(conn, bookingId, showtimeId, seatId);
                }

                BigDecimal total = sumTickets(conn, bookingId);
                insertPayment(conn, bookingId, total);
                confirmBooking(conn, bookingId);

                conn.commit();                               // everything succeeded
                return bookingId;
            } catch (SQLException | BookingException e) {
                conn.rollback();                             // something failed: undo everything
                throw e;
            }
        }
    }

    /** Cancels a booking of this user: frees the seats and refunds the payment. */
    public void cancelBooking(int userId, int bookingId) throws SQLException, BookingException {
        try (Connection conn = DBConnection.getConnection()) {
            conn.setAutoCommit(false);
            try {
                String cancel = "UPDATE bookings SET status = 'CANCELLED', expires_at = NULL "
                              + "WHERE id = ? AND user_id = ? AND status IN ('PENDING', 'CONFIRMED')";
                try (PreparedStatement ps = conn.prepareStatement(cancel)) {
                    ps.setInt(1, bookingId);
                    ps.setInt(2, userId);
                    if (ps.executeUpdate() == 0) {
                        throw new BookingException("No active booking with this id for you.");
                    }
                }
                try (PreparedStatement ps = conn.prepareStatement("DELETE FROM tickets WHERE booking_id = ?")) {
                    ps.setInt(1, bookingId);
                    ps.executeUpdate();
                }
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE payments SET status = 'REFUNDED' WHERE booking_id = ? AND status = 'PAID'")) {
                    ps.setInt(1, bookingId);
                    ps.executeUpdate();
                }
                conn.commit();
            } catch (SQLException | BookingException e) {
                conn.rollback();
                throw e;
            }
        }
    }

    /** Active tickets of a user (cancelled bookings have no tickets left). */
    public List<TicketInfo> findTicketsByUser(int userId) throws SQLException {
        String sql = "SELECT b.id AS booking_id, b.status, m.title, s.start_time, "
                   + "       CONCAT(se.row_label, se.seat_number) AS seat, t.price "
                   + "FROM bookings b "
                   + "JOIN tickets t   ON t.booking_id = b.id "
                   + "JOIN showtimes s ON s.id = t.showtime_id "
                   + "JOIN movies m    ON m.id = s.movie_id "
                   + "JOIN seats se    ON se.id = t.seat_id "
                   + "WHERE b.user_id = ? "
                   + "ORDER BY s.start_time, b.id, se.row_label, se.seat_number";
        List<TicketInfo> list = new ArrayList<>();
        try (Connection c = DBConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(new TicketInfo(
                            rs.getInt("booking_id"),
                            rs.getString("status"),
                            rs.getString("title"),
                            rs.getObject("start_time", LocalDateTime.class),
                            rs.getString("seat"),
                            rs.getBigDecimal("price")));
                }
            }
        }
        return list;
    }

    // ---------- steps of the transaction ----------

    private int insertBooking(Connection conn, int userId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(INSERT_BOOKING, Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, userId);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                return keys.getInt(1);
            }
        }
    }

    private void insertTicket(Connection conn, int bookingId, int showtimeId, int seatId)
            throws SQLException, BookingException {
        try (PreparedStatement ps = conn.prepareStatement(INSERT_TICKET)) {
            ps.setInt(1, bookingId);
            ps.setInt(2, showtimeId);
            ps.setInt(3, seatId);
            if (ps.executeUpdate() != 1) {
                throw new BookingException("Seat " + seatId + " does not exist in this showtime's hall.");
            }
        } catch (SQLIntegrityConstraintViolationException e) {
            // UNIQUE (showtime_id, seat_id): someone else already has this seat
            throw new BookingException("Seat " + seatId + " is already booked.");
        }
    }

    private BigDecimal sumTickets(Connection conn, int bookingId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT SUM(price) FROM tickets WHERE booking_id = ?")) {
            ps.setInt(1, bookingId);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getBigDecimal(1);
            }
        }
    }

    private void insertPayment(Connection conn, int bookingId, BigDecimal amount) throws SQLException {
        String sql = "INSERT INTO payments (booking_id, amount, method, status, paid_at) "
                   + "VALUES (?, ?, 'CARD', 'PAID', NOW())";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, bookingId);
            ps.setBigDecimal(2, amount);
            ps.executeUpdate();
        }
    }

    private void confirmBooking(Connection conn, int bookingId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE bookings SET status = 'CONFIRMED', expires_at = NULL WHERE id = ?")) {
            ps.setInt(1, bookingId);
            ps.executeUpdate();
        }
    }
}
