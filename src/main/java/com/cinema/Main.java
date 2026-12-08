package com.cinema;

import com.cinema.dao.*;
import com.cinema.db.DBConnection;
import com.cinema.model.*;
import com.cinema.service.BookingException;
import com.cinema.service.BookingService;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Scanner;

/** Console menu for the cinema booking system. */
public class Main {

    private static final Scanner in = new Scanner(System.in);
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private static final MovieDAO movieDAO = new MovieDAO();
    private static final ShowtimeDAO showtimeDAO = new ShowtimeDAO();
    private static final SeatDAO seatDAO = new SeatDAO();
    private static final UserDAO userDAO = new UserDAO();
    private static final BookingService bookingService = new BookingService();

    public static void main(String[] args) {
        try (Connection c = DBConnection.getConnection()) {
            System.out.println("Connected to the database.");
        } catch (SQLException e) {
            System.out.println("Cannot connect to the database: " + e.getMessage());
            return;
        }

        User user = login();
        if (user == null) {
            return;
        }
        System.out.println("Welcome, " + user.name() + " (" + user.role() + ")");

        boolean running = true;
        while (running) {
            printMenu(user);
            int choice = readInt("Choose: ");
            try {
                switch (choice) {
                    case 1 -> listMovies();
                    case 2 -> searchMovies();
                    case 3 -> listShowtimes();
                    case 4 -> showAvailableSeats();
                    case 5 -> bookSeats(user);
                    case 6 -> myTickets(user);
                    case 7 -> cancelBooking(user);
                    case 8 -> { if (requireAdmin(user)) addMovie(); }
                    case 9 -> { if (requireAdmin(user)) addShowtime(); }
                    case 10 -> { if (requireAdmin(user)) deleteMovie(); }
                    case 0 -> running = false;
                    default -> System.out.println("Invalid choice.");
                }
            } catch (BookingException e) {
                System.out.println("Not done: " + e.getMessage());
            } catch (SQLException e) {
                System.out.println("Database error: " + e.getMessage());
            } catch (DateTimeParseException e) {
                System.out.println("Wrong date format. Use yyyy-MM-dd or yyyy-MM-dd HH:mm.");
            }
        }
        System.out.println("Bye!");
    }

    // ---------------- menu ----------------

    private static void printMenu(User user) {
        System.out.println();
        System.out.println("===== Cinema =====");
        System.out.println("1) List movies");
        System.out.println("2) Search movies");
        System.out.println("3) List showtimes");
        System.out.println("4) Available seats of a showtime");
        System.out.println("5) Book seats");
        System.out.println("6) My tickets");
        System.out.println("7) Cancel a booking");
        if (user.isAdmin()) {
            System.out.println("--- admin ---");
            System.out.println("8) Add movie");
            System.out.println("9) Add showtime");
            System.out.println("10) Delete movie");
        }
        System.out.println("0) Exit");
    }

    private static User login() {
        try {
            String email = readLine("Your email: ");
            Optional<User> existing = userDAO.findByEmail(email);
            if (existing.isPresent()) {
                return existing.get();
            }
            System.out.println("New user. Creating an account.");
            String name = readLine("Your name: ");
            return userDAO.register(name, email);
        } catch (SQLException e) {
            System.out.println("Database error: " + e.getMessage());
            return null;
        }
    }

    private static boolean requireAdmin(User user) {
        if (!user.isAdmin()) {
            System.out.println("Admins only.");
            return false;
        }
        return true;
    }

    // ---------------- customer actions ----------------

    private static void listMovies() throws SQLException {
        printMovies(movieDAO.findAll());
    }

    private static void searchMovies() throws SQLException {
        printMovies(movieDAO.searchByTitle(readLine("Title contains: ")));
    }

    private static void printMovies(List<Movie> movies) {
        if (movies.isEmpty()) {
            System.out.println("No movies found.");
            return;
        }
        for (Movie m : movies) {
            System.out.printf("[%d] %s (%d min, %s)%n", m.id(), m.title(), m.durationMinutes(),
                    m.ageRating() == null ? "-" : m.ageRating());
        }
    }

