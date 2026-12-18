# SkyNet

Airline reservation system with flight times, dynamic fares, seat selection, overbooking and a standby list. Made for the Programming in Java (25CSE0202) project, Continuous Evaluations 1 and 2.

## About the project

Airlines sell more tickets than they have seats because some passengers never turn up. When a flight is full, SkyNet puts new passengers on a standby list. The list is ordered by loyalty tier, then travel class, then booking time. If someone cancels, they get 90% of the fare back and their seat goes to the best standby passenger who can pay for it.

Many booking counters can sell seats on the same flight at the same time without selling one seat twice.

## Features

- **Arrow-key menus** (JLine): move with Up/Down, Enter to select, Esc to go back. Typing the number still works, and IDE consoles fall back to numbered lists.
- **Pages of 10**: long lists show 10 rows a page. Left/Right or `n`/`p` change the page.
- **All times in IST**, whatever the computer's own time zone is.
- **Live departures board** for staff, with a clock that ticks every second, delays and status: On time, Delayed, Boarding, Departed, Landed or Cancelled.
- **My flight status** for passengers: only their own upcoming flights, with live times and status.
- **Search and book** by from, to and date, each picked from a list.
- **Group booking**: one booking for 1 to 9 travellers. The passenger who books pays for everyone at one fixed price per person, and each traveller gets their own ticket and seat. If too few seats are free, the rest join the standby list. Seats, money and standby room are checked for the whole group first, so a group is either booked fully or not at all. A traveller name can hold only one ticket on a flight, whoever paid for it. Names use letters only. Staff see every group as a tree: who booked, then each traveller.
- **Seat map**: every plane has 60 seats, rows 1 to 10 with seats A-F and one aisle between C and D. Move over the cabin with the arrow keys, or type a seat. `W`, `M` and `A` jump to the first free window, middle or aisle seat. Seats already picked for your group show as `[GR]`.
- **15-minute seat hold**: a chosen seat is held for that passenger and shows as `[HH]` to everyone else, also across copies of the app sharing one MySQL database.
- **Dynamic fares**, shown step by step before you pay:
  - class (Economy x1, Business x2, First x3)
  - +20% when few seats are left
  - +25% in the last 24 hours, +10% within 3 days
  - -10% a week ahead, -15% two weeks ahead
  - loyalty discount
- **Earned loyalty tiers**: SILVER, then GOLD from Rs.20,000 spent, PLATINUM from Rs.50,000 and VIP from Rs.1,00,000. Discounts are 0%, 5%, 7% and 10%. Refunds lower the amount spent.
- **Standby list**, capped at 10% of the seats (at least 3), with automatic promotion when a seat frees up or a waiting passenger adds money. Standby tickets end when boarding starts.
- **Cancellations**, one traveller at a time:
  - 90% refund up to 24 hours before departure
  - 50% refund in the last 24 hours
  - no cancelling once boarding starts
  - when the airline cancels a flight, everyone gets a full refund
- **Boarding pass** saved as a text file. All bookings can be exported to CSV and read back.
- **Bulk booking from a file**: a reader thread feeds two booking counters through a bounded queue (`samples/bulk-booking.csv`).
- **Three roles** with their own menus: Passenger, Booking counter and Admin.
- **MySQL storage through JDBC**, with every change saved in a transaction. Without MySQL the app still runs in memory. Run one copy of the app per database when booking (seat holds are shared, tickets are read at start-up).

## How to run

You need JDK 11 or newer. The MySQL driver and JLine are already in `lib/`. Use Windows Terminal, PowerShell or cmd for arrow keys.

On Windows, double-click `run.bat` or run it from a terminal. On Linux or macOS, run `./run.sh`.

By hand (PowerShell):

```
javac --release 11 -encoding UTF-8 -cp "lib/*" -d out (Get-ChildItem -Recurse src -Filter *.java).FullName
java -cp "out;lib/*" com.skynet.Main
```

### Setting up on a new computer

1. Install a JDK, version 11 or newer, and check it in a terminal:
   ```
   java -version
   javac -version
   ```
2. Get the code:
   ```
   git clone https://github.com/eshivansh/SkyNet.git
   cd SkyNet
   ```
