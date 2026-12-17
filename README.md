# SkyNet

Airline seat booking system with overbooking and a standby list. Made for the Programming in Java (25CSE0202) project, Continuous Evaluations 1 and 2.

## About the project

Airlines sell a few more tickets than the number of seats because some passengers never turn up. If everyone does turn up, someone has to be moved to standby, and when a ticket is cancelled the free seat has to go to the right person.

In SkyNet many passengers can book the same flight at the same time without two people getting the same seat. When a flight is full, passengers go on a standby list. The list is ordered by loyalty tier, then fare class, then booking time. Cancelling a ticket refunds 90% of the fare and gives the seat to the first person on the standby list who can pay for it.

## Features

- Three roles, each with its own menu: a demo passenger, the airport booking counter, and an admin with every right
- Add flights and register passengers (some sample data is loaded at the start)
- Book a ticket: confirmed, standby if the flight is full, or rejected if standby is full too
- Last 20% of the seats cost 20% more
- Seat selection: booking shows a seat map (A to F, six seats per row) with available, booked and blocked seats, and the seat type (window, aisle or middle). The admin can block a seat so it cannot be sold.
- Cancel a ticket with a 90% refund and standby promotion
- Standby list and gate boarding order
- Find, update and delete passengers
- Thread lifecycle demo showing all six thread states
- Flight monitor running as a daemon thread

Added for CE2:

- Booking counters: travel agent threads (producers) and booking counter threads (consumers) share a bounded queue built with `wait()` and `notifyAll()`
- MySQL database through JDBC, used by all the normal menu options: data is loaded from MySQL at the start, every booking, cancellation or wallet change is saved in one transaction, bookings are shown with a JOIN, and there is a SQL injection demo (Statement vs PreparedStatement)
- Reports built with lambdas and streams: filter, map, distinct, sorted, limit, skip, grouping, a fare calculator with a custom functional interface, and a lazy evaluation demo
- Generic classes and methods: `Pair<A, B>`, `BoundedBuffer<T>`, `CrudDao<T, K>`, and wildcard helpers
- Print a boarding pass: it is written to a text file with `FileWriter` and read back with `FileReader`

## How to run

You need JDK 11 or newer. The MySQL JDBC driver is already in `lib/`.

Windows: double-click `run.bat`, or run it from a terminal. Linux or macOS: `./run.sh`.

Both scripts compile everything into `out/` and start the app with the driver on the classpath. To do it by hand:

```
javac -encoding UTF-8 -d out $(find src -name "*.java")
java -cp "out:lib/*" com.skynet.Main
```

On Windows PowerShell:

```
javac -encoding UTF-8 -d out (Get-ChildItem -Recurse src -Filter *.java).FullName
java -cp "out;lib/*" com.skynet.Main
```

### Database setup

1. Install MySQL 8 and make sure the server is running.
2. Copy `db.properties.example` to `db.properties`.
3. Put your MySQL user and password in `db.properties`.

The `skynet` database and its tables are created automatically the first time you connect, and the sample data is saved in them. After that the app always starts with the data that is in MySQL. To start again with fresh sample data, run `DROP DATABASE skynet;` in MySQL and restart the app.

`db.properties` is in `.gitignore`, so your password is not committed.

If MySQL is not available the app still runs with sample data in memory, but nothing is saved. Start MySQL and restart the app to save again.

## Roles

The app starts by asking who is using it. There are no logins.

```
 1. Passenger
 2. Booking counter
 3. Admin
```

Passenger mode first asks for a passenger ID (for example P101) and then opens that passenger's own menu. Each role has a fixed set of permissions (`Role` and `Permission` enums), and every menu option checks its permission before it runs. The passenger can only see and change their own tickets and wallet.

| Passenger | Booking counter | Admin (everything) |
|---|---|---|
| 1. View flights | 1. View flights | 1. View flights |
| 2. Book a ticket (choose a seat) | 2. Register passenger | 2. Add flight |
| 3. My bookings | 3. Find passenger by ID | 3. Block or unblock a seat |
| 4. Cancel my ticket | 4. View passenger accounts | 4. Register passenger |
| 5. Print my boarding pass | 5. Book ticket (choose a seat) | 5. View passenger accounts |
| 6. My account | 6. Cancel ticket | 6. Find passenger by ID |
| 7. Add money to my wallet | 7. View bookings | 7. Update passenger wallet |
| | 8. Find ticket's flight | 8. Add money to a wallet |
| | 9. View standby list | 9. Delete passenger |
| | 10. Gate boarding order | 10. Search passenger by name |
| | 11. Print boarding pass | 11. Book ticket |
| | 12. Add money to a wallet | 12. Cancel ticket |
| |  | 13. View bookings |
| |  | 14. Find ticket's flight |
| |  | 15. View standby list |
| |  | 16. Gate boarding order |
| |  | 17. Print boarding pass |
| |  | 18. Last activity |
| |  | 19. Reports menu |
| |  | 20. Booking counters |
| |  | 21. Flight monitor |
| |  | 22. Thread lifecycle demo |