    private static void listShowtimes() throws SQLException {
        List<Showtime> list = showtimeDAO.findAll();
        if (list.isEmpty()) {
            System.out.println("No showtimes.");
        }
        for (Showtime s : list) {
            System.out.printf("[%d] %s | %s | %s | base price %s%n",
                    s.id(), s.movieTitle(), s.hall(), s.startTime().format(DATE_TIME), s.basePrice());
        }
    }

    private static void showAvailableSeats() throws SQLException {
        int showtimeId = readInt("Showtime id: ");
        printSeats(seatDAO.findAvailable(showtimeId));
    }

    private static void printSeats(List<Seat> seats) {
        if (seats.isEmpty()) {
            System.out.println("No available seats.");
            return;
        }
        for (Seat s : seats) {
            System.out.printf("seat id %d -> %s%d (%s) price %s%n",
                    s.id(), s.row(), s.number(), s.type(), s.price());
        }
    }

    private static void bookSeats(User user) throws SQLException, BookingException {
        listShowtimes();
        int showtimeId = readInt("Showtime id: ");
        List<Seat> available = seatDAO.findAvailable(showtimeId);
        printSeats(available);
        if (available.isEmpty()) {
            return;
        }
        List<Integer> seatIds = readIntList("Seat ids separated by comma (example 2,3): ");
        int bookingId = bookingService.bookSeats(user.id(), showtimeId, seatIds);
        System.out.println("Booking confirmed! Booking id = " + bookingId);
    }

    private static void myTickets(User user) throws SQLException {
        List<TicketInfo> tickets = bookingService.findTicketsByUser(user.id());
        if (tickets.isEmpty()) {
            System.out.println("You have no active tickets.");
        }
        for (TicketInfo t : tickets) {
            System.out.printf("Booking %d [%s] %s | %s | seat %s | %s%n",
                    t.bookingId(), t.bookingStatus(), t.movieTitle(),
                    t.startTime().format(DATE_TIME), t.seat(), t.price());
        }
    }

    private static void cancelBooking(User user) throws SQLException, BookingException {
        int bookingId = readInt("Booking id to cancel: ");
        bookingService.cancelBooking(user.id(), bookingId);
        System.out.println("Booking cancelled. Seats are free again and the payment is refunded.");
    }

    // ---------------- admin actions ----------------

    private static void addMovie() throws SQLException {
        String title = readLine("Title: ");
        String description = readLine("Description: ");
        int duration = readInt("Duration (minutes): ");
        String rating = readLine("Age rating (example PG-13): ");
        String date = readLine("Release date yyyy-MM-dd (empty to skip): ");
        LocalDate releaseDate = date.isEmpty() ? null : LocalDate.parse(date);

        int id = movieDAO.add(new Movie(0, title, description, duration, rating, releaseDate));
        System.out.println("Movie added with id " + id);
    }

    private static void addShowtime() throws SQLException {
        listMovies();
        int movieId = readInt("Movie id: ");
        int hallId = readInt("Hall id (1 or 2): ");
        LocalDateTime start = LocalDateTime.parse(readLine("Start (yyyy-MM-dd HH:mm): "), DATE_TIME);
        LocalDateTime end = LocalDateTime.parse(readLine("End   (yyyy-MM-dd HH:mm): "), DATE_TIME);
        BigDecimal price = new BigDecimal(readLine("Base price: "));

        int id = showtimeDAO.add(movieId, hallId, start, end, price);
        System.out.println("Showtime added with id " + id);
    }

    private static void deleteMovie() throws SQLException {
        int id = readInt("Movie id to delete: ");
        System.out.println(movieDAO.delete(id) ? "Deleted." : "No movie with this id.");
    }

    // ---------------- input helpers ----------------

    private static String readLine(String prompt) {
        System.out.print(prompt);
        return in.nextLine().trim();
    }

    private static int readInt(String prompt) {
        while (true) {
            String text = readLine(prompt);
            try {
                return Integer.parseInt(text);
            } catch (NumberFormatException e) {
                System.out.println("Please enter a number.");
            }
        }
    }

    private static List<Integer> readIntList(String prompt) {
        while (true) {
            String text = readLine(prompt);
            try {
                List<Integer> result = new ArrayList<>();
                for (String part : text.split(",")) {
                    result.add(Integer.parseInt(part.trim()));
                }
                return result;
            } catch (NumberFormatException e) {
                System.out.println("Please enter numbers separated by commas.");
            }
        }
    }
}
