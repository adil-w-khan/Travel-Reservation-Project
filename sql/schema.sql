CREATE DATABASE IF NOT EXISTS travel_reservation_system;
USE travel_reservation_system;

DROP TABLE IF EXISTS Notification;
DROP TABLE IF EXISTS Question;
DROP TABLE IF EXISTS Waitlisted;
DROP TABLE IF EXISTS TicketSegment;
DROP TABLE IF EXISTS Ticket;
DROP TABLE IF EXISTS Account;
DROP TABLE IF EXISTS FlightInstance;
DROP TABLE IF EXISTS Flight;
DROP TABLE IF EXISTS OperatesAt;
DROP TABLE IF EXISTS Aircraft;
DROP TABLE IF EXISTS Admin;
DROP TABLE IF EXISTS CustomerRep;
DROP TABLE IF EXISTS Employee;
DROP TABLE IF EXISTS Customer;
DROP TABLE IF EXISTS Airport;
DROP TABLE IF EXISTS Airline;

CREATE TABLE Airline(
    airline_id CHAR(2) PRIMARY KEY,
    airline_name VARCHAR(50) NOT NULL
);

CREATE TABLE Airport(
    airport_id VARCHAR(3) PRIMARY KEY,
    airport_name VARCHAR(50) NOT NULL,
    city VARCHAR(50) NOT NULL,
    country VARCHAR(50) NOT NULL
);

CREATE TABLE Customer(
    customer_id VARCHAR(20) PRIMARY KEY,
    first_name VARCHAR(50) NOT NULL,
    last_name VARCHAR(50) NOT NULL,
    phone VARCHAR(15),
    email VARCHAR(50) UNIQUE
);

CREATE TABLE Employee(
    employee_id VARCHAR(20) PRIMARY KEY,
    first_name VARCHAR(50) NOT NULL,
    last_name VARCHAR(50) NOT NULL,
    phone VARCHAR(15),
    email VARCHAR(50) UNIQUE,
    role VARCHAR(20) NOT NULL,
    username VARCHAR(50) NOT NULL UNIQUE,
    password VARCHAR(50) NOT NULL,
    CONSTRAINT chk_employee_role CHECK (role IN ('ADMIN', 'CUSTOMER_REP'))
);

CREATE TABLE Admin(
    employee_id VARCHAR(20) PRIMARY KEY,
    FOREIGN KEY (employee_id) REFERENCES Employee(employee_id)
        ON DELETE CASCADE ON UPDATE CASCADE
);

CREATE TABLE CustomerRep(
    employee_id VARCHAR(20) PRIMARY KEY,
    FOREIGN KEY (employee_id) REFERENCES Employee(employee_id)
        ON DELETE CASCADE ON UPDATE CASCADE
);

CREATE TABLE Account(
    account_id VARCHAR(20) PRIMARY KEY,
    username VARCHAR(50) NOT NULL UNIQUE,
    password VARCHAR(50) NOT NULL,
    customer_id VARCHAR(20) NOT NULL UNIQUE,
    FOREIGN KEY (customer_id) REFERENCES Customer(customer_id)
        ON DELETE CASCADE ON UPDATE CASCADE
);

CREATE TABLE Aircraft(
    aircraft_id VARCHAR(50) PRIMARY KEY,
    airline_id CHAR(2) NOT NULL,
    model VARCHAR(50) NOT NULL,
    capacity INT NOT NULL,
    FOREIGN KEY (airline_id) REFERENCES Airline(airline_id)
        ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT chk_capacity_positive CHECK (capacity > 0)
);

CREATE TABLE OperatesAt(
    airline_id CHAR(2),
    airport_id VARCHAR(3),
    PRIMARY KEY (airline_id, airport_id),
    FOREIGN KEY (airline_id) REFERENCES Airline(airline_id)
        ON DELETE CASCADE ON UPDATE CASCADE,
    FOREIGN KEY (airport_id) REFERENCES Airport(airport_id)
        ON DELETE CASCADE ON UPDATE CASCADE
);

CREATE TABLE Flight(
    airline_id CHAR(2),
    flight_no VARCHAR(20),
    arrival_time TIME NOT NULL,
    flight_type VARCHAR(25) NOT NULL,
    departure_time TIME NOT NULL,
    operating_days VARCHAR(20) NOT NULL,
    aircraft_id VARCHAR(50) NOT NULL,
    departs_airport_id VARCHAR(3) NOT NULL,
    arrives_airport_id VARCHAR(3) NOT NULL,
    base_price DECIMAL(10,2) NOT NULL,
    PRIMARY KEY (airline_id, flight_no),
    FOREIGN KEY (airline_id) REFERENCES Airline(airline_id)
        ON DELETE CASCADE ON UPDATE CASCADE,
    FOREIGN KEY (aircraft_id) REFERENCES Aircraft(aircraft_id)
        ON DELETE RESTRICT ON UPDATE CASCADE,
    FOREIGN KEY (departs_airport_id) REFERENCES Airport(airport_id)
        ON DELETE RESTRICT ON UPDATE CASCADE,
    FOREIGN KEY (arrives_airport_id) REFERENCES Airport(airport_id)
        ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT chk_flight_type CHECK (flight_type IN ('DOMESTIC', 'INTERNATIONAL')),
    CONSTRAINT chk_flight_price CHECK (base_price >= 0)
);
-- this is a check to fix the earlier bug where a flight could have the same departure and arrival airport, which doesn't make sense
DELIMITER $$

