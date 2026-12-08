-- =====================================================================
-- Cinema Booking System - full schema (MySQL 8.0.16+)
-- Run the whole file in MySQL Workbench or the mysql CLI.
-- WARNING: it drops and recreates the database cinema_db.
-- =====================================================================

DROP DATABASE IF EXISTS cinema_db;
CREATE DATABASE cinema_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE cinema_db;

-- =====================================================================
-- 1. USERS
-- =====================================================================
CREATE TABLE users (
    id            INT PRIMARY KEY AUTO_INCREMENT,
    name          VARCHAR(100) NOT NULL,
    email         VARCHAR(150) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,              -- never store plain passwords
    phone         VARCHAR(20),
    role          ENUM('CUSTOMER','ADMIN') NOT NULL DEFAULT 'CUSTOMER',
    created_at    TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- =====================================================================
-- 2. CINEMAS, HALLS, SEAT TYPES, SEATS
-- =====================================================================
CREATE TABLE cinemas (
    id      INT PRIMARY KEY AUTO_INCREMENT,
    name    VARCHAR(100) NOT NULL,
    city    VARCHAR(80)  NOT NULL,
    address VARCHAR(200)
);

CREATE TABLE halls (
    id        INT PRIMARY KEY AUTO_INCREMENT,
    cinema_id INT NOT NULL,
    name      VARCHAR(50) NOT NULL,
    FOREIGN KEY (cinema_id) REFERENCES cinemas(id),
    UNIQUE (cinema_id, name)                          -- hall names unique inside one cinema
);

-- Standard / VIP ... each type has a price multiplier
CREATE TABLE seat_types (
    id               INT PRIMARY KEY AUTO_INCREMENT,
    name             VARCHAR(30) NOT NULL UNIQUE,
    price_multiplier DECIMAL(3,2) NOT NULL DEFAULT 1.00 CHECK (price_multiplier > 0)
);

CREATE TABLE seats (
    id           INT PRIMARY KEY AUTO_INCREMENT,
    hall_id      INT NOT NULL,
    seat_type_id INT NOT NULL,
    row_label    CHAR(1) NOT NULL,
    seat_number  INT NOT NULL CHECK (seat_number > 0),
    FOREIGN KEY (hall_id)      REFERENCES halls(id),
    FOREIGN KEY (seat_type_id) REFERENCES seat_types(id),
    UNIQUE (hall_id, row_label, seat_number),         -- no duplicate seat in a hall
    UNIQUE KEY uq_seat_hall (id, hall_id)             -- needed by tickets' composite FK
);

-- =====================================================================
-- 3. GENRES, MOVIES (many-to-many through movie_genres)
-- =====================================================================
CREATE TABLE genres (
    id   INT PRIMARY KEY AUTO_INCREMENT,
    name VARCHAR(50) NOT NULL UNIQUE
);

CREATE TABLE movies (
    id               INT PRIMARY KEY AUTO_INCREMENT,
    title            VARCHAR(150) NOT NULL,
    description      TEXT,
    duration_minutes INT NOT NULL CHECK (duration_minutes > 0),
    age_rating       VARCHAR(10),                     -- e.g. PG, PG-13, R
    release_date     DATE
);
CREATE INDEX idx_movies_title ON movies(title);

CREATE TABLE movie_genres (
    movie_id INT NOT NULL,
    genre_id INT NOT NULL,
    PRIMARY KEY (movie_id, genre_id),
    FOREIGN KEY (movie_id) REFERENCES movies(id) ON DELETE CASCADE,
    FOREIGN KEY (genre_id) REFERENCES genres(id)
);

-- =====================================================================
-- 4. SHOWTIMES (a movie, in a hall, from start_time to end_time)
-- =====================================================================
CREATE TABLE showtimes (
    id         INT PRIMARY KEY AUTO_INCREMENT,
    movie_id   INT NOT NULL,
    hall_id    INT NOT NULL,
    start_time DATETIME NOT NULL,
    end_time   DATETIME NOT NULL,
    base_price DECIMAL(8,2) NOT NULL CHECK (base_price >= 0),
    FOREIGN KEY (movie_id) REFERENCES movies(id),
    FOREIGN KEY (hall_id)  REFERENCES halls(id),
    CHECK (end_time > start_time),
    UNIQUE (hall_id, start_time),
    UNIQUE KEY uq_showtime_hall (id, hall_id)         -- needed by tickets' composite FK
);
CREATE INDEX idx_showtimes_start_time ON showtimes(start_time);

-- =====================================================================
-- 5. BOOKINGS, TICKETS, PAYMENTS
-- =====================================================================
-- PENDING = seats are held until expires_at, waiting for payment
CREATE TABLE bookings (
    id         INT PRIMARY KEY AUTO_INCREMENT,
    user_id    INT NOT NULL,
    status     ENUM('PENDING','CONFIRMED','CANCELLED','EXPIRED') NOT NULL DEFAULT 'PENDING',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expires_at DATETIME NULL,                         -- only used while PENDING
    FOREIGN KEY (user_id) REFERENCES users(id)
);
CREATE INDEX idx_bookings_user   ON bookings(user_id);
CREATE INDEX idx_bookings_status ON bookings(status, expires_at);

-- One row = one seat in one showtime.
-- hall_id is stored here on purpose: the two composite foreign keys force the
-- seat and the showtime to belong to the SAME hall (no cross-hall booking).
-- price is the price paid at booking time (later price changes don't affect it).
CREATE TABLE tickets (
    id          INT PRIMARY KEY AUTO_INCREMENT,
    booking_id  INT NOT NULL,
    showtime_id INT NOT NULL,
    hall_id     INT NOT NULL,
    seat_id     INT NOT NULL,
    price       DECIMAL(8,2) NOT NULL CHECK (price >= 0),
    FOREIGN KEY (booking_id) REFERENCES bookings(id) ON DELETE CASCADE,
    FOREIGN KEY (showtime_id, hall_id) REFERENCES showtimes(id, hall_id),
    FOREIGN KEY (seat_id,     hall_id) REFERENCES seats(id, hall_id),
    UNIQUE (showtime_id, seat_id)                     -- a seat can't be sold twice for one show
);

CREATE TABLE payments (
    id          INT PRIMARY KEY AUTO_INCREMENT,
    booking_id  INT NOT NULL,
    amount      DECIMAL(10,2) NOT NULL CHECK (amount >= 0),
    method      ENUM('CARD','CASH','WALLET') NOT NULL,
    status      ENUM('PENDING','PAID','FAILED','REFUNDED') NOT NULL DEFAULT 'PENDING',
    paid_at     DATETIME NULL,
    external_ref VARCHAR(100) UNIQUE,                 -- payment gateway reference
    FOREIGN KEY (booking_id) REFERENCES bookings(id)
);
CREATE INDEX idx_payments_booking ON payments(booking_id);

-- =====================================================================
-- 6. TRIGGERS: block overlapping showtimes in the same hall
-- =====================================================================
DELIMITER $$

CREATE TRIGGER trg_showtimes_no_overlap_ins
BEFORE INSERT ON showtimes
FOR EACH ROW
BEGIN
    IF EXISTS (SELECT 1 FROM showtimes s
               WHERE s.hall_id = NEW.hall_id
                 AND s.start_time < NEW.end_time
                 AND s.end_time   > NEW.start_time) THEN
        SIGNAL SQLSTATE '45000'
            SET MESSAGE_TEXT = 'Showtime overlaps with another show in the same hall';
    END IF;
END$$

CREATE TRIGGER trg_showtimes_no_overlap_upd
BEFORE UPDATE ON showtimes
FOR EACH ROW
BEGIN
    IF EXISTS (SELECT 1 FROM showtimes s
               WHERE s.hall_id = NEW.hall_id
                 AND s.id <> NEW.id
                 AND s.start_time < NEW.end_time
                 AND s.end_time   > NEW.start_time) THEN
        SIGNAL SQLSTATE '45000'
            SET MESSAGE_TEXT = 'Showtime overlaps with another show in the same hall';
    END IF;
END$$

-- =====================================================================
-- 7. EVENT: release seats of PENDING bookings that were not paid in time
--    (needs the scheduler: SET GLOBAL event_scheduler = ON;)
-- =====================================================================
CREATE EVENT ev_expire_pending_bookings
ON SCHEDULE EVERY 1 MINUTE
DO
BEGIN
    DELETE t FROM tickets t
    JOIN bookings b ON b.id = t.booking_id
    WHERE b.status = 'PENDING' AND b.expires_at < NOW();

    UPDATE bookings
    SET status = 'EXPIRED'
    WHERE status = 'PENDING' AND expires_at < NOW();
END$$

DELIMITER ;

-- =====================================================================
-- 8. VIEWS
-- =====================================================================
CREATE VIEW v_showtime_details AS
SELECT s.id AS showtime_id, m.title, c.name AS cinema, h.name AS hall,
       s.start_time, s.end_time, s.base_price
FROM showtimes s
JOIN movies m  ON m.id = s.movie_id
JOIN halls h   ON h.id = s.hall_id
JOIN cinemas c ON c.id = h.cinema_id;

CREATE VIEW v_available_seats AS
SELECT sh.id AS showtime_id, se.id AS seat_id, se.row_label, se.seat_number,
       st.name AS seat_type,
       ROUND(sh.base_price * st.price_multiplier, 2) AS price
FROM showtimes sh
JOIN seats se       ON se.hall_id = sh.hall_id
JOIN seat_types st  ON st.id = se.seat_type_id
LEFT JOIN tickets t ON t.showtime_id = sh.id AND t.seat_id = se.id
WHERE t.id IS NULL;

-- =====================================================================
-- 9. SAMPLE DATA
-- =====================================================================
INSERT INTO users (name, email, password_hash, role) VALUES
    ('Admin', 'admin@cinema.com', 'hash_admin_123', 'ADMIN'),
    ('Ahmed', 'ahmed@mail.com',   'hash_ahmed_123', 'CUSTOMER'),
    ('Sara',  'sara@mail.com',    'hash_sara_123',  'CUSTOMER');

INSERT INTO cinemas (name, city, address) VALUES
    ('Downtown Cinema', 'Cairo', 'Tahrir Square');

INSERT INTO halls (cinema_id, name) VALUES (1, 'Hall 1'), (1, 'Hall 2');

INSERT INTO seat_types (name, price_multiplier) VALUES
    ('Standard', 1.00),
    ('VIP',      1.50);

INSERT INTO seats (hall_id, seat_type_id, row_label, seat_number) VALUES
    (1, 1, 'A', 1), (1, 1, 'A', 2), (1, 1, 'A', 3),     -- ids 1-3  (Hall 1, Standard)
    (1, 2, 'B', 1), (1, 2, 'B', 2), (1, 2, 'B', 3),     -- ids 4-6  (Hall 1, VIP)
    (2, 1, 'A', 1), (2, 1, 'A', 2);                     -- ids 7-8  (Hall 2, Standard)

INSERT INTO genres (name) VALUES ('Sci-Fi'), ('Action'), ('Drama');

INSERT INTO movies (title, description, duration_minutes, age_rating, release_date) VALUES
    ('Inception',       'A thief enters dreams to steal secrets.', 148, 'PG-13', '2010-07-16'),
    ('The Dark Knight', 'Batman faces the Joker.',                 152, 'PG-13', '2008-07-18');

INSERT INTO movie_genres (movie_id, genre_id) VALUES
    (1, 1), (1, 2),            -- Inception: Sci-Fi + Action
    (2, 2), (2, 3);            -- Dark Knight: Action + Drama

INSERT INTO showtimes (movie_id, hall_id, start_time, end_time, base_price) VALUES
    (1, 1, '2026-12-10 18:00:00', '2026-12-10 20:28:00', 120.00),
    (2, 1, '2026-12-10 21:00:00', '2026-12-10 23:32:00', 120.00),
    (1, 2, '2026-12-11 19:00:00', '2026-12-11 21:28:00', 100.00);

-- Ahmed books A1 (Standard) and B1 (VIP) for showtime 1, then pays
INSERT INTO bookings (user_id, status) VALUES (2, 'CONFIRMED');
INSERT INTO tickets (booking_id, showtime_id, hall_id, seat_id, price) VALUES
    (1, 1, 1, 1, 120.00),      -- A1 standard: 120 * 1.0
    (1, 1, 1, 4, 180.00);      -- B1 VIP:      120 * 1.5
INSERT INTO payments (booking_id, amount, method, status, paid_at, external_ref) VALUES
    (1, 300.00, 'CARD', 'PAID', NOW(), 'TXN-0001');

-- =====================================================================
-- 10. EXAMPLE QUERIES
-- =====================================================================

-- a) All showtimes with movie, cinema and hall
SELECT * FROM v_showtime_details ORDER BY start_time;

-- b) Available seats for showtime 1 (with the price of each seat)
SELECT * FROM v_available_seats WHERE showtime_id = 1 ORDER BY row_label, seat_number;

