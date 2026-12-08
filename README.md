# Cinema Booking System (Java + JDBC + MySQL)

A console application that connects Java to a MySQL database using plain JDBC.
It manages movies, showtimes, seats and bookings, and books tickets inside a single database transaction.

## What it shows
- Relational design: users, cinemas, halls, seat types, seats, movies, genres, showtimes, bookings, tickets, payments
- `PreparedStatement` everywhere (no SQL injection)
- DAO pattern (`MovieDAO`, `ShowtimeDAO`, `SeatDAO`, `UserDAO`)
- A transaction with commit / rollback (`BookingService`)
- Database rules that protect the data: UNIQUE seat per showtime, composite foreign keys (seat must belong to the showtime's hall), trigger against overlapping showtimes

## Demo

Console session (customer books two seats, then cancels):

```
Connected to the database.
Your email: sara@mail.com
Welcome, Sara (CUSTOMER)

===== Cinema =====
1) List movies
2) Search movies
3) List showtimes
4) Available seats of a showtime
5) Book seats
6) My tickets
7) Cancel a booking
0) Exit
Choose: 3
[1] Inception | Hall 1 | 2026-12-10 18:00 | base price 120.00
[2] The Dark Knight | Hall 1 | 2026-12-10 21:00 | base price 120.00
[3] Inception | Hall 2 | 2026-12-11 19:00 | base price 100.00

Choose: 5
Showtime id: 1
seat id 2 -> A2 (Standard) price 120.00
seat id 3 -> A3 (Standard) price 120.00
seat id 5 -> B2 (VIP) price 180.00
seat id 6 -> B3 (VIP) price 180.00
Seat ids separated by comma (example 2,3): 2,3
Booking confirmed! Booking id = 2

Choose: 6
Booking 2 [CONFIRMED] Inception | 2026-12-10 18:00 | seat A2 | 120.00
Booking 2 [CONFIRMED] Inception | 2026-12-10 18:00 | seat A3 | 120.00

Choose: 7
Booking id to cancel: 2
Booking cancelled. Seats are free again and the payment is refunded.
```

## Requirements
- Java 17+
- VS Code with the Extension Pack for Java (or any Java IDE)
- MySQL 8.0.16+

## Run (VS Code)
1. Install the **Extension Pack for Java** (VS Code will suggest it when you open the folder). It includes Maven support, so you don't need to install Maven separately.
2. Make sure you have **JDK 17 or newer** installed.
3. Create the database (this drops and recreates `cinema_db`): open `sql/cinema_db.sql` in MySQL Workbench and run it, or use
   ```
   mysql -u root -p < sql/cinema_db.sql
   ```
4. Open `src/main/resources/db.properties` and put your MySQL password (replace `CHANGE_ME`). This file is in `.gitignore`, so it is never uploaded to GitHub.
5. Wait until VS Code finishes loading the Java project (bottom bar), then press **F5** (or Run > Start Debugging) and choose **Run Cinema**.
   The menu appears in the **Terminal** panel; type your choices there.

## Run (terminal, if Maven is installed)
```
mvn compile exec:java
```

Sample users: `admin@cinema.com` (admin), `ahmed@mail.com`, `sara@mail.com`. A new email creates a new customer.

## Project structure
```
src/main/java/com/cinema
 ├── Main.java            console menu
 ├── db/DBConnection      opens connections
 ├── model/               Movie, Showtime, Seat, User, TicketInfo (records)
 ├── dao/                 MovieDAO, ShowtimeDAO, SeatDAO, UserDAO
 └── service/             BookingService (transactions), BookingException
sql/cinema_db.sql         schema, views, triggers, sample data
```

## Notes and limitations
- **Login is by email only, with no password.** This is a console demo: anyone who types `admin@cinema.com` gets admin rights. Real authentication (hashed passwords, Spring Security) is planned for the Spring Boot version.
- The payment is simulated: a booking is marked `PAID` and `CONFIRMED` immediately.
- Past showtimes are not blocked from booking yet.
- `password_hash` values in the sample data are fake placeholders.

## Next step
Rebuild the same project with Spring Boot and Spring Data JPA, and compare how much code disappears.