## Folder structure

```
src/com/skynet
    enums         LoyaltyTier, FareClass, TicketStatus, SeatStatus, Role, Permission
    model         Passenger, Flight, Ticket, BookingRequest, SeatLayout
    exception     FlightOverbookedException, InsufficientWalletBalanceException, DatabaseException,
                  AccessDeniedException
    security      Session
    repository    InMemoryAirlineStore, JdbcAirlineStore
    service       TicketPriorityComparator, BookingAndGateService, FlightReportService, FareRule
    concurrency   ThreadLifecycleDemo, FlightMonitoringDaemon, BoundedBuffer, BookingCounterSimulation
    db            DatabaseConnection, SchemaManager, CrudDao, FlightDao, PassengerDao, TicketDao, BookingRecord
    io            BoardingPassPrinter
    util          Pair, CollectionUtils
    ui            ConsoleInput, RoleMenu, AirlineActions, SeatMapPrinter, DatabaseOptions, ReportMenu
    Main.java
lib               mysql-connector-j (MySQL JDBC driver)
db.properties.example
run.bat, run.sh
```

The app creates `data/boarding-passes` when you print a boarding pass.

| Class | What it does |
|---|---|
| LoyaltyTier | VIP, PLATINUM, GOLD, SILVER with a rank |
| FareClass | ECONOMY, BUSINESS, FIRST with a rank and price multiplier |
| TicketStatus | CONFIRMED, STANDBY, CANCELLED |
| Role, Permission | the three roles and what each one is allowed to do |
| Session | the chosen role (and the passenger, in passenger mode); checks permissions |
| SeatStatus, SeatLayout | seat numbers (A1 to F1, A2 ...), seat types, and AVAILABLE / BOOKED / BLOCKED |
| SeatMapPrinter | draws the seat map when booking |
| AccessDeniedException | thrown when a role tries something it is not allowed to do |
| Passenger | passenger details and wallet |
| Flight | route, seats and seat booking |
| Ticket | one booking, sorted by ticket number (booking order) |
| FlightOverbookedException | thrown when no seat and no standby place is left |
| InsufficientWalletBalanceException | thrown when the wallet does not have enough money |
| DatabaseException | thrown when MySQL cannot be reached or rejects a change |
| InMemoryAirlineStore | keeps flights, passengers and tickets in collections |
| JdbcAirlineStore | extends InMemoryAirlineStore, loads the data from MySQL and saves every change in a transaction |
| TicketPriorityComparator | decides the order of the standby list |
| BookingAndGateService | booking, cancellation, refunds, standby and boarding |
| ThreadLifecycleDemo | thread states, sleep, join and interrupt |
| FlightMonitoringDaemon | background thread that shows free seats |
| Main | start screen (choose a role) and sample data |
| RoleMenu | builds the menu for the chosen role and checks permissions |
| AirlineActions | what each menu option does; the passenger is limited to their own data |
| BookingRequest | one booking request passed from an agent to a counter |
| BoundedBuffer&lt;T&gt; | fixed-size queue; `put()` waits when full, `take()` waits when empty |
| BookingCounterSimulation | travel agents (producers) and booking counters (consumers) |
| DatabaseConnection | reads `db.properties`, loads the driver, opens connections with `DriverManager` |
| SchemaManager | creates the tables with `Statement` |
| CrudDao&lt;T, K&gt; | generic CRUD interface |
| FlightDao, PassengerDao, TicketDao | SQL with `PreparedStatement`, maps `ResultSet` rows to Java objects |
| BookingRecord | one row of the JOIN report |
| FlightReportService, FareRule | stream reports and a custom functional interface for fare rules |
| Pair&lt;A, B&gt;, CollectionUtils | generic class and generic methods with wildcards |
| BoardingPassPrinter | writes and reads boarding passes with `FileWriter` and `FileReader` |
| DatabaseOptions | loads the data at start-up, bookings report and name search |
| ConsoleInput, ReportMenu | console input and the reports sub-menu |