-- c) Movies with all their genres in one cell
SELECT m.title, GROUP_CONCAT(g.name ORDER BY g.name SEPARATOR ', ') AS genres
FROM movies m
JOIN movie_genres mg ON mg.movie_id = m.id
JOIN genres g        ON g.id = mg.genre_id
GROUP BY m.id, m.title;

-- d) Revenue and tickets sold per movie (confirmed bookings only)
SELECT m.title, COUNT(t.id) AS tickets_sold, SUM(t.price) AS revenue
FROM tickets t
JOIN bookings b  ON b.id = t.booking_id AND b.status = 'CONFIRMED'
JOIN showtimes s ON s.id = t.showtime_id
JOIN movies m    ON m.id = s.movie_id
GROUP BY m.id, m.title
ORDER BY revenue DESC;

-- e) Occupancy rate per showtime
SELECT v.showtime_id, v.title, v.start_time,
       COUNT(t.id) AS sold,
       (SELECT COUNT(*) FROM seats se
        JOIN showtimes sh ON sh.hall_id = se.hall_id
        WHERE sh.id = v.showtime_id) AS capacity,
       ROUND(100 * COUNT(t.id) /
             (SELECT COUNT(*) FROM seats se
              JOIN showtimes sh ON sh.hall_id = se.hall_id
              WHERE sh.id = v.showtime_id), 1) AS occupancy_pct
