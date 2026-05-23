USE travel_reservation_system;


-- AUTHENTICATION
-- A1. Login as a customer (Account-based).
SELECT a.customer_id, c.first_name, c.last_name
FROM Account a JOIN Customer c ON a.customer_id = c.customer_id
WHERE a.username = ? AND a.password = ?;

-- A2. Login as an employee (admin or customer rep).
SELECT employee_id, first_name, last_name, role
FROM Employee
WHERE username = ? AND password = ?;


-- CUSTOMER: SEARCH
-- 1. Direct flights between two airports across a date range (exact date: pass startDate = endDate; flexible: pass +/- 3 days).
SELECT f.airline_id, f.flight_no, fi.flight_date,
       a.airline_name,
       f.departs_airport_id, f.arrives_airport_id,
       f.departure_time, f.arrival_time, f.flight_type,
       TIMESTAMPDIFF(MINUTE, f.departure_time, f.arrival_time) AS duration_min,
       f.base_price,
       ac.capacity,
       COALESCE(COUNT(ts.ticket_no), 0)              AS booked_seats,
       (ac.capacity - COALESCE(COUNT(ts.ticket_no), 0)) AS seats_left
FROM Flight f
JOIN FlightInstance fi ON f.airline_id = fi.airline_id AND f.flight_no = fi.flight_no
JOIN Airline a   ON f.airline_id = a.airline_id
JOIN Aircraft ac ON f.aircraft_id = ac.aircraft_id
LEFT JOIN TicketSegment ts
  ON fi.airline_id = ts.airline_id AND fi.flight_no = ts.flight_no
 AND fi.flight_date = ts.flight_date AND ts.leg_status = 'BOOKED'
WHERE f.departs_airport_id = ?
  AND f.arrives_airport_id = ?
  AND fi.flight_date BETWEEN ? AND ?
  AND ABS(TIMESTAMPDIFF(MINUTE, f.departure_time, ?)) <= 180
GROUP BY f.airline_id, f.flight_no, fi.flight_date, a.airline_name,
         f.departs_airport_id, f.arrives_airport_id,
         f.departure_time, f.arrival_time, f.flight_type, f.base_price, ac.capacity
ORDER BY fi.flight_date, f.departure_time;

-- 2. Indirect flights with exactly one stop, with combined duration and price.
SELECT f1.airline_id, f1.flight_no, fi1.flight_date,
       f1.departs_airport_id AS origin,
       f1.arrives_airport_id AS stop_airport,
       f1.departure_time, f1.arrival_time,
       f2.airline_id AS leg2_airline, f2.flight_no AS leg2_flight,
       f2.arrives_airport_id AS destination,
       f2.departure_time AS leg2_dep, f2.arrival_time AS leg2_arr,
       (TIMESTAMPDIFF(MINUTE, f1.departure_time, f1.arrival_time) +
        TIMESTAMPDIFF(MINUTE, f2.departure_time, f2.arrival_time)) AS total_min,
       (f1.base_price + f2.base_price) AS total_price
FROM Flight f1
JOIN FlightInstance fi1 ON f1.airline_id = fi1.airline_id AND f1.flight_no = fi1.flight_no
JOIN Flight f2          ON f1.arrives_airport_id = f2.departs_airport_id
JOIN FlightInstance fi2 ON f2.airline_id = fi2.airline_id
                       AND f2.flight_no  = fi2.flight_no
                       AND fi2.flight_date = fi1.flight_date
WHERE f1.departs_airport_id = ?
  AND f2.arrives_airport_id = ?
  AND fi1.flight_date BETWEEN ? AND ?
  AND ABS(TIMESTAMPDIFF(MINUTE, f1.departure_time, ?)) <= 180
  AND f1.arrival_time < f2.departure_time
ORDER BY fi1.flight_date, f1.departure_time;

-- 3. Round-trip search: outbound (LEG = 'OUT') and return (LEG = 'RET') flights
--    in one combined result, supporting flexible-date windows on both ends.
(SELECT 'OUT' AS leg, f.airline_id, f.flight_no, fi.flight_date, a.airline_name,
        f.departs_airport_id, f.arrives_airport_id,
        f.departure_time, f.arrival_time, f.base_price
 FROM Flight f
 JOIN FlightInstance fi ON f.airline_id = fi.airline_id AND f.flight_no = fi.flight_no
 JOIN Airline a ON f.airline_id = a.airline_id
 WHERE f.departs_airport_id = ? AND f.arrives_airport_id = ?
   AND fi.flight_date BETWEEN ? AND ?
   AND ABS(TIMESTAMPDIFF(MINUTE, f.departure_time, ?)) <= 180)
