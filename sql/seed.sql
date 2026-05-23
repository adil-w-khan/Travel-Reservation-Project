USE travel_reservation_system;

-- AIRLINES
INSERT INTO Airline VALUES
('AA', 'American Airlines'),
('UA', 'United Airlines'),
('DL', 'Delta Air Lines'),
('BA', 'British Airways');


-- AIRPORTS
INSERT INTO Airport VALUES
('JFK', 'John F. Kennedy International', 'New York',    'USA'),
('EWR', 'Newark Liberty International',  'Newark',      'USA'),
('LGA', 'LaGuardia Airport',             'New York',    'USA'),
('LAX', 'Los Angeles International',     'Los Angeles', 'USA'),
('ORD', 'O''Hare International',         'Chicago',     'USA'),
('ATL', 'Hartsfield-Jackson',            'Atlanta',     'USA'),
('LHR', 'Heathrow Airport',              'London',      'UK'),
('CDG', 'Charles de Gaulle',             'Paris',       'France'),
('NRT', 'Narita International',          'Tokyo',       'Japan');


-- CUSTOMRS
INSERT INTO Customer VALUES
('C001', 'Alice', 'Brown',  '5551112222', 'alice@example.com'),
('C002', 'Brian', 'Chen',   '5552223333', 'brian@example.com'),
('C003', 'Carol', 'Davis',  '5553334445', 'carol@example.com'),
('C004', 'Diana', 'Evans',  '5554445556', 'diana@example.com'),
('C005', 'Frank', 'Gomez',  '5555556667', 'frank@example.com');


-- EMPLOYEES (with login credential)
INSERT INTO Employee VALUES
('E001', 'Nina',  'Admin', '5559990001', 'nina.admin@example.com', 'ADMIN',        'admin1', 'admin123'),
('E002', 'Ryan',  'Rep',   '5559990002', 'ryan.rep@example.com',   'CUSTOMER_REP', 'rep1',   'rep123'),
('E003', 'Sarah', 'Rep',   '5559990003', 'sarah.rep@example.com',  'CUSTOMER_REP', 'rep2',   'rep123');

INSERT INTO Admin VALUES ('E001');
INSERT INTO CustomerRep VALUES ('E002'), ('E003');


-- CUSTOMER ACCOUNTS (login credentials)
INSERT INTO Account VALUES
('A001', 'alice_b', 'pass123', 'C001'),
('A002', 'brian_c', 'pass123', 'C002'),
('A003', 'carol_d', 'pass123', 'C003'),
('A004', 'diana_e', 'pass123', 'C004'),
('A005', 'frank_g', 'pass123', 'C005');


-- AIRCRAFT
-- AC100 is intentionally tiny (3 seats) so we can fill it for the waitlist + cancel-and-alert demo.
INSERT INTO Aircraft VALUES
('AC100', 'AA', 'Boeing 737 Mini',   3),
('AC101', 'AA', 'Boeing 737-800',   50),
('AC102', 'AA', 'Boeing 777-200',  120),
('AC200', 'UA', 'Airbus A320',      60),
('AC201', 'UA', 'Boeing 787-9',     80),
('AC300', 'DL', 'Airbus A330-300', 100),
('AC400', 'BA', 'Boeing 777-300',  120);


-- AIRLINE / AIRPORT OPERATIONS
INSERT INTO OperatesAt VALUES
('AA','JFK'),('AA','EWR'),('AA','LGA'),('AA','LAX'),('AA','ORD'),('AA','LHR'),
('UA','EWR'),('UA','ORD'),('UA','LAX'),('UA','LHR'),
('DL','JFK'),('DL','LAX'),('DL','ATL'),('DL','EWR'),('DL','CDG'),
('BA','JFK'),('BA','LHR'),('BA','CDG');