FROM v_showtime_details v
LEFT JOIN tickets t ON t.showtime_id = v.showtime_id
GROUP BY v.showtime_id, v.title, v.start_time;

-- f) One user's bookings with seats
SELECT b.id AS booking_id, b.status, m.title, s.start_time, se.row_label, se.seat_number, t.price
FROM bookings b
JOIN tickets t   ON t.booking_id = b.id
JOIN showtimes s ON s.id = t.showtime_id
JOIN movies m    ON m.id = s.movie_id
JOIN seats se    ON se.id = t.seat_id
WHERE b.user_id = 2;

-- g) Users who never booked (NOT EXISTS)
SELECT u.name FROM users u
WHERE u.role = 'CUSTOMER'
  AND NOT EXISTS (SELECT 1 FROM bookings b WHERE b.user_id = u.id);

-- =====================================================================
-- 11. THINGS THAT MUST FAIL (uncomment one at a time to test)
-- =====================================================================
-- Same seat twice for the same show (UNIQUE showtime_id + seat_id):
-- INSERT INTO tickets (booking_id, showtime_id, hall_id, seat_id, price) VALUES (1, 1, 1, 1, 120);

-- Seat from Hall 2 (seat 7) for a show in Hall 1 (composite foreign key):
-- INSERT INTO tickets (booking_id, showtime_id, hall_id, seat_id, price) VALUES (1, 1, 1, 7, 120);

-- Overlapping show in Hall 1 (trigger):
-- INSERT INTO showtimes (movie_id, hall_id, start_time, end_time, base_price)
-- VALUES (2, 1, '2026-12-10 19:00:00', '2026-12-10 21:30:00', 120);

-- =====================================================================
-- HOW A BOOKING WORKS (done in Java with ONE transaction):
--   1. START TRANSACTION
--   2. INSERT booking (status PENDING, expires_at = NOW() + 10 min)
--   3. INSERT one ticket per seat (price = base_price * price_multiplier)
--      -> the UNIQUE key rejects a seat someone else just took
--   4. INSERT payment, then UPDATE booking status = 'CONFIRMED'
--   5. COMMIT  (or ROLLBACK if anything failed)
-- Cancelling: DELETE the booking's tickets (frees the seats) and set status = 'CANCELLED'.
-- =====================================================================