UNION ALL
(SELECT 'RET' AS leg, f.airline_id, f.flight_no, fi.flight_date, a.airline_name,
        f.departs_airport_id, f.arrives_airport_id,
        f.departure_time, f.arrival_time, f.base_price
 FROM Flight f
 JOIN FlightInstance fi ON f.airline_id = fi.airline_id AND f.flight_no = fi.flight_no
 JOIN Airline a ON f.airline_id = a.airline_id
 WHERE f.departs_airport_id = ? AND f.arrives_airport_id = ?
   AND fi.flight_date BETWEEN ? AND ?
   AND ABS(TIMESTAMPDIFF(MINUTE, f.departure_time, ?)) <= 180)
ORDER BY 1, 4, 8;


-- CUSTOMER: RESERVATIONS, WAITLIST, NOTIFICATIONS
-- 4. Is a flight instance full?
SELECT ac.capacity, COALESCE(COUNT(ts.ticket_no),0) AS booked
FROM Flight f
JOIN Aircraft ac       ON f.aircraft_id = ac.aircraft_id
JOIN FlightInstance fi ON f.airline_id = fi.airline_id AND f.flight_no = fi.flight_no
LEFT JOIN TicketSegment ts
  ON fi.airline_id = ts.airline_id AND fi.flight_no = ts.flight_no AND fi.flight_date = ts.flight_date
 AND ts.leg_status = 'BOOKED'
WHERE fi.airline_id = ? AND fi.flight_no = ? AND fi.flight_date = ?
GROUP BY ac.capacity;

-- 5. Create a ticket and add its first segment.
INSERT INTO Ticket(ticket_no, purchase_datetime, ticket_type, ticket_status,
                   total_fare, booking_fee, flexible_flag, customer_id)
VALUES (?, NOW(), ?, 'PURCHASED', ?, ?, ?, ?);

INSERT INTO TicketSegment(ticket_no, segment_no, seat_no, special_meal, class,
                          leg_status, airline_id, flight_no, flight_date)
VALUES (?, ?, ?, ?, ?, 'BOOKED', ?, ?, ?);

-- 5b. After booking a segment, remove the customer from any waitlist for that flight.
DELETE w
FROM Waitlisted w JOIN Ticket t ON w.customer_id = t.customer_id
WHERE t.ticket_no = ? AND w.airline_id = ? AND w.flight_no = ? AND w.flight_date = ?;

-- 6. Add a customer to a flight's waitlist (auto-position).
INSERT INTO Waitlisted(customer_id, airline_id, flight_no, flight_date, time, position)
SELECT ?, ?, ?, ?, NOW(), COALESCE(MAX(position), 0) + 1
FROM Waitlisted
WHERE airline_id = ? AND flight_no = ? AND flight_date = ?;

-- 7. View past reservations (replace ">=" with "<" for past).
SELECT t.ticket_no, t.ticket_type, t.ticket_status, t.total_fare,
       ts.segment_no, ts.class, ts.seat_no, ts.special_meal,
       ts.airline_id, ts.flight_no, ts.flight_date, ts.leg_status
FROM Ticket t
JOIN TicketSegment ts ON t.ticket_no = ts.ticket_no
WHERE t.customer_id = ? AND ts.flight_date >= CURDATE()
ORDER BY ts.flight_date, ts.segment_no;

-- 8. Cancel business/first segments and the parent ticket.
UPDATE TicketSegment
SET leg_status = 'CANCELLED'
WHERE ticket_no = ? AND class IN ('BUSINESS','FIRST');

UPDATE Ticket
SET ticket_status = 'CANCELLED'
WHERE ticket_no = ?;

-- 9. After cancelling a segment, find the head of that flight's waitlist (the customer to alert that a seat has opened up).
SELECT customer_id
FROM Waitlisted
WHERE airline_id = ? AND flight_no = ? AND flight_date = ?
ORDER BY position
LIMIT 1;

-- 10. Insert an alert for the head of the waitlist.
INSERT INTO Notification(customer_id, message, created_at)
VALUES (?, ?, NOW());
-- 10b. After notifying the head of the waitlist, remove them from it.
DELETE FROM Waitlisted
WHERE customer_id = ? AND airline_id = ? AND flight_no = ? AND flight_date = ?;

-- 11. View a customer's notifications.
SELECT notification_id, message, created_at, is_read
FROM Notification
WHERE customer_id = ?
ORDER BY created_at DESC;

-- 12. Mark a customer's notifications as read.
UPDATE Notification SET is_read = TRUE
WHERE customer_id = ? AND is_read = FALSE;