## Java topics used

| Topic | Where |
|---|---|
| Classes, constructors, encapsulation | model classes |
| Inheritance and interfaces | custom exceptions, FlightMonitoringDaemon extends Thread, Runnable, Comparable, Comparator |
| Enums | enums package |
| Strings, StringBuilder, wrapper classes | Main, FlightMonitoringDaemon |
| Custom exceptions, try / catch / finally, multi-catch | exception package, BookingAndGateService, Main |
| ArrayList, HashMap, LinkedHashMap, TreeMap | InMemoryAirlineStore |
| Iterator and ListIterator | InMemoryAirlineStore |
| Queue, Deque, PriorityQueue | BookingAndGateService |
| Comparable, Comparator, Collections.sort | Ticket, TicketPriorityComparator, BookingAndGateService |
| Thread, Runnable, start(), run() | BookingCounterSimulation, ThreadLifecycleDemo, FlightMonitoringDaemon |
| sleep(), join(), interrupt() | ThreadLifecycleDemo, FlightMonitoringDaemon |
| Thread states, daemon threads, priorities | ThreadLifecycleDemo, FlightMonitoringDaemon |
| synchronized block and critical section | Flight |
| synchronized methods and intrinsic locks | Passenger, Flight, BookingAndGateService |
| volatile | ThreadLifecycleDemo, FlightMonitoringDaemon |

## CE2 topics (lectures 16 to 31)

| Lecture | Topic | Where | Menu |
|---|---|---|---|
| 15-16 | `wait()`, `notifyAll()`, guarded blocks, producer-consumer | BoundedBuffer, BookingCounterSimulation | Admin 20 |
| 17-18 | JDBC architecture, driver, URL, `DriverManager`, `Connection` | DatabaseConnection, JdbcAirlineStore | at start-up |
| 19 | `Statement` and `PreparedStatement`, `executeQuery()`, `executeUpdate()`, parameter binding, secure SQL, transactions, try-with-resources | SchemaManager, all DAOs, JdbcAirlineStore, DatabaseOptions | Counter 5, 6; Admin 2, 3, 4, 10 |
| 20 | CRUD, `ResultSet` cursor, typed getters, mapping rows to objects | CrudDao, FlightDao, PassengerDao, TicketDao | Admin 1, 5, 6, 7, 9, 13 |
| 21-22 | Lambdas, functional interfaces (`Predicate`, `Function`, `Consumer`, `Supplier`, `BiFunction`, `UnaryOperator`, custom `FareRule`), method references | FlightReportService, ReportMenu | Admin 19 → 7, 8 |
| 23 | Stream pipelines, laziness, `filter()`, `map()`, `sorted()`, `distinct()`, `limit()`, `skip()` | FlightReportService | Admin 19 → 1 to 6, 9 |
| 24 | Generic classes and methods, diamond operator, bounded types, wildcards | Pair, BoundedBuffer, CrudDao, CollectionUtils | Admin 19 → 10 |
| 25 | Character streams, `FileReader`, `FileWriter` | BoardingPassPrinter | Passenger 5, Counter 11 |

### Suggested demo order

1. **Passenger** (enter P101): book a ticket (2) and pick a seat from the map, see My bookings (3), print the boarding pass (5). Try to cancel another passenger's ticket (4) to show it is refused.
2. **Booking counter**: book for another passenger (5), cancel (6), standby list (9) and boarding order (10).
3. **Admin**: block a seat (3) and show it as BLOCKED in the seat map, booking counters (20) for producer-consumer, View bookings (13) for the JOIN report, CRUD on passengers (4 to 9), Search by name (10) with `x' OR '1'='1`, then the Reports menu (19) options 1 to 10.

## Team

| Name | Branch | Work |
|---|---|---|
| Shivansh | skynet-shiva | project setup, TicketPriorityComparator, BookingAndGateService, Main (booking options), README |
| Aashna | skynet-aashna | Flight, Ticket, InMemoryAirlineStore, ThreadLifecycleDemo |
| Aditya Sharma | skynet-as | enums, exceptions, Passenger |
| Aditya Gupta | skynet-ag | FlightMonitoringDaemon, Main (menu and thread options) |