-- FLIGHTS
-- Multiple options on EWR<->LAX so sort/filter by price, time and airline are all meaningful in the demo.
INSERT INTO Flight VALUES
-- EWR -> LAX (4 different options including the tiny AA999)
('AA','101','11:00:00','DOMESTIC',     '08:00:00','DAILY',       'AC101','EWR','LAX', 350.00),
('UA','201','12:30:00','DOMESTIC',     '09:30:00','DAILY',       'AC200','EWR','LAX', 280.00),
('DL','301','17:00:00','DOMESTIC',     '14:00:00','DAILY',       'AC300','EWR','LAX', 310.00),
('AA','999','09:00:00','DOMESTIC',     '06:00:00','DAILY',       'AC100','EWR','LAX', 420.00),

-- LAX -> EWR (return for round-trip demo)
('AA','102','21:00:00','DOMESTIC',     '13:00:00','DAILY',       'AC101','LAX','EWR', 360.00),
('UA','202','02:00:00','DOMESTIC',     '18:00:00','DAILY',       'AC200','LAX','EWR', 290.00),

-- 1-stop EWR -> LAX via ORD
('UA','210','10:00:00','DOMESTIC',     '08:30:00','DAILY',       'AC200','EWR','ORD', 180.00),
('UA','220','13:00:00','DOMESTIC',     '11:00:00','DAILY',       'AC201','ORD','LAX', 220.00),

-- International (one-way and return)
('BA','401','22:00:00','INTERNATIONAL','10:00:00','DAILY',       'AC400','JFK','LHR', 750.00),
('BA','402','13:00:00','INTERNATIONAL','08:00:00','DAILY',       'AC400','LHR','JFK', 720.00),
('UA','250','22:30:00','INTERNATIONAL','10:30:00','TUE,THU,SAT', 'AC201','EWR','LHR', 780.00),
('BA','403','12:30:00','INTERNATIONAL','11:00:00','DAILY',       'AC400','LHR','CDG', 180.00),

-- More EWR routes (so 'flights for airport EWR' returns a rich list)
('AA','120','10:30:00','DOMESTIC',     '09:00:00','DAILY',       'AC101','EWR','ORD', 160.00),
('DL','450','14:00:00','DOMESTIC',     '11:30:00','DAILY',       'AC300','EWR','ATL', 220.00),

-- A few more for variety
('AA','110','12:00:00','DOMESTIC',     '09:00:00','DAILY',       'AC102','JFK','LAX', 380.00),
('DL','410','16:00:00','DOMESTIC',     '13:00:00','DAILY',       'AC300','ATL','LAX', 270.00);

-- FLIGHT INSTANCES
-- Reference date for the demo: 2026-05-10.
-- Flex window (+/- 3 days): 2026-05-07 .. 2026-05-13.
-- Past dates exist for past-reservation and sales-report demos.
INSERT INTO FlightInstance VALUES
-- Past instances (used by 'past reservations' + sales report)
('AA','101','2026-03-15','SCHEDULED'),
('AA','101','2026-04-15','SCHEDULED'),
('AA','101','2026-04-20','SCHEDULED'),
('DL','301','2026-04-12','SCHEDULED'),
('BA','401','2026-04-01','SCHEDULED'),
('BA','401','2026-04-05','SCHEDULED'),
('UA','250','2026-04-10','SCHEDULED'),

-- Flex window 2026-05-07 .. 2026-05-13 (so flexible-date search returns 7 days)
('AA','101','2026-05-07','SCHEDULED'),
('AA','101','2026-05-08','SCHEDULED'),
('AA','101','2026-05-09','SCHEDULED'),
('AA','101','2026-05-10','SCHEDULED'),
('AA','101','2026-05-11','SCHEDULED'),
('AA','101','2026-05-12','SCHEDULED'),
('AA','101','2026-05-13','SCHEDULED'),
('UA','201','2026-05-09','SCHEDULED'),
('UA','201','2026-05-10','SCHEDULED'),
('UA','201','2026-05-11','SCHEDULED'),
('DL','301','2026-05-10','SCHEDULED'),