-- CUSTOMER: Q&A
-- 13. Post a question to customer rep.
INSERT INTO Question(question_id, customer_id, subject, body, posted_at)
VALUES (?, ?, ?, ?, NOW());

-- 14. List my questions and their answers (if any).
SELECT question_id, subject, body, posted_at,
       COALESCE(answer_text, '(awaiting answer)') AS answer,
       answered_by, answered_at
FROM Question
WHERE customer_id = ?
ORDER BY posted_at DESC;

-- 15. Browse / keyword-search the answered Q&A (pass '' for browse-all).
SELECT q.question_id, q.subject, q.body, q.answer_text,
       q.posted_at, q.answered_at,
       CONCAT(e.first_name, ' ', e.last_name) AS answered_by
FROM Question q
LEFT JOIN Employee e ON q.answered_by = e.employee_id
WHERE q.answer_text IS NOT NULL
  AND (? = '' OR q.subject LIKE ? OR q.body LIKE ? OR q.answer_text LIKE ?)
ORDER BY q.answered_at DESC;


-- CUSTOMER REP
-- 16. Make reservation on behalf of a customer (queries 5 + 5b parameterized by the rep's chosen customer_id rather than the logged-in user).

-- 17. Edit a ticket segment (seat / meal / class).
UPDATE TicketSegment
SET seat_no = ?, special_meal = ?, class = ?
WHERE ticket_no = ? AND segment_no = ?;

-- 18. Add / Edit / Delete aircraft.
INSERT INTO Aircraft(aircraft_id, airline_id, model, capacity) VALUES (?, ?, ?, ?);
UPDATE Aircraft SET airline_id = ?, model = ?, capacity = ? WHERE aircraft_id = ?;
DELETE FROM Aircraft WHERE aircraft_id = ?;

-- 19. Add / Edit / Delete airport.
INSERT INTO Airport(airport_id, airport_name, city, country) VALUES (?, ?, ?, ?);
UPDATE Airport SET airport_name = ?, city = ?, country = ? WHERE airport_id = ?;
DELETE FROM Airport WHERE airport_id = ?;

-- 20. Add / Edit / Delete flight (now includes base_price).
INSERT INTO Flight(airline_id, flight_no, arrival_time, flight_type, departure_time,
                   operating_days, aircraft_id, departs_airport_id, arrives_airport_id, base_price)
VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?);

UPDATE Flight
SET arrival_time = ?, flight_type = ?, departure_time = ?, operating_days = ?,
    aircraft_id = ?, departs_airport_id = ?, arrives_airport_id = ?, base_price = ?
WHERE airline_id = ? AND flight_no = ?;

DELETE FROM Flight WHERE airline_id = ? AND flight_no = ?;

-- 21. Waiting list for a flight.
SELECT w.position, w.time, c.customer_id, c.first_name, c.last_name, c.email, c.phone
FROM Waitlisted w
JOIN Customer c ON w.customer_id = c.customer_id
WHERE w.airline_id = ? AND w.flight_no = ? AND w.flight_date = ?
ORDER BY w.position;

-- 22. List all unanswered questions.
SELECT q.question_id, q.customer_id,
       CONCAT(c.first_name,' ',c.last_name) AS asker,
       q.subject, q.body, q.posted_at
FROM Question q
JOIN Customer c ON q.customer_id = c.customer_id
WHERE q.answer_text IS NULL
ORDER BY q.posted_at;

-- 23. Reply to a customer's question.
UPDATE Question
SET answer_text = ?, answered_by = ?, answered_at = NOW()
WHERE question_id = ?;


-- ADMIN
-- 24. Add a customer (creates Customer row + matching Account login).
INSERT INTO Customer(customer_id, first_name, last_name, phone, email)
VALUES (?, ?, ?, ?, ?);
INSERT INTO Account(account_id, username, password, customer_id)
VALUES (?, ?, ?, ?);

-- 24a. Edit a customer's profile info.
UPDATE Customer
SET first_name = ?, last_name = ?, phone = ?, email = ?
WHERE customer_id = ?;

-- 24b. Edit a customer's login credentials.
UPDATE Account
SET username = ?, password = ?
WHERE customer_id = ?;

-- 24c. Delete a customer (Account is removed automatically by ON DELETE CASCADE).
DELETE FROM Customer WHERE customer_id = ?;

-- 25. Add / Edit / Delete customer rep (with login credentials).
INSERT INTO Employee(employee_id, first_name, last_name, phone, email, role, username, password)
VALUES (?, ?, ?, ?, ?, 'CUSTOMER_REP', ?, ?);
INSERT INTO CustomerRep(employee_id) VALUES (?);

