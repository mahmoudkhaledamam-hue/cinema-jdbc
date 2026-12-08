# Cinema Booking System (Java + JDBC + MySQL)

A console application that connects Java to a MySQL database using plain JDBC.
It manages movies, showtimes, seats and bookings, and books tickets inside a single database transaction.

## What it shows
- Relational design: users, cinemas, halls, seat types, seats, movies, genres, showtimes, bookings, tickets, payments
- `PreparedStatement` everywhere (no SQL injection)
- DAO pattern (`MovieDAO`, `ShowtimeDAO`, `SeatDAO`, `UserDAO`)
- A transaction with commit / rollback (`BookingService`)
- Database rules that protect the data: UNIQUE seat per showtime, composite foreign keys (seat must belong to the showtime's hall), trigger against overlapping showtimes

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

## Next step
Rebuild the same project with Spring Boot and Spring Data JPA, and compare how much code disappears.