-- Tiny plane: exactly 3 seats sold below -> instance is FULL on this date
('AA','999','2026-05-10','SCHEDULED'),

-- Round-trip return instances around 2026-05-17
('AA','102','2026-05-17','SCHEDULED'),
('UA','202','2026-05-17','SCHEDULED'),

-- 1-stop flights both legs on 2026-05-10
('UA','210','2026-05-10','SCHEDULED'),
('UA','220','2026-05-10','SCHEDULED'),

-- Other upcoming instances
('BA','401','2026-05-15','SCHEDULED'),
('BA','402','2026-05-22','SCHEDULED'),
('AA','120','2026-05-10','SCHEDULED'),
('UA','250','2026-05-15','SCHEDULED'),
('AA','101','2026-05-20','SCHEDULED'),
('DL','450','2026-05-10','SCHEDULED');


-- TICKETS
-- A mix of past + upcoming, economy + business + first, so the demo can show: history views, sales report, revenue reports, top-customer, and business-class cancellation.
INSERT INTO Ticket VALUES
-- Alice (C001) - the eventual top customer by revenue
('T1001','2026-03-10 10:00:00','ONE_WAY',   'PURCHASED',  350.00, 25.00, FALSE, 'C001'),
('T1002','2026-04-22 09:00:00','ROUND_TRIP','PURCHASED', 1400.00, 50.00, FALSE, 'C001'),
('T1009','2026-04-05 11:00:00','ONE_WAY',   'PURCHASED',  750.00, 30.00, FALSE, 'C001'),
('T1010','2026-04-15 09:00:00','ONE_WAY',   'PURCHASED',  700.00, 30.00, FALSE, 'C001'),
('T1016','2026-04-08 10:00:00','ONE_WAY',   'PURCHASED', 2000.00, 50.00, FALSE, 'C001'),
-- Brian (C002)
('T1003','2026-04-01 11:00:00','ONE_WAY',   'PURCHASED', 1500.00, 30.00, FALSE, 'C002'),
('T1004','2026-04-22 12:00:00','ONE_WAY',   'PURCHASED', 2500.00, 50.00, FALSE, 'C002'),
-- Carol (C003)
('T1005','2026-04-12 09:30:00','ONE_WAY',   'PURCHASED',  310.00, 20.00, FALSE, 'C003'),
('T1006','2026-04-22 14:00:00','ONE_WAY',   'PURCHASED',  160.00, 15.00, FALSE, 'C003'),
('T1012','2026-04-22 17:00:00','ONE_WAY',   'PURCHASED',  350.00, 25.00, FALSE, 'C003'),
-- Diana (C004)
('T1007','2026-04-08 10:00:00','ONE_WAY',   'PURCHASED',  780.00, 30.00, FALSE, 'C004'),
('T1008','2026-04-22 15:00:00','ONE_WAY',   'PURCHASED', 1200.00, 40.00, FALSE, 'C004'),
-- Frank (C005)
('T1011','2026-04-22 16:00:00','ONE_WAY',   'PURCHASED',  280.00, 20.00, FALSE, 'C005'),

-- Three tickets that fill AA999 on 2026-05-10 (capacity = 3)
-- T1013 is FIRST class, so it can be cancelled in the demo to free a seat.
('T1013','2026-04-23 09:00:00','ONE_WAY',   'PURCHASED', 1000.00, 40.00, FALSE, 'C005'),
('T1014','2026-04-23 09:05:00','ONE_WAY',   'PURCHASED',  420.00, 25.00, FALSE, 'C003'),
('T1015','2026-04-23 09:10:00','ONE_WAY',   'PURCHASED',  420.00, 25.00, FALSE, 'C004');