UPDATE Employee
SET first_name = ?, last_name = ?, phone = ?, email = ?, username = ?, password = ?
WHERE employee_id = ? AND role = 'CUSTOMER_REP';

DELETE FROM Employee WHERE employee_id = ? AND role = 'CUSTOMER_REP';

-- 26. Sales report for a particular month (excludes cancelled tickets).
SELECT DATE_FORMAT(purchase_datetime, '%Y-%m') AS sale_month,
       COUNT(*) AS tickets_sold,
       SUM(total_fare + booking_fee) AS gross_sales
FROM Ticket
WHERE DATE_FORMAT(purchase_datetime, '%Y-%m') = ?
  AND ticket_status = 'PURCHASED'
GROUP BY DATE_FORMAT(purchase_datetime, '%Y-%m');

-- 27. Reservations by flight number.
SELECT t.ticket_no, t.customer_id, ts.segment_no, ts.class, ts.seat_no, ts.flight_date, ts.leg_status
FROM Ticket t JOIN TicketSegment ts ON t.ticket_no = ts.ticket_no
WHERE ts.airline_id = ? AND ts.flight_no = ?
ORDER BY ts.flight_date, t.ticket_no;

-- 28. Reservations by customer name.
SELECT c.first_name, c.last_name, t.ticket_no, ts.airline_id, ts.flight_no, ts.flight_date, ts.leg_status
FROM Customer c
JOIN Ticket t           ON c.customer_id = t.customer_id
JOIN TicketSegment ts   ON t.ticket_no   = ts.ticket_no
WHERE c.first_name = ? AND c.last_name = ?
ORDER BY ts.flight_date;

-- 29. Revenue by flight.
SELECT ts.airline_id, ts.flight_no, SUM(t.total_fare + t.booking_fee) AS revenue
FROM Ticket t JOIN TicketSegment ts ON t.ticket_no = ts.ticket_no
WHERE ts.airline_id = ? AND ts.flight_no = ? AND t.ticket_status = 'PURCHASED'
GROUP BY ts.airline_id, ts.flight_no;

-- 30. Revenue by airline.
SELECT ts.airline_id, SUM(t.total_fare + t.booking_fee) AS revenue
FROM Ticket t JOIN TicketSegment ts ON t.ticket_no = ts.ticket_no
WHERE ts.airline_id = ? AND t.ticket_status = 'PURCHASED'
GROUP BY ts.airline_id;

-- 31. Revenue by customer.
SELECT customer_id, SUM(total_fare + booking_fee) AS revenue
FROM Ticket
WHERE customer_id = ? AND ticket_status = 'PURCHASED'
GROUP BY customer_id;

-- 32. Customer who generated the most revenue.
SELECT t.customer_id, c.first_name, c.last_name,
       SUM(t.total_fare + t.booking_fee) AS revenue
FROM Ticket t JOIN Customer c ON t.customer_id = c.customer_id
WHERE t.ticket_status = 'PURCHASED'
GROUP BY t.customer_id, c.first_name, c.last_name
ORDER BY revenue DESC
LIMIT 1;

-- 33. Most active flights (most BOOKED segments).
SELECT airline_id, flight_no, COUNT(*) AS tickets_sold
FROM TicketSegment
WHERE leg_status = 'BOOKED'
GROUP BY airline_id, flight_no
ORDER BY tickets_sold DESC;

-- 34. All flights for a given airport (departing AND arriving), tagged with direction.
SELECT airline_id, flight_no, departs_airport_id, arrives_airport_id,
       departure_time, arrival_time, base_price,
       CASE WHEN departs_airport_id = ? THEN 'DEPARTING' ELSE 'ARRIVING' END AS direction
FROM Flight
WHERE departs_airport_id = ? OR arrives_airport_id = ?
ORDER BY airline_id, flight_no;


-- DROPDOWN LOADERS (used by the Java UI to populate combo boxes)
SELECT airline_id, airline_name FROM Airline ORDER BY airline_id;
SELECT airport_id, airport_name FROM Airport ORDER BY airport_id;
SELECT aircraft_id, CONCAT(model, ' (', airline_id, ')') FROM Aircraft ORDER BY aircraft_id;
SELECT customer_id, CONCAT(first_name, ' ', last_name) FROM Customer ORDER BY customer_id;
SELECT employee_id, CONCAT(first_name, ' ', last_name) FROM Employee
WHERE role = 'CUSTOMER_REP' ORDER BY employee_id;