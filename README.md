Online Travel Reservation System — Group 18

CS 336 Spring 2026 — Group 18: Adil Khan, Prateek Komarla, Aaman Gafur, Ammar Ghauri.

This project implements an airline-only travel reservation system using:
- MySQL for the database
- Java Swing for the UI
- JDBC for connectivity

## Folder layout

- 'sql/schema.sql' — creates the database, tables, triggers, and constraints
- 'sql/seed.sql' — sample data (Airlines, Airports, Customers, Employees, Aircraft, Flights, etc.)
- 'sql/queries.sql' — reference list of the required project queries
- 'src/com/group18/travel/DBUtil.java' — JDBC connection helper
- 'src/com/group18/travel/Session.java' — holds the logged-in user
- 'src/com/group18/travel/LoginFrame.java' — login screen (entry point of the app)
- 'src/com/group18/travel/TravelService.java' — all DB operations (login, search, reserve, reports, Q&A, etc.)
- 'src/com/group18/travel/TravelReservationApp.java' — main Swing UI, role-based view

## Setup

1. Run the schema and seed
In MySQL Workbench or the 'mysql' shell, execute the files in order:

'''sql
SOURCE /full/path/to/sql/schema.sql;
SOURCE /full/path/to/sql/seed.sql;
'''

2. Configure JDBC credentials
Edit 'src/com/group18/travel/DBUtil.java' and set your MySQL username and password:

'''java
private static final String URL = "jdbc:mysql://localhost:3306/travel_reservation_system";
private static final String USER = "root";
private static final String PASSWORD = "your_password";
'''

3. Add the MySQL Connector/J JAR
Download 'mysql-connector-j-X.X.X.jar' and add it to the project's classpath / build path.

4. Run the application
The entry point is 'TravelReservationApp' (its 'main' opens the login window). You can also run 'LoginFrame' directly.

From the 'src' directory:
'''bash
javac -cp /path/to/mysql-connector-j.jar com/group18/travel/*.java
java  -cp /path/to/mysql-connector-j.jar:. com.group18.travel.TravelReservationApp
'''

Or just hit Run on 'TravelReservationApp.java' in VSCode.

## Login credentials (seeded by 'seed.sql')

Role           Username     Password
Admin             'admin1'  | 'admin123'
Customer Rep       'rep1'   | 'rep123'
Customer (Alice)   'alice_b' | 'pass123'
Customer (Brian)   'brian_c' | 'pass123'
Customer (Frank)    'frank_g' | 'pass123'

## Schema notes

A few additions were made on top of what was submitted in deliverable 1, all consistent with the spec's allowance to "introduce additional attributes and entities where necessary":

- 'Employee.username' / 'Employee.password' — needed for admin and rep login
- 'Flight.base_price' — needed so the Flight search can be sorted/filtered by price
- 'Question' table — supports the "post questions to customer rep" / "browse Q&A" / "reply to user's questions" checklist items.
- 'Notification' table — supports "send an alert to waitlisted customers when a seat opens up". When a business/first-class ticket is cancelled, the head of the corresponding waitlist gets a notification row, viewable from the customer's "Notifications" tab.

The enumerated columns ('role', 'flight_type', 'instance_status', 'ticket_type', 'ticket_status', 'class', 'leg_status') remain 'VARCHAR + CHECK' constraints rather than MySQL 'ENUM' for portability. In the UI, however, they are rendered as 'JComboBox' dropdowns so users can't enter invalid values.

## UX notes

- The single results table at the bottom is sortable by clicking any column header (this is how "sort flights by price / take-off time / landing time / duration" is implemented).
- The "Filter Results" panel applies an in-memory filter to whatever is currently in the results table — no extra DB round-trip per filter change.
- To reserve a flight: search -> click a row in the Results table -> set seat/class/meal -> click "Reserve Selected Row".
- For round-trip: click "Round-Trip" search, reserve an outbound row first (creates the ticket), then select a return row and click "Add Selected as Next Segment".