-- TICKET SEGMENTS
INSERT INTO TicketSegment VALUES
-- Alice
('T1001', 1, '12A', 'VEGETARIAN', 'ECONOMY',  'BOOKED', 'AA', '101', '2026-03-15'),
('T1002', 1, '3A',  'VEGETARIAN', 'BUSINESS', 'BOOKED', 'AA', '101', '2026-05-10'),
('T1002', 2, '3A',  'VEGETARIAN', 'BUSINESS', 'BOOKED', 'AA', '102', '2026-05-17'),
('T1009', 1, '21C', 'NONE',       'ECONOMY',  'BOOKED', 'BA', '401', '2026-04-05'),
('T1010', 1, '4B',  'VEGETARIAN', 'BUSINESS', 'BOOKED', 'AA', '101', '2026-04-20'),
('T1016', 1, '1A',  'NONE',       'FIRST',    'BOOKED', 'BA', '401', '2026-04-05'),
-- Brian
('T1003', 1, '5B',  'HALAL',      'BUSINESS', 'BOOKED', 'BA', '401', '2026-04-01'),
('T1004', 1, '1A',  'HALAL',      'FIRST',    'BOOKED', 'BA', '401', '2026-05-15'),
-- Carol
('T1005', 1, '18D', 'NONE',       'ECONOMY',  'BOOKED', 'DL', '301', '2026-04-12'),
('T1006', 1, '14C', 'NONE',       'ECONOMY',  'BOOKED', 'AA', '120', '2026-05-10'),
('T1012', 1, '20A', 'NONE',       'ECONOMY',  'BOOKED', 'AA', '101', '2026-05-20'),
-- Diana
('T1007', 1, '6A',  'KOSHER',     'BUSINESS', 'BOOKED', 'UA', '250', '2026-04-10'),
('T1008', 1, '2B',  'NONE',       'FIRST',    'BOOKED', 'AA', '101', '2026-05-12'),
-- Frank
('T1011', 1, '15F', 'NONE',       'ECONOMY',  'BOOKED', 'UA', '201', '2026-05-09'),
-- The three that fill AA999 on 2026-05-10
('T1013', 1, '1A',  'NONE',       'FIRST',    'BOOKED', 'AA', '999', '2026-05-10'),
('T1014', 1, '2B',  'NONE',       'ECONOMY',  'BOOKED', 'AA', '999', '2026-05-10'),
('T1015', 1, '3C',  'NONE',       'ECONOMY',  'BOOKED', 'AA', '999', '2026-05-10');


-- WAITLIST
-- Brian is waitlisted on AA999 2026-05-10. When Frank's FIRST-class ticket T1013 is cancelled in the demo, Brian gets a Notification.
INSERT INTO Waitlisted VALUES
('C002', 'AA', '999', '2026-05-10', '2026-04-23 10:30:00', 1);


-- QUESTIONS
-- 3 already-answred (browse + keyword search demo), 2 unanswered
INSERT INTO Question VALUES
('Q0001', 'C001', 'Baggage allowance',
 'What is the carry-on bag limit on international flights?',
 '2026-04-22 09:00:00',
 'On international flights, you may bring 1 personal item plus 1 cabin bag up to 22 lbs.',
 'E002', '2026-04-22 11:00:00'),

('Q0002', 'C003', 'Pet policy',
 'Can I bring my small dog in the cabin on a domestic flight?',
 '2026-04-22 13:00:00',
 'Yes, small pets in an approved carrier are allowed in the cabin for a $125 fee on domestic flights.',
 'E002', '2026-04-22 15:30:00'),

('Q0003', 'C002', 'Visa requirements for UK travel',
 'Do US citizens need a visa to fly into London Heathrow for tourism?',
 '2026-04-22 17:00:00',
 'US citizens do not need a visa for stays under 6 months for tourism in the UK.',
 'E003', '2026-04-23 08:00:00'),

('Q0004', 'C004', 'Lost luggage',
 'My bag never showed up at baggage claim. What do I do?',
 '2026-04-23 11:00:00',
 NULL, NULL, NULL),

('Q0005', 'C005', 'Refund policy',
 'How do I request a refund for a cancelled business-class ticket?',
 '2026-04-23 14:30:00',
 NULL, NULL, NULL);