CREATE TRIGGER trg_flight_check_airports_before_insert
BEFORE INSERT ON Flight
FOR EACH ROW
BEGIN
    IF NEW.departs_airport_id = NEW.arrives_airport_id THEN
        SIGNAL SQLSTATE '45000'
        SET MESSAGE_TEXT = 'Departure and arrival airports must be different.';
    END IF;
END$$

CREATE TRIGGER trg_flight_check_airports_before_update
BEFORE UPDATE ON Flight
FOR EACH ROW
BEGIN
    IF NEW.departs_airport_id = NEW.arrives_airport_id THEN
        SIGNAL SQLSTATE '45000'
        SET MESSAGE_TEXT = 'Departure and arrival airports must be different.';
    END IF;
END$$

DELIMITER ;

CREATE TABLE FlightInstance(
    airline_id CHAR(2),
    flight_no VARCHAR(20),
    flight_date DATE,
    instance_status VARCHAR(20) NOT NULL,
    PRIMARY KEY (airline_id, flight_no, flight_date),
    FOREIGN KEY (airline_id, flight_no) REFERENCES Flight(airline_id, flight_no)
        ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT chk_instance_status CHECK (instance_status IN ('SCHEDULED', 'FULL', 'CANCELLED'))
);

CREATE TABLE Ticket(
    ticket_no VARCHAR(20) PRIMARY KEY,
    purchase_datetime DATETIME NOT NULL,
    ticket_type VARCHAR(20) NOT NULL,
    ticket_status VARCHAR(20) NOT NULL,
    total_fare DECIMAL(10,2) NOT NULL,
    booking_fee DECIMAL(10,2) NOT NULL,
    flexible_flag BOOLEAN NOT NULL DEFAULT FALSE,
    customer_id VARCHAR(20) NOT NULL,
    FOREIGN KEY (customer_id) REFERENCES Customer(customer_id)
        ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT chk_ticket_type CHECK (ticket_type IN ('ONE_WAY', 'ROUND_TRIP')),
    CONSTRAINT chk_ticket_status CHECK (ticket_status IN ('PURCHASED', 'CANCELLED')),
    CONSTRAINT chk_ticket_money CHECK (total_fare >= 0 AND booking_fee >= 0)
);

CREATE TABLE TicketSegment(
    ticket_no VARCHAR(20),
    segment_no INT,
    seat_no VARCHAR(10),
    special_meal VARCHAR(30),
    class VARCHAR(20) NOT NULL,
    leg_status VARCHAR(20) NOT NULL,
    airline_id CHAR(2) NOT NULL,
    flight_no VARCHAR(20) NOT NULL,
    flight_date DATE NOT NULL,
    PRIMARY KEY (ticket_no, segment_no),
    FOREIGN KEY (ticket_no) REFERENCES Ticket(ticket_no)
        ON DELETE CASCADE ON UPDATE CASCADE,
    FOREIGN KEY (airline_id, flight_no, flight_date) REFERENCES FlightInstance(airline_id, flight_no, flight_date)
        ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT chk_segment_no_positive CHECK (segment_no > 0),
    CONSTRAINT chk_class CHECK (class IN ('ECONOMY', 'BUSINESS', 'FIRST')),
    CONSTRAINT chk_leg_status CHECK (leg_status IN ('BOOKED', 'CANCELLED'))
);

CREATE TABLE Waitlisted(
    customer_id VARCHAR(20),
    airline_id CHAR(2),
    flight_no VARCHAR(20),
    flight_date DATE,
    time DATETIME NOT NULL,
    position INT NOT NULL,
    PRIMARY KEY (customer_id, airline_id, flight_no, flight_date),
    FOREIGN KEY (customer_id) REFERENCES Customer(customer_id)
        ON DELETE CASCADE ON UPDATE CASCADE,
    FOREIGN KEY (airline_id, flight_no, flight_date) REFERENCES FlightInstance(airline_id, flight_no, flight_date)
        ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT chk_waitlist_position CHECK (position > 0)
);

CREATE TABLE Question(
    question_id VARCHAR(20) PRIMARY KEY,
    customer_id VARCHAR(20) NOT NULL,
    subject VARCHAR(100) NOT NULL,
    body TEXT NOT NULL,
    posted_at DATETIME NOT NULL,
    answer_text TEXT,
    answered_by VARCHAR(20),
    answered_at DATETIME,
    FOREIGN KEY (customer_id) REFERENCES Customer(customer_id)
        ON DELETE CASCADE ON UPDATE CASCADE,
    FOREIGN KEY (answered_by) REFERENCES Employee(employee_id)
        ON DELETE SET NULL ON UPDATE CASCADE
);

CREATE TABLE Notification(
    notification_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    customer_id VARCHAR(20) NOT NULL,
    message VARCHAR(500) NOT NULL,
    created_at DATETIME NOT NULL,
    is_read BOOLEAN NOT NULL DEFAULT FALSE,
    FOREIGN KEY (customer_id) REFERENCES Customer(customer_id)
        ON DELETE CASCADE ON UPDATE CASCADE
);