package com.group18.travel;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Vector;

import javax.swing.table.DefaultTableModel;

public class TravelService {

    
    // Small helpers

    private DefaultTableModel model(String... columns) {
        return new DefaultTableModel(columns, 0);
    }

    private void addRow(DefaultTableModel model, ResultSet rs, int cols) throws SQLException {
        Vector<Object> row = new Vector<>();
        for (int i = 1; i <= cols; i++) row.add(rs.getObject(i));
        model.addRow(row);
    }

    // Wrapper for combo box items that show "ID - Name" but expose the bare ID.
    public static final class IdName {
        public final String id;
        public final String display;
        public IdName(String id, String display) {
            this.id = id;
            this.display = display;
        }
        public String getId() { return id; }
        @Override public String toString() {
            return display == null || display.isEmpty() ? id : id + " - " + display;
        }
    }

    public String generateTicketNo()    { return "T" + System.currentTimeMillis(); }
    public String generateQuestionId()  { return "Q" + System.currentTimeMillis(); }

    // Authentication and session management

    public Session login(String username, String password) throws SQLException {
        // Customers go through Account
        String custSql = """
            SELECT a.customer_id, c.first_name, c.last_name
            FROM Account a JOIN Customer c ON a.customer_id = c.customer_id
            WHERE a.username = ? AND a.password = ?
        """;
        try (Connection c = DBUtil.getConnection();
             PreparedStatement ps = c.prepareStatement(custSql)) {
            ps.setString(1, username);
            ps.setString(2, password);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return new Session(rs.getString("customer_id"),
                            rs.getString("first_name") + " " + rs.getString("last_name"),
                            Session.Role.CUSTOMER);
                }
            }
        }

        // Employees (admin / rep) authenticate against the Employee table directly
        String empSql = """
            SELECT employee_id, first_name, last_name, role
            FROM Employee WHERE username = ? AND password = ?
        """;
        try (Connection c = DBUtil.getConnection();
             PreparedStatement ps = c.prepareStatement(empSql)) {
            ps.setString(1, username);
            ps.setString(2, password);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    Session.Role role = "ADMIN".equals(rs.getString("role"))
                            ? Session.Role.ADMIN : Session.Role.CUSTOMER_REP;
                    return new Session(rs.getString("employee_id"),
                            rs.getString("first_name") + " " + rs.getString("last_name"),
                            role);
                }
            }
        }
        return null;
    }

    // Data loading for dropdowns, etc.

    public List<IdName> getAirlines() throws SQLException {
        return loadIdName("SELECT airline_id, airline_name FROM Airline ORDER BY airline_id");
    }
    public List<IdName> getAirports() throws SQLException {
        return loadIdName("SELECT airport_id, airport_name FROM Airport ORDER BY airport_id");
    }
    public List<IdName> getAircraft() throws SQLException {
        return loadIdName("SELECT aircraft_id, CONCAT(model, ' (', airline_id, ')') FROM Aircraft ORDER BY aircraft_id");
    }
    public List<IdName> getCustomers() throws SQLException {
        return loadIdName("SELECT customer_id, CONCAT(first_name, ' ', last_name) FROM Customer ORDER BY customer_id");
    }
    public List<IdName> getCustomerReps() throws SQLException {
        return loadIdName("SELECT employee_id, CONCAT(first_name, ' ', last_name) FROM Employee WHERE role = 'CUSTOMER_REP' ORDER BY employee_id");
    }
    private List<IdName> loadIdName(String sql) throws SQLException {
        List<IdName> out = new ArrayList<>();
        try (Connection c = DBUtil.getConnection();
             Statement st = c.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) out.add(new IdName(rs.getString(1), rs.getString(2)));
        }
        return out;
    }

    // Searches

    /**
     - Direct flights between two airports across a date range. For an exact-date
     - search, pass startDate == endDate. For flexible (+/- 3 days), pass a 7-day
     - window around the target date.
     */
    public DefaultTableModel searchDirectFlights(String from, String to,
                                             Date startDate, Date endDate,
                                             Time approxTime) throws SQLException {
        String sql = """
            SELECT f.airline_id, f.flight_no, fi.flight_date,
                a.airline_name,
                f.departs_airport_id, f.arrives_airport_id,
                f.departure_time, f.arrival_time, f.flight_type,
                (TIME_TO_SEC(f.arrival_time) - TIME_TO_SEC(f.departure_time)) / 60 AS duration_min,
                f.base_price,
                ac.capacity,
                COALESCE(COUNT(ts.ticket_no), 0) AS booked_seats,
                (ac.capacity - COALESCE(COUNT(ts.ticket_no), 0)) AS seats_left
            FROM Flight f
            JOIN FlightInstance fi ON f.airline_id = fi.airline_id AND f.flight_no = fi.flight_no
            JOIN Airline a  ON f.airline_id = a.airline_id
            JOIN Aircraft ac ON f.aircraft_id = ac.aircraft_id
            LEFT JOIN TicketSegment ts
            ON fi.airline_id = ts.airline_id AND fi.flight_no = ts.flight_no
            AND fi.flight_date = ts.flight_date AND ts.leg_status = 'BOOKED'
            WHERE f.departs_airport_id = ?
            AND f.arrives_airport_id = ?
            AND fi.flight_date BETWEEN ? AND ?
            AND ABS(TIME_TO_SEC(f.departure_time) - TIME_TO_SEC(?)) <= 10800
            GROUP BY f.airline_id, f.flight_no, fi.flight_date, a.airline_name,
                    f.departs_airport_id, f.arrives_airport_id,
                    f.departure_time, f.arrival_time, f.flight_type, f.base_price, ac.capacity
            ORDER BY fi.flight_date, f.departure_time
        """;
        DefaultTableModel m = model(
                "Airline", "Flight", "Date", "Airline Name",
                "From", "To", "Departure", "Arrival", "Type",
                "Duration (min)", "Price", "Capacity", "Booked", "Seats Left");
        try (Connection c = DBUtil.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, from);
            ps.setString(2, to);
            ps.setDate(3, startDate);
            ps.setDate(4, endDate);
            ps.setTime(5, approxTime);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) addRow(m, rs, 14);
            }
        }
        return m;
    }

    // Indirect flights with exactly one stop.
    public DefaultTableModel searchIndirectFlights(String from, String to,
                                               Date startDate, Date endDate,
                                               Time approxTime) throws SQLException {
        String sql = """
            SELECT f1.airline_id, f1.flight_no, fi1.flight_date,
                f1.departs_airport_id AS origin,
                f1.arrives_airport_id AS stop_airport,
                f1.departure_time, f1.arrival_time,
                f2.airline_id AS leg2_airline, f2.flight_no AS leg2_flight,
                f2.arrives_airport_id AS destination,
                f2.departure_time AS leg2_dep, f2.arrival_time AS leg2_arr,
                ((TIME_TO_SEC(f1.arrival_time) - TIME_TO_SEC(f1.departure_time)) +
                    (TIME_TO_SEC(f2.arrival_time) - TIME_TO_SEC(f2.departure_time))) / 60 AS total_min,
                (f1.base_price + f2.base_price) AS total_price
            FROM Flight f1
            JOIN FlightInstance fi1 ON f1.airline_id = fi1.airline_id AND f1.flight_no = fi1.flight_no
            JOIN Flight f2 ON f1.arrives_airport_id = f2.departs_airport_id
            JOIN FlightInstance fi2
            ON f2.airline_id = fi2.airline_id AND f2.flight_no = fi2.flight_no
            AND fi2.flight_date = fi1.flight_date
            WHERE f1.departs_airport_id = ?
            AND f2.arrives_airport_id = ?
            AND fi1.flight_date BETWEEN ? AND ?
            AND ABS(TIME_TO_SEC(f1.departure_time) - TIME_TO_SEC(?)) <= 10800
            AND f1.arrival_time < f2.departure_time
            ORDER BY fi1.flight_date, f1.departure_time
        """;
        DefaultTableModel m = model(
                "Leg1 Airline", "Leg1 Flight", "Date", "Origin", "Stop",
                "Leg1 Dep", "Leg1 Arr",
                "Leg2 Airline", "Leg2 Flight", "Destination",
                "Leg2 Dep", "Leg2 Arr",
                "Total Min", "Total Price");
        try (Connection c = DBUtil.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, from);
            ps.setString(2, to);
            ps.setDate(3, startDate);
            ps.setDate(4, endDate);
            ps.setTime(5, approxTime);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) addRow(m, rs, 14);
            }
        }
        return m;
    }

     // - Round-trip search. Returns outbound (LEG=OUT) and return (LEG=RET) flights in one combined table. The user picks one of each in the UI.
    public DefaultTableModel searchRoundTrip(String from, String to,
                                         Date depStart, Date depEnd,
                                         Date retStart, Date retEnd,
                                         Time approxTime) throws SQLException {
        String sql = """
            (SELECT 'OUT' AS leg, f.airline_id, f.flight_no, fi.flight_date, a.airline_name,
                    f.departs_airport_id, f.arrives_airport_id, f.departure_time, f.arrival_time,
                    f.base_price
            FROM Flight f
            JOIN FlightInstance fi ON f.airline_id = fi.airline_id AND f.flight_no = fi.flight_no
            JOIN Airline a ON f.airline_id = a.airline_id
            WHERE f.departs_airport_id = ? AND f.arrives_airport_id = ?
            AND fi.flight_date BETWEEN ? AND ?
            AND ABS(TIME_TO_SEC(f.departure_time) - TIME_TO_SEC(?)) <= 10800)
            UNION ALL
            (SELECT 'RET' AS leg, f.airline_id, f.flight_no, fi.flight_date, a.airline_name,
                    f.departs_airport_id, f.arrives_airport_id, f.departure_time, f.arrival_time,
                    f.base_price
            FROM Flight f
            JOIN FlightInstance fi ON f.airline_id = fi.airline_id AND f.flight_no = fi.flight_no
            JOIN Airline a ON f.airline_id = a.airline_id
            WHERE f.departs_airport_id = ? AND f.arrives_airport_id = ?
            AND fi.flight_date BETWEEN ? AND ?
            AND ABS(TIME_TO_SEC(f.departure_time) - TIME_TO_SEC(?)) <= 10800)
            ORDER BY 1, 4, 8
        """;
        DefaultTableModel m = model(
                "Leg", "Airline", "Flight", "Date", "Airline Name",
                "From", "To", "Departure", "Arrival", "Price");
        try (Connection c = DBUtil.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, from); ps.setString(2, to);
            ps.setDate(3, depStart); ps.setDate(4, depEnd);
            ps.setTime(5, approxTime);
            ps.setString(6, to); ps.setString(7, from);
            ps.setDate(8, retStart); ps.setDate(9, retEnd);
            ps.setTime(10, approxTime);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) addRow(m, rs, 10);
            }
        }
        return m;
    }

    // Reservation and waitlist management

    public boolean isFlightFull(String airlineId, String flightNo, Date flightDate) throws SQLException {
        String sql = """
            SELECT ac.capacity, COALESCE(COUNT(ts.ticket_no),0) AS booked
            FROM Flight f
            JOIN Aircraft ac ON f.aircraft_id = ac.aircraft_id
            JOIN FlightInstance fi ON f.airline_id = fi.airline_id AND f.flight_no = fi.flight_no
            LEFT JOIN TicketSegment ts
              ON fi.airline_id = ts.airline_id AND fi.flight_no = ts.flight_no AND fi.flight_date = ts.flight_date
             AND ts.leg_status = 'BOOKED'
            WHERE fi.airline_id = ? AND fi.flight_no = ? AND fi.flight_date = ?
            GROUP BY ac.capacity
        """;
        try (Connection c = DBUtil.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, airlineId);
            ps.setString(2, flightNo);
            ps.setDate(3, flightDate);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return rs.getInt("booked") >= rs.getInt("capacity");
            }
        }
        return false;
    }

    public void createTicket(String ticketNo, String ticketType, double totalFare, double bookingFee,
                             boolean flexible, String customerId) throws SQLException {
        String sql = "INSERT INTO Ticket(ticket_no, purchase_datetime, ticket_type, ticket_status, total_fare, booking_fee, flexible_flag, customer_id) VALUES (?, NOW(), ?, 'PURCHASED', ?, ?, ?, ?)";
        try (Connection c = DBUtil.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, ticketNo);
            ps.setString(2, ticketType);
            ps.setDouble(3, totalFare);
            ps.setDouble(4, bookingFee);
            ps.setBoolean(5, flexible);
            ps.setString(6, customerId);
            ps.executeUpdate();
        }
    }

    public void addTicketSegment(String ticketNo, int segmentNo, String seatNo, String meal, String klass,
                                 String airlineId, String flightNo, Date flightDate) throws SQLException {
        String sql = "INSERT INTO TicketSegment(ticket_no, segment_no, seat_no, special_meal, class, leg_status, airline_id, flight_no, flight_date) VALUES (?, ?, ?, ?, ?, 'BOOKED', ?, ?, ?)";
        try (Connection c = DBUtil.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, ticketNo);
            ps.setInt(2, segmentNo);
            ps.setString(3, seatNo);
            ps.setString(4, meal);
            ps.setString(5, klass);
            ps.setString(6, airlineId);
            ps.setString(7, flightNo);
            ps.setDate(8, flightDate);
            ps.executeUpdate();
        }
        // If this customer was waitlisted on this flight, take them off the waitlist
        try (Connection c = DBUtil.getConnection();
             PreparedStatement ps = c.prepareStatement(
                "DELETE w FROM Waitlisted w JOIN Ticket t ON w.customer_id = t.customer_id " +
                "WHERE t.ticket_no = ? AND w.airline_id = ? AND w.flight_no = ? AND w.flight_date = ?")) {
            ps.setString(1, ticketNo);
            ps.setString(2, airlineId);
            ps.setString(3, flightNo);
            ps.setDate(4, flightDate);
            ps.executeUpdate();
        }
    }

    public int getNextSegmentNo(String ticketNo) throws SQLException {
        try (Connection c = DBUtil.getConnection();
             PreparedStatement ps = c.prepareStatement("SELECT COALESCE(MAX(segment_no),0)+1 FROM TicketSegment WHERE ticket_no = ?")) {
            ps.setString(1, ticketNo);
            try (ResultSet rs = ps.executeQuery()) { rs.next(); return rs.getInt(1); }
        }
    }

    public void updateTicketSegment(String ticketNo, int segmentNo, String seat, String meal, String klass) throws SQLException {
        String sql = "UPDATE TicketSegment SET seat_no = ?, special_meal = ?, class = ? WHERE ticket_no = ? AND segment_no = ?";
        try (Connection c = DBUtil.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, seat);
            ps.setString(2, meal);
            ps.setString(3, klass);
            ps.setString(4, ticketNo);
            ps.setInt(5, segmentNo);
            int n = ps.executeUpdate();
            if (n == 0) throw new SQLException("No segment found for ticket '" + ticketNo + "' segment " + segmentNo + ".");
        }
    }
    public void addToWaitlist(String customerId, String airlineId, String flightNo, Date flightDate) throws SQLException {
        String sql = """
            INSERT INTO Waitlisted(customer_id, airline_id, flight_no, flight_date, time, position)
            SELECT ?, ?, ?, ?, NOW(), COALESCE(MAX(position), 0) + 1
            FROM Waitlisted WHERE airline_id = ? AND flight_no = ? AND flight_date = ?
        """;
        try (Connection c = DBUtil.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, customerId);
            ps.setString(2, airlineId);
            ps.setString(3, flightNo);
            ps.setDate(4, flightDate);
            ps.setString(5, airlineId);
            ps.setString(6, flightNo);
            ps.setDate(7, flightDate);
            ps.executeUpdate();
        }
    }

    
     // Cancel business/first ticket and notify the head of each affected waitlist that a seat has opened up.
     
    public int cancelTicketIfAllowed(String ticketNo) throws SQLException {
        try (Connection c = DBUtil.getConnection()) {
            c.setAutoCommit(false);
            try {
                // Eligibility check
                List<String[]> segments = new ArrayList<>();
                try (PreparedStatement ps = c.prepareStatement(
                        "SELECT airline_id, flight_no, flight_date, class FROM TicketSegment " +
                        "WHERE ticket_no = ? AND class IN ('BUSINESS','FIRST') AND leg_status = 'BOOKED'")) {
                    ps.setString(1, ticketNo);
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            segments.add(new String[]{rs.getString(1), rs.getString(2), rs.getString(3)});
                        }
                    }
                }
                if (segments.isEmpty()) {
                    c.rollback();
                    return 0;
                }

                try (PreparedStatement ps1 = c.prepareStatement(
                        "UPDATE TicketSegment SET leg_status = 'CANCELLED' WHERE ticket_no = ? AND class IN ('BUSINESS','FIRST')");
                     PreparedStatement ps2 = c.prepareStatement(
                        "UPDATE Ticket SET ticket_status = 'CANCELLED' WHERE ticket_no = ?")) {
                    ps1.setString(1, ticketNo); ps1.executeUpdate();
                    ps2.setString(1, ticketNo); ps2.executeUpdate();
                }

                // For each cancelled segment, notify the head of the waitlist AND remove them from it.
                for (String[] seg : segments) {
                    String waitCustomer = headOfWaitlist(c, seg[0], seg[1], seg[2]);
                    if (waitCustomer != null) {
                        insertNotification(c, waitCustomer,
                            "A seat just opened on flight " + seg[0] + seg[1] +
                            " on " + seg[2] + ". Please book it before someone else does.");
                        try (PreparedStatement ps = c.prepareStatement(
                                "DELETE FROM Waitlisted WHERE customer_id = ? AND airline_id = ? AND flight_no = ? AND flight_date = ?")) {
                            ps.setString(1, waitCustomer);
                            ps.setString(2, seg[0]);
                            ps.setString(3, seg[1]);
                            ps.setString(4, seg[2]);
                            ps.executeUpdate();
                        }
                    }
                }
                c.commit();
                return segments.size();
            } catch (SQLException e) {
                c.rollback();
                throw e;
            } finally {
                c.setAutoCommit(true);
            }
        }
    }

    private String headOfWaitlist(Connection c, String airlineId, String flightNo, String flightDate) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT customer_id FROM Waitlisted WHERE airline_id = ? AND flight_no = ? AND flight_date = ? " +
                "ORDER BY position LIMIT 1")) {
            ps.setString(1, airlineId);
            ps.setString(2, flightNo);
            ps.setString(3, flightDate);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getString(1) : null;
            }
        }
    }

    private void insertNotification(Connection c, String customerId, String message) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "INSERT INTO Notification(customer_id, message, created_at) VALUES (?, ?, NOW())")) {
            ps.setString(1, customerId);
            ps.setString(2, message);
            ps.executeUpdate();
        }
    }

    public DefaultTableModel reservationsForCustomer(String customerId, boolean upcoming) throws SQLException {
        String comparator = upcoming ? ">=" : "<";
        String sql = """
            SELECT t.ticket_no, t.ticket_type, t.ticket_status, t.total_fare,
                   ts.segment_no, ts.class, ts.seat_no, ts.special_meal,
                   ts.airline_id, ts.flight_no, ts.flight_date, ts.leg_status
            FROM Ticket t
            JOIN TicketSegment ts ON t.ticket_no = ts.ticket_no
            WHERE t.customer_id = ? AND ts.flight_date %s CURDATE()
            ORDER BY ts.flight_date, ts.segment_no
        """.formatted(comparator);
        DefaultTableModel m = model("Ticket", "Type", "Status", "Fare", "Seg", "Class", "Seat", "Meal",
                                    "Airline", "Flight", "Date", "Leg Status");
        try (Connection c = DBUtil.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, customerId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) addRow(m, rs, 12);
            }
        }
        return m;
    }

    public DefaultTableModel waitlistForFlight(String airlineId, String flightNo, Date flightDate) throws SQLException {
        String sql = """
            SELECT w.position, w.time, c.customer_id, c.first_name, c.last_name, c.email, c.phone
            FROM Waitlisted w
            JOIN Customer c ON w.customer_id = c.customer_id
            WHERE w.airline_id = ? AND w.flight_no = ? AND w.flight_date = ?
            ORDER BY w.position
        """;
        DefaultTableModel m = model("Position", "Time", "Customer ID", "First", "Last", "Email", "Phone");
        try (Connection c = DBUtil.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, airlineId);
            ps.setString(2, flightNo);
            ps.setDate(3, flightDate);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) addRow(m, rs, 7);
            }
        }
        return m;
    }

    // Q&Alogix

    public void postQuestion(String questionId, String customerId, String subject, String body) throws SQLException {
        String sql = "INSERT INTO Question(question_id, customer_id, subject, body, posted_at) VALUES (?, ?, ?, ?, NOW())";
        try (Connection c = DBUtil.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, questionId);
            ps.setString(2, customerId);
            ps.setString(3, subject);
            ps.setString(4, body);
            ps.executeUpdate();
        }
    }

    public DefaultTableModel myQuestions(String customerId) throws SQLException {
        String sql = """
            SELECT question_id, subject, body, posted_at,
                   COALESCE(answer_text, '(awaiting answer)') AS answer,
                   answered_by, answered_at
            FROM Question
            WHERE customer_id = ?
            ORDER BY posted_at DESC
        """;
        DefaultTableModel m = model("Question ID", "Subject", "Body", "Posted", "Answer", "Answered By", "Answered At");
        try (Connection c = DBUtil.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, customerId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) addRow(m, rs, 7);
            }
        }
        return m;
    }

    // Browse/keyword-search the Q&A. Pass empty string to browse all answered qs
    public DefaultTableModel searchAnsweredQuestions(String keyword) throws SQLException {
        String sql = """
            SELECT q.question_id, q.subject, q.body, q.answer_text,
                   q.posted_at, q.answered_at,
                   CONCAT(e.first_name, ' ', e.last_name) AS answered_by
            FROM Question q
            LEFT JOIN Employee e ON q.answered_by = e.employee_id
            WHERE q.answer_text IS NOT NULL
              AND (? = '' OR q.subject LIKE ? OR q.body LIKE ? OR q.answer_text LIKE ?)
            ORDER BY q.answered_at DESC
        """;
        DefaultTableModel m = model("Question ID", "Subject", "Body", "Answer", "Posted", "Answered", "Answered By");
        String like = "%" + keyword + "%";
        try (Connection c = DBUtil.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, keyword);
            ps.setString(2, like);
            ps.setString(3, like);
            ps.setString(4, like);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) addRow(m, rs, 7);
            }
        }
        return m;
    }

    public DefaultTableModel unansweredQuestions() throws SQLException {
        String sql = """
            SELECT q.question_id, q.customer_id, CONCAT(c.first_name,' ',c.last_name) AS asker,
                   q.subject, q.body, q.posted_at
            FROM Question q
            JOIN Customer c ON q.customer_id = c.customer_id
            WHERE q.answer_text IS NULL
            ORDER BY q.posted_at
        """;
        DefaultTableModel m = model("Question ID", "Customer ID", "Asker", "Subject", "Body", "Posted");
        try (Connection c = DBUtil.getConnection(); Statement st = c.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) addRow(m, rs, 6);
        }
        return m;
    }

    public void answerQuestion(String questionId, String employeeId, String answer) throws SQLException {
        String sql = "UPDATE Question SET answer_text = ?, answered_by = ?, answered_at = NOW() WHERE question_id = ?";
        try (Connection c = DBUtil.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, answer);
            ps.setString(2, employeeId);
            ps.setString(3, questionId);
            int n = ps.executeUpdate();
            if (n == 0) throw new SQLException("No question with that ID found.");
        }
    }

    // Notificationss

    public DefaultTableModel notificationsForCustomer(String customerId) throws SQLException {
        String sql = "SELECT notification_id, message, created_at, is_read FROM Notification WHERE customer_id = ? ORDER BY created_at DESC";
        DefaultTableModel m = model("ID", "Message", "Time", "Read?");
        try (Connection c = DBUtil.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, customerId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) addRow(m, rs, 4);
            }
        }
        return m;
    }

    public void markNotificationsRead(String customerId) throws SQLException {
        try (Connection c = DBUtil.getConnection();
             PreparedStatement ps = c.prepareStatement("UPDATE Notification SET is_read = TRUE WHERE customer_id = ? AND is_read = FALSE")) {
            ps.setString(1, customerId);
            ps.executeUpdate();
        }
    }

    // Admin reprts

    public DefaultTableModel salesReport(String monthYYYYMM) throws SQLException {
        String sql = """
            SELECT DATE_FORMAT(purchase_datetime, '%Y-%m') AS sale_month,
                   COUNT(*) AS tickets_sold,
                   SUM(total_fare + booking_fee) AS gross_sales
            FROM Ticket
            WHERE DATE_FORMAT(purchase_datetime, '%Y-%m') = ? AND ticket_status = 'PURCHASED'
            GROUP BY DATE_FORMAT(purchase_datetime, '%Y-%m')
        """;
        DefaultTableModel m = model("Month", "Tickets Sold", "Gross Sales");
        try (Connection c = DBUtil.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, monthYYYYMM);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) addRow(m, rs, 3);
            }
        }
        return m;
    }

    public DefaultTableModel reservationsByFlight(String airlineId, String flightNo) throws SQLException {
        String sql = """
            SELECT t.ticket_no, t.customer_id, ts.segment_no, ts.class, ts.seat_no, ts.flight_date, ts.leg_status
            FROM Ticket t JOIN TicketSegment ts ON t.ticket_no = ts.ticket_no
            WHERE ts.airline_id = ? AND ts.flight_no = ?
            ORDER BY ts.flight_date, t.ticket_no
        """;
        DefaultTableModel m = model("Ticket", "Customer", "Segment", "Class", "Seat", "Date", "Leg Status");
        try (Connection c = DBUtil.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, airlineId);
            ps.setString(2, flightNo);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) addRow(m, rs, 7);
            }
        }
        return m;
    }

    public DefaultTableModel reservationsByCustomerName(String firstName, String lastName) throws SQLException {
        String sql = """
            SELECT c.first_name, c.last_name, t.ticket_no, ts.airline_id, ts.flight_no, ts.flight_date, ts.leg_status
            FROM Customer c
            JOIN Ticket t ON c.customer_id = t.customer_id
            JOIN TicketSegment ts ON t.ticket_no = ts.ticket_no
            WHERE c.first_name = ? AND c.last_name = ?
            ORDER BY ts.flight_date
        """;
        DefaultTableModel m = model("First", "Last", "Ticket", "Airline", "Flight", "Date", "Leg Status");
        try (Connection c = DBUtil.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, firstName);
            ps.setString(2, lastName);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) addRow(m, rs, 7);
            }
        }
        return m;
    }

    public DefaultTableModel revenueByFlight(String airlineId, String flightNo) throws SQLException {
        String sql = """
            SELECT ts.airline_id, ts.flight_no, SUM(t.total_fare + t.booking_fee) AS revenue
            FROM Ticket t JOIN TicketSegment ts ON t.ticket_no = ts.ticket_no
            WHERE ts.airline_id = ? AND ts.flight_no = ? AND t.ticket_status = 'PURCHASED'
            GROUP BY ts.airline_id, ts.flight_no
        """;
        DefaultTableModel m = model("Airline", "Flight", "Revenue");
        try (Connection c = DBUtil.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, airlineId);
            ps.setString(2, flightNo);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) addRow(m, rs, 3);
            }
        }
        return m;
    }

    public DefaultTableModel revenueByAirline(String airlineId) throws SQLException {
        String sql = """
            SELECT ts.airline_id, SUM(t.total_fare + t.booking_fee) AS revenue
            FROM Ticket t JOIN TicketSegment ts ON t.ticket_no = ts.ticket_no
            WHERE ts.airline_id = ? AND t.ticket_status = 'PURCHASED'
            GROUP BY ts.airline_id
        """;
        DefaultTableModel m = model("Airline", "Revenue");
        try (Connection c = DBUtil.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, airlineId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) addRow(m, rs, 2);
            }
        }
        return m;
    }

    public DefaultTableModel revenueByCustomer(String customerId) throws SQLException {
        String sql = "SELECT customer_id, SUM(total_fare + booking_fee) AS revenue FROM Ticket WHERE customer_id = ? AND ticket_status='PURCHASED' GROUP BY customer_id";
        DefaultTableModel m = model("Customer", "Revenue");
        try (Connection c = DBUtil.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, customerId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) addRow(m, rs, 2);
            }
        }
        return m;
    }

    public DefaultTableModel topCustomerByRevenue() throws SQLException {
        String sql = """
            SELECT t.customer_id, c.first_name, c.last_name, SUM(t.total_fare + t.booking_fee) AS revenue
            FROM Ticket t JOIN Customer c ON t.customer_id = c.customer_id
            WHERE t.ticket_status = 'PURCHASED'
            GROUP BY t.customer_id, c.first_name, c.last_name
            ORDER BY revenue DESC LIMIT 1
        """;
        DefaultTableModel m = model("Customer", "First", "Last", "Revenue");
        try (Connection c = DBUtil.getConnection(); Statement st = c.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) addRow(m, rs, 4);
        }
        return m;
    }

    public DefaultTableModel mostActiveFlights() throws SQLException {
        String sql = """
            SELECT airline_id, flight_no, COUNT(*) AS tickets_sold
            FROM TicketSegment WHERE leg_status = 'BOOKED'
            GROUP BY airline_id, flight_no ORDER BY tickets_sold DESC
        """;
        DefaultTableModel m = model("Airline", "Flight", "Tickets Sold");
        try (Connection c = DBUtil.getConnection(); Statement st = c.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) addRow(m, rs, 3);
        }
        return m;
    }

    public DefaultTableModel flightsForAirport(String airportId) throws SQLException {
        String sql = """
            SELECT airline_id, flight_no, departs_airport_id, arrives_airport_id,
                   departure_time, arrival_time, base_price,
                   CASE WHEN departs_airport_id = ? THEN 'DEPARTING' ELSE 'ARRIVING' END AS direction
            FROM Flight
            WHERE departs_airport_id = ? OR arrives_airport_id = ?
            ORDER BY airline_id, flight_no
        """;
        DefaultTableModel m = model("Airline", "Flight", "Departs", "Arrives", "Dep Time", "Arr Time", "Price", "Direction");
        try (Connection c = DBUtil.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, airportId);
            ps.setString(2, airportId);
            ps.setString(3, airportId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) addRow(m, rs, 8);
            }
        }
        return m;
    }

   
     // Create, updte, delete: customer / rep / airport / aircraft / flight
     

    public void addCustomer(String customerId, String firstName, String lastName, String phone, String email,
                        String username, String password) throws SQLException {
        try (Connection c = DBUtil.getConnection()) {
            c.setAutoCommit(false);
            try (PreparedStatement ps1 = c.prepareStatement(
                    "INSERT INTO Customer(customer_id, first_name, last_name, phone, email) VALUES (?, ?, ?, ?, ?)");
                PreparedStatement ps2 = c.prepareStatement(
                    "INSERT INTO Account(account_id, username, password, customer_id) VALUES (?, ?, ?, ?)")) {
                ps1.setString(1, customerId); ps1.setString(2, firstName); ps1.setString(3, lastName);
                ps1.setString(4, phone);      ps1.setString(5, email);
                ps1.executeUpdate();
                ps2.setString(1, "ACC_" + customerId);
                ps2.setString(2, username);
                ps2.setString(3, password);
                ps2.setString(4, customerId);
                ps2.executeUpdate();
                c.commit();
            } catch (SQLException e) {
                c.rollback();
                throw e;
            } finally {
                c.setAutoCommit(true);
            }
        }
    }
    public void updateCustomerCredentials(String customerId, String username, String password) throws SQLException {
        try (Connection c = DBUtil.getConnection();
            PreparedStatement ps = c.prepareStatement(
                "UPDATE Account SET username = ?, password = ? WHERE customer_id = ?")) {
            ps.setString(1, username);
            ps.setString(2, password);
            ps.setString(3, customerId);
            int n = ps.executeUpdate();
            if (n == 0) throw new SQLException("No account exists for customer '" + customerId + "'.");
        }
    }
    public void updateCustomer(String customerId, String firstName, String lastName, String phone, String email) throws SQLException {
        try (Connection c = DBUtil.getConnection();
             PreparedStatement ps = c.prepareStatement(
                 "UPDATE Customer SET first_name = ?, last_name = ?, phone = ?, email = ? WHERE customer_id = ?")) {
            ps.setString(1, firstName); ps.setString(2, lastName);
            ps.setString(3, phone);     ps.setString(4, email);
            ps.setString(5, customerId);
            ps.executeUpdate();
        }
    }

    public void deleteCustomer(String customerId) throws SQLException {
        try (Connection c = DBUtil.getConnection();
             PreparedStatement ps = c.prepareStatement("DELETE FROM Customer WHERE customer_id = ?")) {
            ps.setString(1, customerId);
            ps.executeUpdate();
        }
    }

    public void addCustomerRep(String employeeId, String firstName, String lastName, String phone, String email,
                               String username, String password) throws SQLException {
        try (Connection c = DBUtil.getConnection()) {
            c.setAutoCommit(false);
            try (PreparedStatement ps1 = c.prepareStatement(
                    "INSERT INTO Employee(employee_id, first_name, last_name, phone, email, role, username, password) " +
                    "VALUES (?, ?, ?, ?, ?, 'CUSTOMER_REP', ?, ?)");
                 PreparedStatement ps2 = c.prepareStatement(
                    "INSERT INTO CustomerRep(employee_id) VALUES (?)")) {
                ps1.setString(1, employeeId); ps1.setString(2, firstName); ps1.setString(3, lastName);
                ps1.setString(4, phone);      ps1.setString(5, email);
                ps1.setString(6, username);   ps1.setString(7, password);
                ps1.executeUpdate();
                ps2.setString(1, employeeId);
                ps2.executeUpdate();
                c.commit();
            } catch (SQLException e) {
                c.rollback();
                throw e;
            } finally {
                c.setAutoCommit(true);
            }
        }
    }

    public void updateCustomerRep(String employeeId, String firstName, String lastName, String phone, String email,
                                  String username, String password) throws SQLException {
        try (Connection c = DBUtil.getConnection();
             PreparedStatement ps = c.prepareStatement(
                "UPDATE Employee SET first_name = ?, last_name = ?, phone = ?, email = ?, username = ?, password = ? " +
                "WHERE employee_id = ? AND role = 'CUSTOMER_REP'")) {
            ps.setString(1, firstName); ps.setString(2, lastName);
            ps.setString(3, phone);     ps.setString(4, email);
            ps.setString(5, username);  ps.setString(6, password);
            ps.setString(7, employeeId);
            ps.executeUpdate();
        }
    }

    public void deleteCustomerRep(String employeeId) throws SQLException {
        try (Connection c = DBUtil.getConnection();
             PreparedStatement ps = c.prepareStatement("DELETE FROM Employee WHERE employee_id = ? AND role = 'CUSTOMER_REP'")) {
            ps.setString(1, employeeId);
            ps.executeUpdate();
        }
    }

    public void addAirport(String airportId, String airportName, String city, String country) throws SQLException {
        try (Connection c = DBUtil.getConnection();
             PreparedStatement ps = c.prepareStatement("INSERT INTO Airport(airport_id, airport_name, city, country) VALUES (?, ?, ?, ?)")) {
            ps.setString(1, airportId); ps.setString(2, airportName);
            ps.setString(3, city);      ps.setString(4, country);
            ps.executeUpdate();
        }
    }
    public void updateAirport(String airportId, String airportName, String city, String country) throws SQLException {
        try (Connection c = DBUtil.getConnection();
             PreparedStatement ps = c.prepareStatement("UPDATE Airport SET airport_name = ?, city = ?, country = ? WHERE airport_id = ?")) {
            ps.setString(1, airportName); ps.setString(2, city);
            ps.setString(3, country);     ps.setString(4, airportId);
            ps.executeUpdate();
        }
    }
    public void deleteAirport(String airportId) throws SQLException {
        try (Connection c = DBUtil.getConnection();
             PreparedStatement ps = c.prepareStatement("DELETE FROM Airport WHERE airport_id = ?")) {
            ps.setString(1, airportId);
            ps.executeUpdate();
        }
    }

    public void addAircraft(String aircraftId, String airlineId, String model, int capacity) throws SQLException {
        try (Connection c = DBUtil.getConnection();
             PreparedStatement ps = c.prepareStatement("INSERT INTO Aircraft(aircraft_id, airline_id, model, capacity) VALUES (?, ?, ?, ?)")) {
            ps.setString(1, aircraftId); ps.setString(2, airlineId);
            ps.setString(3, model);      ps.setInt(4, capacity);
            ps.executeUpdate();
        }
    }
    public void updateAircraft(String aircraftId, String airlineId, String model, int capacity) throws SQLException {
        try (Connection c = DBUtil.getConnection();
             PreparedStatement ps = c.prepareStatement("UPDATE Aircraft SET airline_id = ?, model = ?, capacity = ? WHERE aircraft_id = ?")) {
            ps.setString(1, airlineId); ps.setString(2, model);
            ps.setInt(3, capacity);     ps.setString(4, aircraftId);
            ps.executeUpdate();
        }
    }
    public void deleteAircraft(String aircraftId) throws SQLException {
        try (Connection c = DBUtil.getConnection();
             PreparedStatement ps = c.prepareStatement("DELETE FROM Aircraft WHERE aircraft_id = ?")) {
            ps.setString(1, aircraftId);
            ps.executeUpdate();
        }
    }

    public void addFlight(String airlineId, String flightNo, Time arrival, String flightType, Time departure,
                          String operatingDays, String aircraftId, String departsAirportId, String arrivesAirportId,
                          double basePrice) throws SQLException {
        String sql = "INSERT INTO Flight(airline_id, flight_no, arrival_time, flight_type, departure_time, operating_days, aircraft_id, departs_airport_id, arrives_airport_id, base_price) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection c = DBUtil.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, airlineId);    ps.setString(2, flightNo);
            ps.setTime(3, arrival);        ps.setString(4, flightType);
            ps.setTime(5, departure);      ps.setString(6, operatingDays);
            ps.setString(7, aircraftId);   ps.setString(8, departsAirportId);
            ps.setString(9, arrivesAirportId); ps.setDouble(10, basePrice);
            ps.executeUpdate();
        }
    }

    public void updateFlight(String airlineId, String flightNo, Time arrival, String flightType, Time departure,
                             String operatingDays, String aircraftId, String departsAirportId, String arrivesAirportId,
                             double basePrice) throws SQLException {
        String sql = "UPDATE Flight SET arrival_time = ?, flight_type = ?, departure_time = ?, operating_days = ?, aircraft_id = ?, departs_airport_id = ?, arrives_airport_id = ?, base_price = ? WHERE airline_id = ? AND flight_no = ?";
        try (Connection c = DBUtil.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setTime(1, arrival);          ps.setString(2, flightType);
            ps.setTime(3, departure);        ps.setString(4, operatingDays);
            ps.setString(5, aircraftId);     ps.setString(6, departsAirportId);
            ps.setString(7, arrivesAirportId); ps.setDouble(8, basePrice);
            ps.setString(9, airlineId);      ps.setString(10, flightNo);
            ps.executeUpdate();
        }
    }

    public void deleteFlight(String airlineId, String flightNo) throws SQLException {
        try (Connection c = DBUtil.getConnection();
             PreparedStatement ps = c.prepareStatement("DELETE FROM Flight WHERE airline_id = ? AND flight_no = ?")) {
            ps.setString(1, airlineId);
            ps.setString(2, flightNo);
            ps.executeUpdate();
        }
    }
}