3. Install MySQL 8 (MySQL Installer, "Server only" is enough) and make sure the MySQL80 service is running.
4. Open `db.properties` and write your MySQL root password after `db.password=`. Leave it empty if root has no password.
5. Run `run.bat` (Windows) or `./run.sh` (Linux or macOS). Use Windows Terminal, PowerShell or cmd for arrow keys.
6. The first run creates the `skynet` database, its tables and the sample data. The title shows `(MySQL)` when it is connected and `(no database)` when it runs in memory.

Keep your password out of git. After step 4, run this once so git ignores your change to the file:
```
git update-index --skip-worktree db.properties
```

The sample flights are dated from the day the database is first created. To start again with fresh dates, run `DROP DATABASE skynet;` in MySQL and start the app. Each computer has its own database, so bookings are not shared between teammates.

## Roles

| Passenger | Booking counter | Admin |
|---|---|---|
| My flight status | Live departures board | Everything the counter can do |
| Search and book, group booking | Book or cancel for any passenger | Add, delay or cancel flights |
| My tickets, cancel, boarding pass | Bookings, standby list, gate boarding order | Delete passengers, reports, CSV export |
| Account and tier, add money | Register passengers, wallets | Bulk booking from a file, recent activity |

A passenger's menu only ever gets that one passenger's own data.

## Folder structure

```
src/com/skynet/
  Main.java              start screen, loads MySQL or sample data
  enums/                 FareClass, LoyaltyTier, TicketStatus, FlightStatus
  model/                 Flight, Passenger, Ticket, SeatLayout, SeatHold, BookingRequest
  exception/             FlightOverbookedException, InsufficientWalletBalanceException, DatabaseException
  repository/            InMemoryAirlineStore, JdbcAirlineStore (extends it and saves to MySQL)
  db/                    DatabaseConnection, SchemaManager, FlightDao, PassengerDao, TicketDao, BookingRecord
  service/               BookingAndGateService (all rules), TicketPriorityComparator, SampleData
  concurrency/           FlightMonitoringDaemon, BulkBookingProcessor, BoundedBuffer
  io/                    TicketFiles (boarding pass, CSV)
  ui/                    ConsoleInput, PassengerMenu, StaffMenu, ReportMenu, SeatMapPrinter
lib/                     mysql-connector-j, jline
samples/                 bulk-booking.csv
```

## Java topics used

| Topic | Where |
|---|---|
| Classes, encapsulation, inheritance, overriding | models, `JdbcAirlineStore extends InMemoryAirlineStore` |
| Enums with fields and methods | `LoyaltyTier.forSpend`, `FlightStatus`, `FareClass` |
| Checked, unchecked and custom exceptions | `exception/`, multi-catch in the menus |
| Collections | HashMap, TreeMap, LinkedHashMap, ArrayList, PriorityQueue, Deque, Queue, Iterator, ListIterator |
| Comparable and Comparator | `Ticket`, `TicketPriorityComparator` |
| Date and time | `LocalDateTime`, `Duration`, `DateTimeFormatter` for schedules, delays and fares |
| Threads, daemon, priority, interrupt, join | `FlightMonitoringDaemon` (live board) |
| synchronized | service methods, so two counters never sell the same seat |
| wait/notifyAll, producer-consumer | `BoundedBuffer`, `BulkBookingProcessor` |
| ExecutorService, Callable, Future | booking counters in `BulkBookingProcessor` |
| JDBC, PreparedStatement, ResultSet, transactions, JOIN, GROUP BY | `db/`, `JdbcAirlineStore` |
| DatabaseMetaData | `SchemaManager` checks for old tables |
| Lambdas, method references, Predicate, Function | search filters, `ConsoleInput.pick` |
| Streams and Collectors | reports: groupingBy, partitioningBy, summarizingDouble, sorted, limit |
| Generics | `BoundedBuffer<T>`, `pick<T>`, `inTransaction<T>` |
| External library | JLine for raw keyboard input and arrow keys |
| File handling | `TicketFiles`: FileWriter/FileReader, BufferedWriter/BufferedReader |

## Team

| Name | Branch | Work |
|---|---|---|
| Shivansh | skynet-shiva | project setup, TicketPriorityComparator, BookingAndGateService, Main (booking options), README |
| Aashna | skynet-aashna | Flight, Ticket, InMemoryAirlineStore, SeatLayout |
| Aditya Sharma | skynet-as | enums, exceptions, Passenger |
| Aditya Gupta | skynet-ag | FlightMonitoringDaemon, Main (menu and thread options), JDBC, reports |
