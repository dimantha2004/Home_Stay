::toc

# 1. Introduction

SmartStay is a medium-sized hotel chain in Sri Lanka. This report documents the design, implementation and testing of the **SmartStay Hotel Booking System**, a desktop application that supports:

- **Administrators:** managing rooms and their availability.
- **Guests:** registering, searching for available rooms, booking, searching and cancelling reservations, and receiving detailed invoices.

The system is written in **Java 17** with a **JavaFX** graphical interface (FXML layouts and CSS styling), uses **MySQL 8** through **JDBC**, and is built with **Maven** in **IntelliJ IDEA**. No framework generates the application classes. Every model, data-access, service and controller class was written by hand, so that the object-oriented design, data structures and algorithms are visible in the source code.

The coursework brief asks for three parts in a single document:

| Part | Brief requirement | Section |
|---|---|---|
| 1 | Class diagram and discussion of key design decisions | Section 4 |
| 2 | Source code demonstrating classes and objects, OOP concepts, data structures and algorithms | Section 5 |
| 3 | A full set of test cases used to validate the system | Section 6 |

Sections 2 and 3 summarise the requirements and the overall design that the three parts rely on. As the brief requires, every class name in the class diagrams is prefixed with the student ID (358842); the source code uses the same classes under ordinary Java names, as Section 4.1 explains. The complete source code of every file is reproduced in Appendix A.

# 2. Requirements analysis

## 2.1 Functional requirements

| ID | Requirement (from the brief) | Implemented in |
|---|---|---|
| FR-A1 | Administrator adds, updates and removes room records | Rooms screen → `358842RoomService.addRoom / updateRoom / removeRoom` |
| FR-A2 | Administrator manages room availability status | Status buttons → `358842RoomService.changeStatus` |
| FR-A3 | Administrator views all room records | Rooms table (with filters) → `findAllRooms`, `filterRooms` |
| FR-G1 | Guest registers (NIC/Passport, full name, contact number, email) | Register screen → `358842GuestService.register` |
| FR-G2 | Guest searches available rooms by room type and date | Find & Book → `358842ReservationService.findAvailableRooms` |
| FR-G3 | Guest makes a room reservation | Find & Book → `358842ReservationService.book` |
| FR-G4 | Search reservations by guest name or booking ID | Reservations → `358842ReservationSearch` |
| FR-G5 | View reservations by check-in date | Reservations → binary search by check-in date |
| FR-G6 | Cancel eligible reservations | Reservations → `358842ReservationService.cancel` |
| FR-I1 | Detailed invoice: room, guest, dates, nights, guests, extra charges, discount, tax, advance, final amount | `358842InvoiceCalculator` + invoice dialog |

## 2.2 Business rules

| ID | Rule | Where it is enforced |
|---|---|---|
| BR-01 | Guests must provide NIC/Passport, full name, contact number and email address | `358842Guest` / `358842Person` setters + UNIQUE constraint on NIC |
| BR-02 | A refundable advance of LKR 10,000 is charged at reservation | `358842BookingPolicy.BOOKING_ADVANCE`, invoice step 5 |
| BR-03 | Reservations cannot be made unless the room status is Available | `358842ReservationValidator.validateRoomBookable` |
| BR-04 | Booking requires room type, number of guests, check-in and check-out dates | Booking form + `validateStayDates`, `validateGuestCount` |
| BR-05 | Guests must book at least 2 days in advance | `validateStayDates` |
| BR-06 | No modification or cancellation within 24 hours of check-in | `validateChangeAllowed` |
| BR-07 | 12% discount on the base room charge for stays of 5 or more nights | `358842DiscountStrategy` |
| BR-08 | Bill: base → extra guests → discount → tax → minus advance | `358842InvoiceCalculator.calculate` |
| BR-09 | No overlapping reservations for the same room (implied) | `validateNoOverlap` + row lock in `book` |

## 2.3 Assumptions and design decisions

The brief allows "only necessary assumptions". These were made where the scenario does not give enough detail:

| # | Assumption / decision | Reason |
|---|---|---|
| A1 | Base capacity: Standard 2, Deluxe 2, Suite 3, Family Suite 4. Maximum occupancy = base capacity + 2. Stored in the `room_types` table, so they are configurable. | The brief charges for guests above "the room capacity" but never states the capacity. |
| A2 | The extra guest charge is per extra guest **per night**. | The charge sits beside a *daily* rate in Table 1 of the brief. |
| A3 | The 12% discount applies to the base room charge only. Tax is applied to base + extra charges − discount. | The brief says "discount on the base room charge (before tax)" and lists tax as step 4. |
| A4 | If the advance exceeds the bill, the invoice shows a refund due to the guest. | A one-night Standard stay costs LKR 6,600, which is less than the LKR 10,000 advance. |
| A5 | Standard check-in time is 14:00. The 24-hour window closes at 14:00 the day before check-in. | "Within 24 hours of the check-in date" needs a time of day to be measurable. |
| A6 | Cancelling refunds the advance (it is "refundable"). The reservation becomes Cancelled and its dates are released. | Brief describes the advance as refundable. |
| A7 | Stays are half-open intervals [check-in, check-out). A guest may arrive on the day another leaves. | Standard hotel practice; otherwise a room could never be booked back-to-back. |
| D1 | Room status is the administrator-managed operational state. Date clashes are prevented by overlap detection, not by switching the room to "Reserved" on booking. | Setting a room to Reserved after one booking would block it for every other date. |
| D2 | Modify-reservation is implemented (dates and guest count). | The 24-hour rule refers to modification; the marking scheme requires all rules to be enforced. |
| D3 | Only administrators log in. Guest functions are available from the start screen. | The brief gives guests no account requirement; admin functions must be protected. |
| D4 | Removing a room is a soft delete. It is refused while the room has current or upcoming bookings. | Keeps historical reservations and invoices valid ("remove safely"). |

# 3. System design

## 3.1 Layered architecture

The application is divided into layers. Each layer only calls the layer below it, which keeps business rules out of the user interface and SQL out of the business rules.

| Layer | Package | Responsibility | Rule |
|---|---|---|---|
| View | `resources/fxml`, `resources/css` | Screen layouts (FXML) and visual style (CSS) | No logic |
| Controller | `com.smartstay.controller` | Read user input, call one service method, display the result or error | No SQL, no calculations |
| Service | `com.smartstay.service`, `com.smartstay.billing` | Business rules, algorithms, transactions | No JavaFX, no SQL |
| Data access (DAO) | `com.smartstay.dao` | All SQL, using `PreparedStatement`; mapping rows ↔ objects | No business rules |
| Model | `com.smartstay.model` | Entities with validated state | Used by all layers |
| Configuration / utilities | `config`, `exception`, `util` | Database connection, policy constants, exceptions, UI helpers | - |

## 3.2 Database design

The MySQL schema (`database/schema.sql`) is in third normal form. The daily rate, tax rate, breakfast flag and capacities depend on the *room type*, not the room. They are therefore stored once in `room_types`; `rooms` refers to it by foreign key.

| Table | Primary key | Key columns and constraints |
|---|---|---|
| `room_types` | `type_code` | daily_rate, complimentary_breakfast, extra_guest_charge, tax_rate, base_capacity, max_occupancy; CHECK rate > 0, 0 ≤ tax < 1, max ≥ base |
| `rooms` | `room_id` | FK `type_code` → room_types; bed_type ENUM; status ENUM (Available, Reserved, Under Maintenance); is_active (soft delete) |
| `guests` | `guest_id` (auto) | UNIQUE `nic_passport`; full_name, contact_number, email |
| `administrators` | `admin_id` (auto) | UNIQUE `username`; salted PBKDF2 `password_hash` |
| `reservations` | `booking_id` (auto, from 1001) | FK guest_id, FK room_id; check_in, check_out (CHECK check_out > check_in); number_of_guests > 0; advance_paid; status ENUM; index (room_id, check_in, check_out) for overlap checks; index (check_in) |
| `invoices` | `invoice_id` (auto) | UNIQUE FK booking_id → reservations **ON DELETE CASCADE** (composition); snapshot of every bill step |

Invoice amounts are stored as a snapshot rather than recomputed, so a later change to a room rate never changes an invoice already issued. All money columns are `DECIMAL`; in Java all money is `BigDecimal`.

# 4. Part 1 - Class diagram and discussion

## 4.1 Notation and naming

The diagrams were drawn with PlantUML and follow standard UML 2.5 class-diagram notation (Object Management Group, 2017):

- Visibility symbols: `+` public, `-` private, `#` protected, `~` package. Static members are underlined; abstract members are in italics.
- Attributes and methods show their types.
- Connectors:
  - solid line with hollow triangle: inheritance
  - dashed line with hollow triangle: interface realisation
  - filled diamond: composition
  - hollow diamond: aggregation
  - plain arrow: association, with multiplicities
  - dashed arrow: dependency

**Student ID prefix.** As the brief requires, every class name in the class diagrams is prefixed with the student ID, for example `358842Guest`, `358842Room`, `358842BookingController`. The prefix belongs to the UML diagrams, as the brief requires; in the Java source code the same classes use ordinary, meaningful names (`Guest`, `Room`, `BookingController`), which also respects Java's rule that a class name cannot begin with a digit. Apart from the prefix, every class, attribute and method in the diagrams matches the source code exactly.

For legibility the model is split into six diagrams, grouped by architectural layer:

| Figure | Content |
|---|---|
| 1a, 1b | Domain model |
| 2a, 2b | Services, algorithms and configuration |
| 3 | Persistence |
| 4 | Presentation |

A class that belongs to another diagram appears as a collapsed box (name only) where it is referenced. A script checked that every class, field and method in the source code appears in the diagrams. The figures are vector graphics and can be enlarged in the PDF without loss. The PlantUML sources and full-size PNG/SVG files are also in the `uml` folder of the submission.

::landscape
::figure ../../uml/01a-domain-people-rooms.png | Figure 1a - Domain model: people and rooms (inheritance Person → Guest/Administrator, Room → RoomType association with multiplicities, enums) | 100
::endlandscape

::landscape
::figure ../../uml/01b-domain-reservations-billing.png | Figure 1b - Domain model: reservations and billing (associations with multiplicities, composition Reservation ◆ Invoice, Strategy pattern) | 100
::endlandscape

::figure ../../uml/02a-services.png | Figure 2a - Service layer: use cases, DAO dependencies and composition of helper objects | 100

::landscape
::figure ../../uml/02b-algorithms-configuration.png | Figure 2b - Algorithms, configuration and exceptions (Singleton, aggregation in the search index, exception hierarchy) | 100
::endlandscape

::landscape
::figure ../../uml/03-persistence.png | Figure 3 - Persistence layer (generic DAO interface, Template Method abstract class, six concrete DAOs) | 100
::endlandscape

::landscape
::figure ../../uml/04-javafx-ui.png | Figure 4 - JavaFX presentation layer (application, controllers, UI helper) | 100
::endlandscape

## 4.2 Classes and their responsibilities

The system has 45 top-level types plus one nested record, all prefixed with 358842.

| Class | Kind | Responsibility |
|---|---|---|
| `358842Person` | abstract class | Common identity of people (full name, email) with validating setters; declares abstract `getRole()` |
| `358842Guest` | class (extends Person) | Registered customer: NIC/Passport (immutable), contact number |
| `358842Administrator` | class (extends Person) | Staff account: username and salted password hash |
| `358842RoomType` | immutable class | One room package from Table 1: rate, breakfast, extra-guest charge, tax rate, capacities; `extraGuestsFor(n)` |
| `358842Room` | class | Physical room: ID, type, bed type, status, active flag; `isBookable()` |
| `358842Reservation` | class | A guest's stay in a room; owns its invoice; `getNights()`, `overlaps()` |
| `358842Invoice` | class | Snapshot of the five bill steps; `getSubtotal()`, `isRefundDue()` |
| `358842BedType`, `358842RoomStatus`, `358842ReservationStatus` | enums | Fixed value sets from the brief, each with a display label |
| `358842InvoiceCalculator` | class | Applies the brief's bill calculation in its exact order |
| `358842DiscountStrategy` | interface | Strategy for discounts; static factory `forNights()` |
| `358842LongStayDiscount`, `358842NoDiscount` | classes | The two discount strategies |
| `358842ReservationValidator` | class | Every booking rule as a separate method; uses an injected `Clock` |
| `358842AvailabilityFinder` | class | Room-availability algorithm |
| `358842ReservationSearch` | class | In-memory indexes for search by ID, name and check-in date |
| `358842AuthService`, `358842GuestService`, `358842RoomService`, `358842ReservationService` | classes | Use cases and transactions for each area |
| `358842Dao<T,K>` | generic interface | `findById`, `findAll` for every entity |
| `358842AbstractJdbcDao<T,K>` | abstract class | JDBC plumbing written once (Template Method) |
| Six `…Dao` classes | classes | SQL and row mapping for one table each |
| `358842DatabaseConnection` | Singleton | Database settings, connections and `inTransaction()` |
| `358842SqlWork<R>` | functional interface | A unit of work run inside a transaction |
| `358842BookingPolicy` | utility class | Constants from the brief (advance, 2 days, 24 hours, 5 nights, 12%) |
| `358842ValidationException`, `358842DataAccessException` | exceptions | Business-rule violations and database failures |
| `358842SmartStayApp`, `358842Launcher` | classes | JavaFX application and entry point |
| Eight `…Controller` classes, `358842StayChanges` | classes / record | One controller per FXML screen; the record carries the values returned by the modify dialog |
| `358842UiHelper` | utility class | Shared dialogs, formatting, table columns, date pickers, error handling |

## 4.3 Relationships

| Relationship | UML | Justification |
|---|---|---|
| `358842Person` ◁ `358842Guest`, `358842Administrator` | Inheritance | A genuine IS-A relationship. Name and email validation is written once, and `getRole()` is overridden in each subclass (polymorphism). |
| `358842Room` → `358842RoomType` (0..* to 1) | Association | Many rooms share one package; a package exists even with no rooms. |
| `358842Reservation` → `358842Guest`, `358842Room` (0..* to 1) | Association | A reservation refers to an existing guest and room, which outlive it. |
| `358842Reservation` ◆ `358842Invoice` (1 to 0..1) | Composition | An invoice has no meaning without its reservation. The database deletes it with the reservation (`ON DELETE CASCADE`). |
| `358842ReservationSearch` ◇ `358842Reservation` | Aggregation | The search index groups Reservation objects that it does not own or create. |
| `358842DiscountStrategy` ◁┄ two strategies | Realisation | Strategy pattern: the calculator works with any discount rule through the interface. |
| `358842Dao` ◁┄ `358842AbstractJdbcDao` ◁ six DAOs | Realisation + inheritance | Abstraction and code reuse. Each DAO only supplies SQL and row mapping. |
| `358842ReservationService` ◆ validator, availability finder, calculator | Composition | The service creates and owns its helper objects. |
| `358842ReservationDao` → Guest/Room/Invoice DAOs | Association | A single JOIN query loads a reservation with its guest, room and invoice. Each table's row mapping is written once and reused. |
| Controllers → services | Association | Each controller holds the service(s) it needs. Controllers never access DAOs. |

## 4.4 Key design decisions and rationale

1. **Room packages are data, not subclasses.** The four room types differ only in values (rate, tax, capacity), not in behaviour. Modelling them as `Room` subclasses would hard-code prices in Java and require a code change to adjust a rate. `358842RoomType` objects are loaded from the database instead, and inheritance is used where behaviour and identity really are shared (Person → Guest/Administrator).
2. **Strategy for discounts.** The discount is the one rule likely to change (seasonal offers, loyalty discounts). Isolating it behind `358842DiscountStrategy` keeps the invoice calculator closed for modification and open for extension (Gamma *et al.*, 1994).
3. **The bill calculation is one readable method.** `calculate()` lists the five steps in the brief's order, with a comment per step, so a marker can check it against the brief line by line (Listing 1).
4. **Business rules in one validator with an injectable clock.** `358842ReservationValidator` takes a `java.time.Clock`. Production uses the system clock; the unit tests use fixed instants. This is how the 24-hour boundary (13:59 allowed, 14:00 refused) is tested exactly.
5. **Correct under concurrency.** Booking runs in one transaction that locks the room row (`SELECT … FOR UPDATE`) before checking for overlaps and inserting. Simultaneous requests for the same room therefore run one after the other. A test with eight concurrent bookings confirmed that exactly one succeeds (TC-BK-18).
6. **Generic DAO with Template Method.** Opening connections, binding parameters and closing resources is written once in `358842AbstractJdbcDao`. This removes duplicated JDBC code from six classes and guarantees that every query uses bound parameters, which prevents SQL injection.
7. **Algorithms in memory, data in MySQL.** The database stores and protects the data (keys, constraints, transactions). Searching, overlap detection and billing are written in Java, where they can be read, tested and analysed (Section 5.3).
8. **Thin controllers.** Controllers only translate between the screen and one service call. All errors pass through `358842UiHelper.run()`, which shows business-rule violations as friendly dialogs and keeps try/catch blocks out of every handler.

## 4.5 Object-oriented programming concepts

| Concept | Where it is applied | Evidence |
|---|---|---|
| Classes and objects | 45 classes. At run time, `Reservation` objects reference shared `Guest` and `Room` objects loaded from the database | All listings |
| Encapsulation | All fields are private. Setters validate before changing state, for example `setContactNumber` rejects invalid numbers and `setStayDates` keeps check-out after check-in. Immutable fields (`nicPassport`, all of `358842RoomType`) are `final` | Listing 3, Listing 4 |
| Inheritance | `358842Person` → `358842Guest`, `358842Administrator`; `358842AbstractJdbcDao` → six DAOs; custom exceptions extend `RuntimeException` | Listing 3, Listing 9 |
| Polymorphism | `getRole()` overridden per Person subclass; `calculateDiscount()` dispatched to the selected strategy; `mapRow()`, `selectAllSql()` and `selectByIdSql()` overridden by each DAO and called from the abstract class | Listing 2, Listing 9 |
| Abstraction | Interfaces `358842Dao<T,K>`, `358842DiscountStrategy`, `358842SqlWork<R>`; abstract classes `358842Person` and `358842AbstractJdbcDao` | Listing 2, Listing 9 |
| Composition / aggregation | Reservation owns Invoice; ReservationService owns its validator and calculator; ReservationSearch aggregates reservations | Figures 1b, 2a, 2b |
| Generics | `358842Dao<T,K>`, `358842AbstractJdbcDao<T,K>`, `inTransaction<R>`, `addColumn<T>` | Listing 8, Listing 9 |

## 4.6 Design patterns

| Pattern | Class(es) | Why it is used |
|---|---|---|
| Singleton | `358842DatabaseConnection` | One shared source of database configuration and transaction handling; the configuration file is read once (Listing 8) |
| Strategy | `358842DiscountStrategy`, `358842LongStayDiscount`, `358842NoDiscount` | Interchangeable discount rules (Listing 2) |
| Factory Method | `358842DiscountStrategy.forNights()` | The rule for choosing a discount (5 nights or more) lives in one place |
| Data Access Object | `com.smartstay.dao` | Separates persistence from business logic (Fowler, 2002) |
| Template Method | `358842AbstractJdbcDao` | Fixed query algorithm with steps supplied by subclasses (Listing 9) |
| Model-View-Controller | FXML views, controllers, services/models | Separation of presentation and logic in JavaFX |

Patterns were only used where they solve a concrete problem. For example, no Builder or Observer pattern was added, because no part of the design needs one.

# 5. Part 2 - Implementation and source code

## 5.1 Project structure and IDE configuration

The project is a standard Maven project that opens directly in IntelliJ IDEA (learning outcome 2). It has:

- 3,221 lines of Java in the application and 587 lines of tests
- 8 FXML layouts and one CSS stylesheet
- SQL scripts and PlantUML sources

Key points of the `pom.xml` configuration:

- `maven.compiler.release` = 17 (Java 17 language level)
- `javafx-controls` and `javafx-fxml` 21.0.5, so no separate JavaFX installation is needed
- `mysql-connector-j` 8.4.0 (JDBC driver)
- `junit-jupiter` 5.10.3 (tests)
- `javafx-maven-plugin`, so that `mvn javafx:run` starts the application. A separate launcher class (`358842Launcher`) allows the application to run from IntelliJ without a `module-info.java`.

```
src/main/java/com/smartstay/
    model/      10  entities and enums          billing/     4  calculator and strategies
    dao/         8  JDBC data access            service/     7  rules, algorithms, transactions
    config/      3  singleton, policy           exception/   2  custom exceptions
    controller/  8  JavaFX controllers          util/        1  UI helpers
src/main/resources/  fxml/ (8 screens)  css/smartstay.css  config/db.properties
src/test/java/       6 JUnit test classes (46 tests)
database/            schema.sql, sample-data.sql
uml/                 6 PlantUML class diagrams
```

## 5.2 Data structures

| Data structure | Where | Purpose and justification |
|---|---|---|
| `HashSet<String>` | `358842AvailabilityFinder` | Holds the IDs of rooms with a clashing booking. Membership tests are O(1) on average, so each room is checked once instead of against every reservation. |
| `HashMap<Integer, 358842Reservation>` | `358842ReservationSearch` | Index by booking ID: O(1) average lookup for "search by booking ID". |
| `ArrayList<358842Reservation>`, sorted | `358842ReservationSearch` | Kept in check-in order so that binary search can find all reservations on a date in O(log n + k). It also provides the default sorted listing. |
| `Comparator` (`BY_CHECK_IN`) | `358842ReservationSearch` | Defines the order (check-in date, then booking ID) used for sorting and binary search. |
| `List` / `ArrayList` | Services, DAOs | Ordered collections returned from queries and filters. |
| `ObservableList` | Controllers | JavaFX `TableView` contents. |
| `enum` | Bed type, room status, reservation status | Type-safe fixed value sets, stored by name in MySQL ENUM columns. |
| `BigDecimal` | All money | Exact decimal arithmetic. Binary floating point (`double`) cannot represent amounts such as 0.10 exactly (Bloch, 2018). |
| `LocalDate`, `LocalDateTime` | Dates | Immutable date types without time-zone ambiguity for stays. |

## 5.3 Algorithms and complexity

In the table below, R = rooms, B = reservations, n = reservations in the index, k = matches and m = length of the search text.

| Algorithm | Description | Time | Space |
|---|---|---|---|
| Date overlap (Listing 4) | Half-open intervals [a₁, a₂) and [b₁, b₂) overlap iff a₁ < b₂ and b₁ < a₂ | O(1) | O(1) |
| Availability search (Listing 5) | Pass 1 collects clashing room IDs into a HashSet; pass 2 keeps bookable rooms of the requested type not in the set | O(R + B) | O(B) |
| Overlap validation (Listing 10) | Scan the confirmed reservations of one room (read under a row lock) | O(k) | O(1) |
| Booking-ID search (Listing 6) | HashMap lookup | O(1) average | O(n) index |
| Guest-name search | Case-insensitive substring scan over the sorted list | O(n·m) | O(k) |
| Index construction (Listing 6) | Fill the HashMap and sort a copy with TimSort | O(n log n) | O(n) |
| Check-in date search (Listing 6) | Binary search for the lower bound, then collect consecutive matches | O(log n + k) | O(k) |
| Room filtering | One pass applying up to three optional criteria | O(R) | O(R) |
| Invoice calculation (Listing 1) | Five arithmetic steps with rounding | O(1) | O(1) |
| Booking validation | Fixed sequence of rule checks plus overlap scan | O(k) | O(1) |

Complexity is expressed with standard asymptotic notation (Cormen *et al.*, 2022). A naive availability search would compare every room with every reservation, which is O(R × B). The HashSet reduces this to linear time. Similarly, a linear scan for a check-in date costs O(n) per query, while binary search costs O(log n) after a single O(n log n) sort. The index is built once each time the Reservations screen is loaded and then answers many queries.

## 5.4 Code listings

The following listings are screenshots of the source code taken in Visual Studio Code. Each shows the real file path, line numbers and syntax highlighting; the caption gives the file and the line range shown. The listings highlight the parts of the system discussed in this section; the complete source code of every file is reproduced in Appendix A, and the runnable project is in the compressed submission folder.

::figure ../screenshots/code/L01-InvoiceCalculator.png | Listing 1 - The five-step bill calculation, in the brief's exact order (BigDecimal, rounded per step) · `InvoiceCalculator.java`, lines 14-50 | 96

::figure ../screenshots/code/L02-DiscountStrategy.png | Listing 2 - Strategy interface with a static factory method (abstraction, polymorphism) · `DiscountStrategy.java`, lines 7-23 | 96

::figure ../screenshots/code/L03a-Person.png | Listing 3a - Abstract base class: encapsulated, validated state and an abstract method · `Person.java`, lines 7-50 | 96

::figure ../screenshots/code/L03b-Guest.png | Listing 3b - Subclass: inherits validation, adds its own rules, overrides getRole() · `Guest.java`, lines 20-61 | 96

::figure ../screenshots/code/L04-Reservation-1.png | Listing 4 (part 1 of 2) - Invariant-protecting setter, night count and the O(1) date-overlap test · `Reservation.java`, lines 65-75 | 96

::figure ../screenshots/code/L04-Reservation-2.png | Listing 4 (part 2 of 2) - Invariant-protecting setter, night count and the O(1) date-overlap test · `Reservation.java`, lines 112-125 | 96

::figure ../screenshots/code/L05-AvailabilityFinder.png | Listing 5 - Availability search in O(R + B) using a HashSet · `AvailabilityFinder.java`, lines 16-36 | 96

::figure ../screenshots/code/L06-ReservationSearch-1.png | Listing 6 (part 1 of 2) - Search index: HashMap by booking ID, sorted ArrayList with binary search by check-in date · `ReservationSearch.java`, lines 18-38 | 96

::figure ../screenshots/code/L06-ReservationSearch-2.png | Listing 6 (part 2 of 2) - Search index: HashMap by booking ID, sorted ArrayList with binary search by check-in date · `ReservationSearch.java`, lines 55-83 | 96

::figure ../screenshots/code/L07-ReservationService.png | Listing 7 - Booking as one transaction: lock the room, validate every rule, insert reservation and invoice · `ReservationService.java`, lines 41-69 | 96

::figure ../screenshots/code/L08-DatabaseConnection.png | Listing 8 - Singleton access and the commit/rollback transaction template · `DatabaseConnection.java`, lines 39-73 | 96

::figure ../screenshots/code/L09-AbstractJdbcDao-1.png | Listing 9 (part 1 of 2) - Template Method in the generic DAO; every value is bound as a PreparedStatement parameter · `AbstractJdbcDao.java`, lines 24-63 | 96

::figure ../screenshots/code/L09-AbstractJdbcDao-2.png | Listing 9 (part 2 of 2) - Template Method in the generic DAO; every value is bound as a PreparedStatement parameter · `AbstractJdbcDao.java`, lines 92-102 | 96

::figure ../screenshots/code/L10-ReservationValidator-1.png | Listing 10 (part 1 of 2) - Booking rules: 2-day advance, no overlap, 24-hour cut-off (testable through the injected Clock) · `ReservationValidator.java`, lines 29-44 | 96

::figure ../screenshots/code/L10-ReservationValidator-2.png | Listing 10 (part 2 of 2) - Booking rules: 2-day advance, no overlap, 24-hour cut-off (testable through the injected Clock) · `ReservationValidator.java`, lines 69-102 | 96

::figure ../screenshots/code/L11-RoomService.png | Listing 11 - Safe room removal and room filtering · `RoomService.java`, lines 69-104 | 96

::figure ../screenshots/code/L12-BookingController.png | Listing 12 - A thin JavaFX controller handler: read inputs, confirm, call the service, show the invoice · `BookingController.java`, lines 112-141 | 96

## 5.5 Error handling and security

- **Validation in the model and services.** Invalid input raises `358842ValidationException` with a message written for the user. `358842UiHelper.run()` shows it in a dialog, and the form keeps its values so the user can correct them.
- **Database failures** are wrapped in `358842DataAccessException`. Every write runs inside `inTransaction()`, which rolls back on any exception, so the database is never left half-updated.
- **Database constraints** (PRIMARY KEY, UNIQUE, FOREIGN KEY, CHECK) are a second line of defence behind the Java validation. A duplicate NIC caused by two simultaneous registrations is still rejected by the UNIQUE constraint and reported as a validation message.
- **SQL injection** is prevented by using `PreparedStatement` with bound parameters for every query (Listing 9).
- **Passwords** are never stored. Administrators have a 16-byte random salt and a PBKDF2-HMAC-SHA256 hash (65,536 iterations). Hashes are compared in constant time (`MessageDigest.isEqual`). The login message is the same for an unknown user and a wrong password, so it does not reveal which usernames exist.
- **Start-up check.** If MySQL cannot be reached, the application shows "Database unavailable" and exits instead of failing on the first query (test UI-14).

## 5.6 User interface

The interface uses JavaFX with FXML layouts and one CSS stylesheet that defines a consistent colour palette, typography and component styles. Administrators sign in. Guests use "Continue as guest", which shows only the guest functions. A sidebar provides navigation between screens.

::figure ../screenshots/report/01-login.png | Figure 5 - Start screen: administrator sign-in or guest entry | 100

::figure ../screenshots/report/02-dashboard.png | Figure 6 - Administrator dashboard: room and booking counts, check-ins in the next 7 days | 100

::figure ../screenshots/report/03-rooms-edit.png | Figure 7 - Room management: filters, table, quick status buttons and the add/edit form (edit mode) | 100

::figure ../screenshots/report/04-guests-admin.png | Figure 8 - Guest registration with the guest records list (administrator view) | 100

::figure ../screenshots/gui-tests/UI-04-guest-register-no-list.png | Figure 9 - Guest mode: only Register, Find & Book and Reservations are available; other guests' records are hidden | 100

::figure ../screenshots/gui-tests/UI-07-after-no-not-booked.png | Figure 10 - Find & Book: availability results for a Suite search, selected room details and guest lookup | 100

::figure ../screenshots/gui-tests/UI-07-booking-confirmation.png | Figure 11 - Confirmation before a booking is made | 60

::figure ../screenshots/gui-tests/UI-08-invoice-all-fields.png | Figure 12 - Detailed invoice showing every item required by the brief | 75

::figure ../screenshots/report/09-invoice-refund.png | Figure 13 - Invoice where the advance exceeds the bill: refund due to the guest | 75

::figure ../screenshots/report/05-reservations.png | Figure 14 - Reservations: search by booking ID, guest name or check-in date; cancelled bookings greyed out | 100

::figure ../screenshots/report/07-modify-dialog.png | Figure 15 - Modify dialog, pre-filled with the current values | 45

::figure ../screenshots/report/08-modify-overlap-rejected.png | Figure 16 - Overlapping modification rejected with the conflicting booking named | 60

::figure ../screenshots/report/06-cancel-24h-blocked.png | Figure 17 - Cancellation refused inside the 24-hour window | 60

::figure ../screenshots/gui-tests/UI-05-datepicker-disabled-dates.png | Figure 18 - Date picker disables check-in dates earlier than two days ahead | 100

## 5.7 User experience evaluation

The interface was evaluated against Nielsen's (1994) ten usability heuristics, during the GUI testing in Section 6.

| Heuristic | How the interface addresses it | Remaining weakness |
|---|---|---|
| Visibility of system status | Result lines ("3 Suite room(s) available … (3 nights)"), success dialogs, highlighted active menu item, dashboard counts | Database calls are fast locally, so there is no progress indicator; a slow network database would need one |
| Match with the real world | Hotel terminology, LKR amounts with thousands separators, dates as "14 Nov 2026" and dd/mm/yyyy input | - |
| User control and freedom | Confirmation dialogs with No; Clear form, Clear filters and Show all; modify dialog can be cancelled | No undo after a confirmed cancellation |
| Consistency and standards | One stylesheet; the same layout pattern (title, search card, table, action panel) on every screen; primary, secondary and danger button styles | - |
| Error prevention | Dates earlier than two days ahead are disabled in the date picker; the guest spinner is limited to the room's maximum occupancy; the room ID cannot be edited; confirmations before chargeable or destructive actions | - |
| Recognition rather than recall | ComboBoxes for room type, bed type and status; selected room summary; guest name shown after NIC lookup | Guests must still know their NIC/Passport to book |
| Flexibility and efficiency | Enter submits search fields and the login form; filters can be combined | No keyboard shortcuts for menu navigation |
| Aesthetic and minimalist design | Each screen shows only its task; administrator-only data hidden in guest mode | - |
| Help users recover from errors | Specific messages that say what to do ("The earliest possible check-in date is 11 Nov 2026", "booked from 21 Nov 2026 to 24 Nov 2026 (booking #1007)"); forms keep their values after an error | - |
| Help and documentation | Hints under fields (capacity, extra-guest charge, advance), prompt text with examples, README | No in-application help page |

Testing the screens found and fixed several usability defects (Section 6, defects D-02 to D-08). Examples are truncated dialogs, US date format, blank combo boxes, and negative "payable" amounts that are now shown as refunds.

::landscape
# 6. Part 3 - Test cases

::include ../test-cases/358842_Test_Cases.md | 6
::endlandscape

# 7. Limitations and future work

- **Single property.** SmartStay is described as a hotel chain, but the brief's room attributes include no hotel or branch, so rooms are not grouped by branch. Adding a `hotels` table and a foreign key on `rooms` would support several branches.
- **Payments.** Only the advance is recorded. The balance payment and the refund itself are not processed, as the brief does not describe them.
- **Guest self-service identity.** In guest mode, anyone who knows a booking ID or guest name can view and cancel that reservation, which follows the brief's search functions. A real deployment would require guests to sign in or confirm their NIC before cancelling.
- **Search index freshness.** The reservation search index is rebuilt each time the Reservations screen loads or data changes on it. Changes made by another user are only seen after a reload.
- **Accessibility** was not formally tested with a screen reader.

# 8. Conclusion

The SmartStay Hotel Booking System implements every administrator, guest and invoice function in the brief, and enforces each business rule, including the exact five-step bill calculation. The design is documented in six UML class diagrams that match the source code exactly, with every class name in the diagrams carrying the student ID prefix, and the complete source code is reproduced in Appendix A.

- **Object-oriented design:** encapsulation, inheritance, polymorphism and abstraction appear where they fit the problem; Singleton, Strategy, Factory Method, DAO and Template Method are used where they remove a real difficulty.
- **Data structures and algorithms:** HashSet, HashMap, sorted ArrayList with binary search, and the overlap test are explained with their complexity.
- **Testing:** 155 test cases, covering normal, boundary and invalid inputs at unit, system and GUI level, were executed with recorded actual results, and all passed. A deliberately planted calculation defect was detected by the tests, which shows that they are capable of failing.

# References

Bloch, J. (2018) *Effective Java*. 3rd edn. Boston, MA: Addison-Wesley.

Cormen, T.H., Leiserson, C.E., Rivest, R.L. and Stein, C. (2022) *Introduction to algorithms*. 4th edn. Cambridge, MA: MIT Press.

Fowler, M. (2002) *Patterns of enterprise application architecture*. Boston, MA: Addison-Wesley.

Gamma, E., Helm, R., Johnson, R. and Vlissides, J. (1994) *Design patterns: elements of reusable object-oriented software*. Reading, MA: Addison-Wesley.

Myers, G.J., Sandler, C. and Badgett, T. (2011) *The art of software testing*. 3rd edn. Hoboken, NJ: John Wiley & Sons.

Nielsen, J. (1994) 'Enhancing the explanatory power of usability heuristics', in *Proceedings of the SIGCHI Conference on Human Factors in Computing Systems (CHI '94)*. New York: ACM, pp. 152-158.

Object Management Group (2017) *OMG Unified Modeling Language (OMG UML), version 2.5.1*. Available at: https://www.omg.org/spec/UML/2.5.1 (Accessed: 9 November 2026).

OpenJFX (2024) *JavaFX 21 API documentation*. Available at: https://openjfx.io/javadoc/21/ (Accessed: 9 November 2026).

Oracle (2021) *Java Platform, Standard Edition 17 API specification*. Available at: https://docs.oracle.com/en/java/javase/17/docs/api/ (Accessed: 9 November 2026).

Oracle (2024) *MySQL 8.0 reference manual*. Available at: https://dev.mysql.com/doc/refman/8.0/en/ (Accessed: 9 November 2026).

# Acknowledgement of AI Contribution

Generative AI tools were used during this coursework as a supporting aid. The AI tools were used for the following purposes:

- Searching for relevant technical documentation, academic resources, tutorials and reference materials.
- Understanding technical concepts, development approaches and implementation techniques.
- Exploring UI/UX design ideas, layouts and visual design concepts.
- Assisting with troubleshooting and understanding technical errors encountered during development.
- Assisting with grammar checking, sentence restructuring and improving the clarity of written content.
- Supporting the preparation and formatting of technical documentation.
- Exploring testing approaches and identifying possible test scenarios.
- Generating ideas for additional features and possible improvements to the application.

# Appendix A - Complete source code

This appendix reproduces, in full, every source file of the system: 54 files (4,013 lines) covering the Java application, the JUnit test classes and the MySQL database scripts. The code is grouped by package, in the order of the layered architecture in Section 3.1. The FXML screen layouts and the CSS stylesheet are declarative resources rather than program code; they are included in the compressed project folder. The same project folder contains this code in runnable form.

### Model (entities and enums)

#### src/main/java/com/smartstay/model/Administrator.java

```
package com.smartstay.model;

/** A staff member who manages rooms. Only a salted password hash is ever held. */
public class Administrator extends Person {

    private final int adminId;
    private final String username;
    private final String passwordHash;
    private final String salt;

    public Administrator(int adminId, String username, String passwordHash, String salt,
                                String fullName, String email) {
        super(fullName, email);
        this.adminId = adminId;
        this.username = username;
        this.passwordHash = passwordHash;
        this.salt = salt;
    }

    public int getAdminId() {
        return adminId;
    }

    public String getUsername() {
        return username;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public String getSalt() {
        return salt;
    }

    @Override
    public String getRole() {
        return "Administrator";
    }
}
```

#### src/main/java/com/smartstay/model/BedType.java

```
package com.smartstay.model;

/** Bed types listed in the brief. */
public enum BedType {
    SINGLE("Single"),
    DOUBLE("Double"),
    QUEEN("Queen"),
    KING("King");

    private final String label;

    BedType(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    /** Shown in ComboBoxes and tables. */
    @Override
    public String toString() {
        return label;
    }
}
```

#### src/main/java/com/smartstay/model/Guest.java

```
package com.smartstay.model;

import com.smartstay.exception.ValidationException;

import java.util.Locale;
import java.util.regex.Pattern;

/** A registered hotel guest (brief: NIC/Passport, full name, contact number, email). */
public class Guest extends Person {

    /** 6-12 letters/digits. */
    private static final Pattern NIC_PASSPORT_PATTERN = Pattern.compile("^[A-Z0-9]{6,12}$");
    /** Optional leading +, then 9-15 digits (local 07XXXXXXXX or international). */
    private static final Pattern CONTACT_PATTERN = Pattern.compile("^\\+?[0-9]{9,15}$");

    private int guestId;              // 0 until saved; assigned by the database
    private final String nicPassport; // identity document never changes
    private String contactNumber;

    public Guest(int guestId, String nicPassport, String fullName, String contactNumber, String email) {
        super(fullName, email);
        String nic = requireText(nicPassport, "NIC/Passport number").toUpperCase(Locale.ROOT);
        if (!NIC_PASSPORT_PATTERN.matcher(nic).matches()) {
            throw new ValidationException(
                    "NIC/Passport must be 6-12 letters or digits (e.g. 199012345678, 958765432V, N1234567).");
        }
        this.guestId = guestId;
        this.nicPassport = nic;
        setContactNumber(contactNumber);
    }

    public int getGuestId() {
        return guestId;
    }

    public void setGuestId(int guestId) {
        this.guestId = guestId;
    }

    public String getNicPassport() {
        return nicPassport;
    }

    public String getContactNumber() {
        return contactNumber;
    }

    /** Spaces and hyphens are ignored, so "077-123 4567" is stored as "0771234567". */
    public void setContactNumber(String contactNumber) {
        String value = requireText(contactNumber, "Contact number").replaceAll("[\\s-]", "");
        if (!CONTACT_PATTERN.matcher(value).matches()) {
            throw new ValidationException(
                    "Contact number must be 9-15 digits, optionally starting with + (e.g. 0771234567).");
        }
        this.contactNumber = value;
    }

    @Override
    public String getRole() {
        return "Guest";
    }

    @Override
    public String toString() {
        return getFullName() + " (" + nicPassport + ")";
    }
}
```

#### src/main/java/com/smartstay/model/Invoice.java

```
package com.smartstay.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Snapshot of the five bill steps for one reservation. */
public class Invoice {

    private int invoiceId;
    private final int nights;
    private final BigDecimal dailyRate;
    private final int extraGuests;
    private final BigDecimal baseCharge;        // step 1
    private final BigDecimal extraGuestCharge;  // step 2
    private final BigDecimal discount;          // step 3
    private final BigDecimal taxRate;
    private final BigDecimal tax;               // step 4
    private final BigDecimal advance;           // step 5
    private final BigDecimal finalAmount;       // negative = refund due to guest
    private final LocalDateTime generatedAt;

    public Invoice(int invoiceId, int nights, BigDecimal dailyRate, int extraGuests,
                          BigDecimal baseCharge, BigDecimal extraGuestCharge, BigDecimal discount,
                          BigDecimal taxRate, BigDecimal tax, BigDecimal advance,
                          BigDecimal finalAmount, LocalDateTime generatedAt) {
        this.invoiceId = invoiceId;
        this.nights = nights;
        this.dailyRate = dailyRate;
        this.extraGuests = extraGuests;
        this.baseCharge = baseCharge;
        this.extraGuestCharge = extraGuestCharge;
        this.discount = discount;
        this.taxRate = taxRate;
        this.tax = tax;
        this.advance = advance;
        this.finalAmount = finalAmount;
        this.generatedAt = generatedAt;
    }

    public int getInvoiceId() {
        return invoiceId;
    }

    public void setInvoiceId(int invoiceId) {
        this.invoiceId = invoiceId;
    }

    public int getNights() {
        return nights;
    }

    public BigDecimal getDailyRate() {
        return dailyRate;
    }

    public int getExtraGuests() {
        return extraGuests;
    }

    public BigDecimal getBaseCharge() {
        return baseCharge;
    }

    public BigDecimal getExtraGuestCharge() {
        return extraGuestCharge;
    }

    public BigDecimal getDiscount() {
        return discount;
    }

    public BigDecimal getTaxRate() {
        return taxRate;
    }

    public BigDecimal getTax() {
        return tax;
    }

    public BigDecimal getAdvance() {
        return advance;
    }

    public BigDecimal getFinalAmount() {
        return finalAmount;
    }

    public LocalDateTime getGeneratedAt() {
        return generatedAt;
    }

    /** Amount the tax is applied to: base + extra guests - discount. */
    public BigDecimal getSubtotal() {
        return baseCharge.add(extraGuestCharge).subtract(discount);
    }

    /** Full cost of the stay before the advance is deducted. */
    public BigDecimal getTotalBeforeAdvance() {
        return getSubtotal().add(tax);
    }

    /** True when the advance paid exceeds the bill (assumption A4). */
    public boolean isRefundDue() {
        return finalAmount.signum() < 0;
    }
}
```

#### src/main/java/com/smartstay/model/Person.java

```
package com.smartstay.model;

import com.smartstay.exception.ValidationException;

import java.util.regex.Pattern;

/** Base class for every person known to the system (guests and administrators). */
public abstract class Person {

    /** Letters (any language), spaces, apostrophes, dots and hyphens. */
    private static final Pattern NAME_PATTERN = Pattern.compile("^[\\p{L} .'-]+$");
    /** Pragmatic e-mail check: local-part@domain.tld */
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[\\w.+-]+@[\\w-]+(\\.[\\w-]+)+$");
    private static final int MAX_LENGTH = 100;

    private String fullName;
    private String email;

    protected Person(String fullName, String email) {
        setFullName(fullName);
        setEmail(email);
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        String value = requireText(fullName, "Full name");
        if (value.length() > MAX_LENGTH || !NAME_PATTERN.matcher(value).matches()) {
            throw new ValidationException(
                    "Full name may contain only letters, spaces, apostrophes, dots and hyphens (max 100).");
        }
        this.fullName = value;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        String value = requireText(email, "Email address");
        if (value.length() > MAX_LENGTH || !EMAIL_PATTERN.matcher(value).matches()) {
            throw new ValidationException("Please enter a valid email address, e.g. name@example.com.");
        }
        this.email = value;
    }

    /** Polymorphic: each subclass describes its own role. */
    public abstract String getRole();

    /** Returns the trimmed value, or throws if it is null or blank. */
    protected static String requireText(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            throw new ValidationException(fieldName + " is required.");
        }
        return value.trim();
    }
}
```

#### src/main/java/com/smartstay/model/Reservation.java

```
package com.smartstay.model;

import com.smartstay.exception.ValidationException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

/** A guest's booking of one room for a date range. */
public class Reservation {

    private int bookingId;                 // 0 until saved; assigned by the database
    private final Guest guest;
    private final Room room;
    private LocalDate checkIn;
    private LocalDate checkOut;
    private int numberOfGuests;
    private final BigDecimal advancePaid;
    private ReservationStatus status;
    private final LocalDateTime createdAt;
    private Invoice invoice;

    public Reservation(int bookingId, Guest guest, Room room,
                              LocalDate checkIn, LocalDate checkOut, int numberOfGuests,
                              BigDecimal advancePaid, ReservationStatus status,
                              LocalDateTime createdAt) {
        if (guest == null || room == null) {
            throw new ValidationException("A reservation needs both a guest and a room.");
        }
        this.bookingId = bookingId;
        this.guest = guest;
        this.room = room;
        setStayDates(checkIn, checkOut);
        setNumberOfGuests(numberOfGuests);
        this.advancePaid = advancePaid;
        this.status = status;
        this.createdAt = createdAt;
    }

    public int getBookingId() {
        return bookingId;
    }

    public void setBookingId(int bookingId) {
        this.bookingId = bookingId;
    }

    public Guest getGuest() {
        return guest;
    }

    public Room getRoom() {
        return room;
    }

    public LocalDate getCheckIn() {
        return checkIn;
    }

    public LocalDate getCheckOut() {
        return checkOut;
    }

    /** Dates change together so the "check-out after check-in" invariant always holds. */
    public void setStayDates(LocalDate checkIn, LocalDate checkOut) {
        if (checkIn == null || checkOut == null) {
            throw new ValidationException("Please select both check-in and check-out dates.");
        }
        if (!checkOut.isAfter(checkIn)) {
            throw new ValidationException("Check-out date must be after the check-in date.");
        }
        this.checkIn = checkIn;
        this.checkOut = checkOut;
    }

    public int getNumberOfGuests() {
        return numberOfGuests;
    }

    public void setNumberOfGuests(int numberOfGuests) {
        if (numberOfGuests < 1) {
            throw new ValidationException("Number of guests must be at least 1.");
        }
        this.numberOfGuests = numberOfGuests;
    }

    public BigDecimal getAdvancePaid() {
        return advancePaid;
    }

    public ReservationStatus getStatus() {
        return status;
    }

    public void setStatus(ReservationStatus status) {
        this.status = status;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public Invoice getInvoice() {
        return invoice;
    }

    public void setInvoice(Invoice invoice) {
        this.invoice = invoice;
    }

    /** Number of nights = days between check-in and check-out. */
    public int getNights() {
        return (int) ChronoUnit.DAYS.between(checkIn, checkOut);
    }

    /** Only confirmed reservations occupy a room; cancelled ones free their dates. */
    public boolean isActive() {
        return status == ReservationStatus.CONFIRMED;
    }

    /** Date-overlap test for half-open intervals [checkIn, checkOut) and [otherCheckIn, otherCheckOut). */
    public boolean overlaps(LocalDate otherCheckIn, LocalDate otherCheckOut) {
        return checkIn.isBefore(otherCheckOut) && otherCheckIn.isBefore(checkOut);
    }
}
```

#### src/main/java/com/smartstay/model/ReservationStatus.java

```
package com.smartstay.model;

/** Lifecycle of a reservation. Cancelled reservations no longer block their dates. */
public enum ReservationStatus {
    CONFIRMED("Confirmed"),
    CANCELLED("Cancelled");

    private final String label;

    ReservationStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    @Override
    public String toString() {
        return label;
    }
}
```

#### src/main/java/com/smartstay/model/Room.java

```
package com.smartstay.model;

import com.smartstay.exception.ValidationException;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.regex.Pattern;

/** A physical hotel room. Its daily rate comes from its room type (brief: "room-type specific"). */
public class Room {

    /** 1-10 letters, digits or hyphens, e.g. "101" or "A-12". */
    private static final Pattern ROOM_ID_PATTERN = Pattern.compile("^[A-Z0-9-]{1,10}$");

    private final String roomId;
    private RoomType roomType;
    private BedType bedType;
    private RoomStatus status;
    private boolean active = true;   // false = removed (soft delete keeps booking history)

    public Room(String roomId, RoomType roomType, BedType bedType, RoomStatus status) {
        if (roomId == null || roomId.isBlank()) {
            throw new ValidationException("Room ID is required.");
        }
        String id = roomId.trim().toUpperCase(Locale.ROOT);
        if (!ROOM_ID_PATTERN.matcher(id).matches()) {
            throw new ValidationException("Room ID must be 1-10 letters, digits or hyphens (e.g. 101).");
        }
        this.roomId = id;
        setRoomType(roomType);
        setBedType(bedType);
        setStatus(status);
    }

    public String getRoomId() {
        return roomId;
    }

    public RoomType getRoomType() {
        return roomType;
    }

    public void setRoomType(RoomType roomType) {
        if (roomType == null) {
            throw new ValidationException("Please select a room type.");
        }
        this.roomType = roomType;
    }

    public BedType getBedType() {
        return bedType;
    }

    public void setBedType(BedType bedType) {
        if (bedType == null) {
            throw new ValidationException("Please select a bed type.");
        }
        this.bedType = bedType;
    }

    public RoomStatus getStatus() {
        return status;
    }

    public void setStatus(RoomStatus status) {
        if (status == null) {
            throw new ValidationException("Please select an availability status.");
        }
        this.status = status;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    /** Delegates to the room type, so the rate is never stored twice. */
    public BigDecimal getDailyRate() {
        return roomType.getDailyRate();
    }

    /** Brief rule: only rooms whose status is Available can be reserved. */
    public boolean isBookable() {
        return active && status == RoomStatus.AVAILABLE;
    }
}
```

#### src/main/java/com/smartstay/model/RoomStatus.java

```
package com.smartstay.model;

/** Operational status of a room, managed by administrators. */
public enum RoomStatus {
    AVAILABLE("Available"),
    RESERVED("Reserved"),
    UNDER_MAINTENANCE("Under Maintenance");

    private final String label;

    RoomStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    @Override
    public String toString() {
        return label;
    }
}
```

#### src/main/java/com/smartstay/model/RoomType.java

```
package com.smartstay.model;

import java.math.BigDecimal;
import java.util.Objects;

/** A room package from Table 1 of the brief (Standard, Deluxe, Suite, Family Suite). */
public final class RoomType {

    private final String typeCode;
    private final String displayName;
    private final BigDecimal dailyRate;
    private final boolean complimentaryBreakfast;
    private final BigDecimal extraGuestCharge;   // per extra guest, per night
    private final BigDecimal taxRate;            // e.g. 0.12 for 12%
    private final int baseCapacity;              // guests included in the daily rate
    private final int maxOccupancy;              // absolute limit including extra guests

    public RoomType(String typeCode, String displayName, BigDecimal dailyRate,
                           boolean complimentaryBreakfast, BigDecimal extraGuestCharge,
                           BigDecimal taxRate, int baseCapacity, int maxOccupancy) {
        this.typeCode = typeCode;
        this.displayName = displayName;
        this.dailyRate = dailyRate;
        this.complimentaryBreakfast = complimentaryBreakfast;
        this.extraGuestCharge = extraGuestCharge;
        this.taxRate = taxRate;
        this.baseCapacity = baseCapacity;
        this.maxOccupancy = maxOccupancy;
    }

    public String getTypeCode() {
        return typeCode;
    }

    public String getDisplayName() {
        return displayName;
    }

    public BigDecimal getDailyRate() {
        return dailyRate;
    }

    public boolean hasComplimentaryBreakfast() {
        return complimentaryBreakfast;
    }

    public BigDecimal getExtraGuestCharge() {
        return extraGuestCharge;
    }

    public BigDecimal getTaxRate() {
        return taxRate;
    }

    public int getBaseCapacity() {
        return baseCapacity;
    }

    public int getMaxOccupancy() {
        return maxOccupancy;
    }

    /** Number of guests above the base capacity (never negative). */
    public int extraGuestsFor(int numberOfGuests) {
        return Math.max(0, numberOfGuests - baseCapacity);
    }

    /** Two RoomType objects are the same package if their codes match. */
    @Override
    public boolean equals(Object other) {
        return other instanceof RoomType that && typeCode.equals(that.typeCode);
    }

    @Override
    public int hashCode() {
        return Objects.hash(typeCode);
    }

    /** Shown in ComboBoxes and tables. */
    @Override
    public String toString() {
        return displayName;
    }
}
```

### Billing (invoice calculation and discount strategies)

#### src/main/java/com/smartstay/billing/DiscountStrategy.java

```
package com.smartstay.billing;

import com.smartstay.config.BookingPolicy;

import java.math.BigDecimal;

/** Strategy pattern: a discount rule that can be swapped without changing the invoice calculator. */
public interface DiscountStrategy {

    /** Discount amount for the given base room charge (not yet rounded). */
    BigDecimal calculateDiscount(BigDecimal baseCharge);

    /** Human-readable description shown on the invoice. */
    String getDescription();

    /** Factory method: chooses the discount rule for a stay length. */
    static DiscountStrategy forNights(int nights) {
        if (nights >= BookingPolicy.LONG_STAY_MIN_NIGHTS) {
            return new LongStayDiscount(BookingPolicy.LONG_STAY_DISCOUNT_RATE);
        }
        return new NoDiscount();
    }
}
```

#### src/main/java/com/smartstay/billing/InvoiceCalculator.java

```
package com.smartstay.billing;

import com.smartstay.model.Invoice;
import com.smartstay.model.Reservation;
import com.smartstay.model.RoomType;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;

/** Builds an invoice using the brief's "Final bill calculation" in its exact order. */
public class InvoiceCalculator {

    public Invoice calculate(Reservation reservation) {
        RoomType roomType = reservation.getRoom().getRoomType();
        int nights = reservation.getNights();
        BigDecimal nightCount = BigDecimal.valueOf(nights);

        // Step 1 - Base room charge = daily rate x number of nights
        BigDecimal baseCharge = money(roomType.getDailyRate().multiply(nightCount));

        // Step 2 - Extra guest charge for each guest above the room's base capacity,
        //          charged per night (assumption A2)
        int extraGuests = roomType.extraGuestsFor(reservation.getNumberOfGuests());
        BigDecimal extraGuestCharge = money(roomType.getExtraGuestCharge()
                .multiply(BigDecimal.valueOf(extraGuests))
                .multiply(nightCount));

        // Step 3 - Discount on the BASE charge only (12% if 5+ nights) - Strategy pattern
        DiscountStrategy discountStrategy = DiscountStrategy.forNights(nights);
        BigDecimal discount = money(discountStrategy.calculateDiscount(baseCharge));
        BigDecimal subtotal = baseCharge.add(extraGuestCharge).subtract(discount);

        // Step 4 - Tax at the room type's rate, applied to the subtotal
        BigDecimal tax = money(subtotal.multiply(roomType.getTaxRate()));
        BigDecimal totalBeforeAdvance = subtotal.add(tax);

        // Step 5 - Deduct the refundable booking advance (negative result = refund due)
        BigDecimal advance = reservation.getAdvancePaid();
        BigDecimal finalAmount = totalBeforeAdvance.subtract(advance);

        return new Invoice(0, nights, roomType.getDailyRate(), extraGuests,
                baseCharge, extraGuestCharge, discount, roomType.getTaxRate(), tax,
                advance, finalAmount, LocalDateTime.now());
    }

    /** Rounds a monetary amount to cents. */
    private BigDecimal money(BigDecimal amount) {
        return amount.setScale(2, RoundingMode.HALF_UP);
    }
}
```

#### src/main/java/com/smartstay/billing/LongStayDiscount.java

```
package com.smartstay.billing;

import java.math.BigDecimal;

/** Percentage discount on the base room charge for long stays (12% in the brief). */
public class LongStayDiscount implements DiscountStrategy {

    private final BigDecimal rate;

    public LongStayDiscount(BigDecimal rate) {
        this.rate = rate;
    }

    @Override
    public BigDecimal calculateDiscount(BigDecimal baseCharge) {
        return baseCharge.multiply(rate);
    }

    @Override
    public String getDescription() {
        return "Long-stay discount (" + rate.movePointRight(2).stripTrailingZeros().toPlainString()
                + "% of base charge)";
    }
}
```

#### src/main/java/com/smartstay/billing/NoDiscount.java

```
package com.smartstay.billing;

import com.smartstay.config.BookingPolicy;

import java.math.BigDecimal;

/** Used for stays shorter than the long-stay threshold: no discount. */
public class NoDiscount implements DiscountStrategy {

    @Override
    public BigDecimal calculateDiscount(BigDecimal baseCharge) {
        return BigDecimal.ZERO;
    }

    @Override
    public String getDescription() {
        return "No discount (stay shorter than " + BookingPolicy.LONG_STAY_MIN_NIGHTS + " nights)";
    }
}
```

### Services (business rules, algorithms, transactions)

#### src/main/java/com/smartstay/service/AuthService.java

```
package com.smartstay.service;

import com.smartstay.dao.AdminDao;
import com.smartstay.exception.ValidationException;
import com.smartstay.model.Administrator;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Optional;

/** Administrator authentication using salted PBKDF2 password hashes. */
public class AuthService {

    private static final int ITERATIONS = 65_536;
    private static final int KEY_LENGTH_BITS = 256;

    private final AdminDao adminDao = new AdminDao();

    /** Returns the administrator if the credentials are correct. */
    public Administrator login(String username, String password) {
        if (username == null || username.isBlank() || password == null || password.isEmpty()) {
            throw new ValidationException("Please enter both username and password.");
        }
        Optional<Administrator> admin = adminDao.findByUsername(username.trim());
        if (admin.isPresent()) {
            String expected = admin.get().getPasswordHash();
            String actual = hashPassword(password, admin.get().getSalt());
            // constant-time comparison (avoids timing attacks)
            if (MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                    actual.getBytes(StandardCharsets.UTF_8))) {
                return admin.get();
            }
        }
        throw new ValidationException("Invalid username or password.");
    }

    /** PBKDF2-HMAC-SHA256 of the password with the given hex salt, returned as hex. */
    public static String hashPassword(String password, String saltHex) {
        try {
            PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), HexFormat.of().parseHex(saltHex),
                    ITERATIONS, KEY_LENGTH_BITS);
            byte[] hash = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
            return HexFormat.of().formatHex(hash);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("PBKDF2 is not available in this JVM", e);
        }
    }
}
```

#### src/main/java/com/smartstay/service/AvailabilityFinder.java

```
package com.smartstay.service;

import com.smartstay.model.Reservation;
import com.smartstay.model.Room;
import com.smartstay.model.RoomType;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Room-availability search algorithm (guest function "search available rooms by room type and date"). */
public class AvailabilityFinder {

    /** Rooms of the requested type (null = any) that are bookable and free for the whole stay. */
    public List<Room> findAvailableRooms(List<Room> rooms, List<Reservation> reservations,
                                                RoomType roomType, LocalDate checkIn, LocalDate checkOut) {
        // Pass 1: rooms already occupied for at least one night of the requested stay
        Set<String> clashingRoomIds = new HashSet<>();
        for (Reservation reservation : reservations) {
            if (reservation.isActive() && reservation.overlaps(checkIn, checkOut)) {
                clashingRoomIds.add(reservation.getRoom().getRoomId());
            }
        }

        // Pass 2: bookable rooms of the requested type that are not clashing
        List<Room> available = new ArrayList<>();
        for (Room room : rooms) {
            boolean typeMatches = roomType == null || room.getRoomType().equals(roomType);
            if (typeMatches && room.isBookable() && !clashingRoomIds.contains(room.getRoomId())) {
                available.add(room);
            }
        }
        return available;
    }
}
```

#### src/main/java/com/smartstay/service/GuestService.java

```
package com.smartstay.service;

import com.smartstay.config.DatabaseConnection;
import com.smartstay.dao.GuestDao;
import com.smartstay.exception.ValidationException;
import com.smartstay.model.Guest;

import java.sql.SQLIntegrityConstraintViolationException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** Guest registration and guest record search. */
public class GuestService {

    private final GuestDao guestDao = new GuestDao();
    private final DatabaseConnection database = DatabaseConnection.getInstance();

    /** Registers a guest. */
    public Guest register(String nicPassport, String fullName, String contactNumber, String email) {
        Guest guest = new Guest(0, nicPassport, fullName, contactNumber, email);
        int guestId = database.inTransaction(connection -> {
            try {
                return guestDao.insert(connection, guest);
            } catch (SQLIntegrityConstraintViolationException duplicate) {
                throw new ValidationException(
                        "A guest with NIC/Passport " + guest.getNicPassport() + " is already registered.");
            }
        });
        guest.setGuestId(guestId);
        return guest;
    }

    public List<Guest> findAll() {
        return guestDao.findAll();
    }

    public Optional<Guest> findByNicPassport(String nicPassport) {
        if (nicPassport == null || nicPassport.isBlank()) {
            return Optional.empty();
        }
        return guestDao.findByNicPassport(nicPassport.trim().toUpperCase(Locale.ROOT));
    }

    /** Linear search over all guests: case-insensitive substring match on the name or NIC/Passport. */
    public List<Guest> search(String query) {
        List<Guest> guests = findAll();
        if (query == null || query.isBlank()) {
            return guests;
        }
        String needle = query.trim().toLowerCase(Locale.ROOT);
        List<Guest> matches = new ArrayList<>();
        for (Guest guest : guests) {
            if (guest.getFullName().toLowerCase(Locale.ROOT).contains(needle)
                    || guest.getNicPassport().toLowerCase(Locale.ROOT).contains(needle)) {
                matches.add(guest);
            }
        }
        return matches;
    }
}
```

#### src/main/java/com/smartstay/service/ReservationSearch.java

```
package com.smartstay.service;

import com.smartstay.model.Reservation;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** In-memory search index over a snapshot of reservations. */
public class ReservationSearch {

    /** Order: check-in date, then booking ID for a stable, predictable order. */
    public static final Comparator<Reservation> BY_CHECK_IN =
            Comparator.comparing(Reservation::getCheckIn)
                    .thenComparingInt(Reservation::getBookingId);

    private final HashMap<Integer, Reservation> byBookingId = new HashMap<>();
    private final ArrayList<Reservation> sortedByCheckIn;

    /** Builds both indexes: O(n) for the map + O(n log n) for the sort (TimSort). */
    public ReservationSearch(Collection<Reservation> reservations) {
        for (Reservation reservation : reservations) {
            byBookingId.put(reservation.getBookingId(), reservation);
        }
        sortedByCheckIn = new ArrayList<>(reservations);
        sortedByCheckIn.sort(BY_CHECK_IN);
    }

    /** Search by booking ID - O(1) average. */
    public Optional<Reservation> findByBookingId(int bookingId) {
        return Optional.ofNullable(byBookingId.get(bookingId));
    }

    /** Search by guest name - case-insensitive "contains" match, so "pere" finds "Nimal Perera". */
    public List<Reservation> findByGuestName(String namePart) {
        List<Reservation> matches = new ArrayList<>();
        if (namePart == null || namePart.isBlank()) {
            return matches;
        }
        String needle = namePart.trim().toLowerCase(Locale.ROOT);
        for (Reservation reservation : sortedByCheckIn) {
            if (reservation.getGuest().getFullName().toLowerCase(Locale.ROOT).contains(needle)) {
                matches.add(reservation);
            }
        }
        return matches;
    }

    /** All reservations checking in on date. */
    public List<Reservation> findByCheckInDate(LocalDate date) {
        List<Reservation> matches = new ArrayList<>();
        for (int i = lowerBound(date); i < sortedByCheckIn.size()
                && sortedByCheckIn.get(i).getCheckIn().equals(date); i++) {
            matches.add(sortedByCheckIn.get(i));
        }
        return matches;
    }

    /** All reservations ordered by check-in date (read-only view). */
    public List<Reservation> getSortedByCheckIn() {
        return Collections.unmodifiableList(sortedByCheckIn);
    }

    /** Binary search: index of the first reservation whose check-in is on or after date (size() if none). */
    private int lowerBound(LocalDate date) {
        int low = 0;
        int high = sortedByCheckIn.size();
        while (low < high) {
            int mid = (low + high) >>> 1;   // unsigned shift avoids int overflow
            if (sortedByCheckIn.get(mid).getCheckIn().isBefore(date)) {
                low = mid + 1;
            } else {
                high = mid;
            }
        }
        return low;
    }
}
```

#### src/main/java/com/smartstay/service/ReservationService.java

```
package com.smartstay.service;

import com.smartstay.billing.InvoiceCalculator;
import com.smartstay.config.BookingPolicy;
import com.smartstay.config.DatabaseConnection;
import com.smartstay.dao.InvoiceDao;
import com.smartstay.dao.ReservationDao;
import com.smartstay.dao.RoomDao;
import com.smartstay.exception.ValidationException;
import com.smartstay.model.Guest;
import com.smartstay.model.Invoice;
import com.smartstay.model.Reservation;
import com.smartstay.model.ReservationStatus;
import com.smartstay.model.Room;
import com.smartstay.model.RoomType;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** Reservation use cases: availability search, booking, modification, cancellation and listing. */
public class ReservationService {

    private final ReservationDao reservationDao = new ReservationDao();
    private final RoomDao roomDao = new RoomDao();
    private final InvoiceDao invoiceDao = new InvoiceDao();
    private final DatabaseConnection database = DatabaseConnection.getInstance();
    private final ReservationValidator validator =
            new ReservationValidator(Clock.systemDefaultZone());
    private final InvoiceCalculator calculator = new InvoiceCalculator();
    private final AvailabilityFinder availabilityFinder = new AvailabilityFinder();

    /** Guest search: available rooms of a type (null = any) for the given dates. */
    public List<Room> findAvailableRooms(RoomType roomType, LocalDate checkIn, LocalDate checkOut) {
        validator.validateStayDates(checkIn, checkOut);
        return availabilityFinder.findAvailableRooms(roomDao.findAllActive(),
                reservationDao.findUpcomingConfirmed(), roomType, checkIn, checkOut);
    }

    /** Makes a reservation and its invoice atomically. */
    public Reservation book(Guest guest, String roomId, int numberOfGuests,
                                   LocalDate checkIn, LocalDate checkOut) {
        if (guest == null || guest.getGuestId() <= 0) {
            throw new ValidationException("Please select a registered guest before booking.");
        }
        validator.validateStayDates(checkIn, checkOut);

        return database.inTransaction(connection -> {
            // Lock the room: a concurrent booking of the same room waits here until we commit,
            // so the overlap check below always sees every committed reservation.
            Room room = roomDao.lockById(connection, roomId).orElseThrow(
                    () -> new ValidationException("Room " + roomId + " does not exist."));
            validator.validateRoomBookable(room);
            validator.validateGuestCount(room.getRoomType(), numberOfGuests);
            validator.validateNoOverlap(checkIn, checkOut,
                    reservationDao.findConfirmedByRoom(connection, roomId), 0);

            Reservation reservation = new Reservation(0, guest, room, checkIn, checkOut,
                    numberOfGuests, BookingPolicy.BOOKING_ADVANCE,
                    ReservationStatus.CONFIRMED, LocalDateTime.now());
            reservation.setBookingId(reservationDao.insert(connection, reservation));

            Invoice invoice = calculator.calculate(reservation);
            invoice.setInvoiceId(invoiceDao.insert(connection, reservation.getBookingId(), invoice));
            reservation.setInvoice(invoice);
            return reservation;
        });
    }

    /** Changes dates and/or guest count of an existing reservation and recalculates its invoice. */
    public Reservation modify(int bookingId, LocalDate checkIn, LocalDate checkOut, int numberOfGuests) {
        Reservation reservation = findExisting(bookingId);
        validator.validateChangeAllowed(reservation);
        validator.validateStayDates(checkIn, checkOut);
        String roomId = reservation.getRoom().getRoomId();

        return database.inTransaction(connection -> {
            Room room = roomDao.lockById(connection, roomId).orElseThrow(
                    () -> new ValidationException("Room " + roomId + " does not exist."));
            validator.validateRoomBookable(room);
            validator.validateGuestCount(room.getRoomType(), numberOfGuests);
            validator.validateNoOverlap(checkIn, checkOut,
                    reservationDao.findConfirmedByRoom(connection, roomId), bookingId);

            reservation.setStayDates(checkIn, checkOut);
            reservation.setNumberOfGuests(numberOfGuests);
            reservationDao.updateStayDetails(connection, reservation);

            Invoice invoice = calculator.calculate(reservation);
            if (reservation.getInvoice() != null) {
                invoice.setInvoiceId(reservation.getInvoice().getInvoiceId());
            }
            invoiceDao.update(connection, bookingId, invoice);
            reservation.setInvoice(invoice);
            return reservation;
        });
    }

    /** Lets the UI reject a change (24-hour rule, already cancelled) before asking for new details. */
    public void checkChangeAllowed(Reservation reservation) {
        validator.validateChangeAllowed(reservation);
    }

    /** Cancels an eligible reservation; its dates become free and the advance is refundable. */
    public void cancel(int bookingId) {
        Reservation reservation = findExisting(bookingId);
        validator.validateChangeAllowed(reservation);
        database.inTransaction(connection -> {
            reservationDao.updateStatus(connection, bookingId, ReservationStatus.CANCELLED);
            return null;
        });
        reservation.setStatus(ReservationStatus.CANCELLED);
    }

    public List<Reservation> findAll() {
        return reservationDao.findAll();
    }

    /** Loads all reservations into a fresh in-memory search index. */
    public ReservationSearch buildSearchIndex() {
        return new ReservationSearch(findAll());
    }

    private Reservation findExisting(int bookingId) {
        return reservationDao.findById(bookingId).orElseThrow(
                () -> new ValidationException("Booking #" + bookingId + " was not found."));
    }
}
```

#### src/main/java/com/smartstay/service/ReservationValidator.java

```
package com.smartstay.service;

import com.smartstay.config.BookingPolicy;
import com.smartstay.exception.ValidationException;
import com.smartstay.model.Reservation;
import com.smartstay.model.Room;
import com.smartstay.model.RoomStatus;
import com.smartstay.model.RoomType;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/** Enforces the brief's booking rules. */
public class ReservationValidator {

    /** Dates in user-facing messages, e.g. "11 Nov 2026". */
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH);

    private final Clock clock;

    public ReservationValidator(Clock clock) {
        this.clock = clock;
    }

    /** Dates present, check-out after check-in, and check-in at least 2 days from today. */
    public void validateStayDates(LocalDate checkIn, LocalDate checkOut) {
        if (checkIn == null || checkOut == null) {
            throw new ValidationException("Please select both check-in and check-out dates.");
        }
        if (!checkOut.isAfter(checkIn)) {
            throw new ValidationException(
                    "Check-out date must be after the check-in date (minimum stay is one night).");
        }
        LocalDate earliestCheckIn = LocalDate.now(clock).plusDays(BookingPolicy.MIN_DAYS_IN_ADVANCE);
        if (checkIn.isBefore(earliestCheckIn)) {
            throw new ValidationException("Bookings must be made at least "
                    + BookingPolicy.MIN_DAYS_IN_ADVANCE + " days in advance. The earliest possible "
                    + "check-in date is " + earliestCheckIn.format(DATE_FORMAT) + ".");
        }
    }

    /** At least one guest and no more than the room type's maximum occupancy. */
    public void validateGuestCount(RoomType roomType, int numberOfGuests) {
        if (numberOfGuests < 1) {
            throw new ValidationException("Number of guests must be at least 1.");
        }
        if (numberOfGuests > roomType.getMaxOccupancy()) {
            throw new ValidationException("A " + roomType.getDisplayName() + " room can accommodate at most "
                    + roomType.getMaxOccupancy() + " guests (" + roomType.getBaseCapacity()
                    + " included + extra guests).");
        }
    }

    /** Brief rule: reservations cannot be made if the room's status is not Available. */
    public void validateRoomBookable(Room room) {
        if (!room.isActive()) {
            throw new ValidationException("Room " + room.getRoomId() + " has been removed.");
        }
        if (room.getStatus() != RoomStatus.AVAILABLE) {
            throw new ValidationException("Room " + room.getRoomId() + " is currently "
                    + room.getStatus().getLabel() + " and cannot be reserved.");
        }
    }

    /** Rejects the stay if it overlaps any confirmed reservation in roomReservations. */
    public void validateNoOverlap(LocalDate checkIn, LocalDate checkOut,
                                  List<Reservation> roomReservations, int ignoreBookingId) {
        for (Reservation existing : roomReservations) {
            if (existing.getBookingId() != ignoreBookingId && existing.isActive()
                    && existing.overlaps(checkIn, checkOut)) {
                throw new ValidationException("Room " + existing.getRoom().getRoomId()
                        + " is already booked from " + existing.getCheckIn().format(DATE_FORMAT)
                        + " to " + existing.getCheckOut().format(DATE_FORMAT)
                        + " (booking #" + existing.getBookingId() + "). Please choose other dates or another room.");
            }
        }
    }

    /** Brief rule: no modification or cancellation within 24 hours of check-in. */
    public void validateChangeAllowed(Reservation reservation) {
        if (!reservation.isActive()) {
            throw new ValidationException(
                    "Reservation #" + reservation.getBookingId() + " is already cancelled.");
        }
        LocalDateTime cutoff = changeCutoff(reservation.getCheckIn());
        if (!LocalDateTime.now(clock).isBefore(cutoff)) {
            throw new ValidationException("Reservation #" + reservation.getBookingId()
                    + " can no longer be modified or cancelled: changes are not allowed within "
                    + BookingPolicy.CHANGE_CUTOFF_HOURS + " hours of check-in (deadline was "
                    + cutoff.toLocalDate().format(DATE_FORMAT) + " " + cutoff.toLocalTime() + ").");
        }
    }

    /** Last moment a change is allowed: check-in time on the check-in date minus 24 hours. */
    public LocalDateTime changeCutoff(LocalDate checkIn) {
        return checkIn.atTime(BookingPolicy.CHECK_IN_TIME)
                .minusHours(BookingPolicy.CHANGE_CUTOFF_HOURS);
    }
}
```

#### src/main/java/com/smartstay/service/RoomService.java

```
package com.smartstay.service;

import com.smartstay.config.DatabaseConnection;
import com.smartstay.dao.ReservationDao;
import com.smartstay.dao.RoomDao;
import com.smartstay.dao.RoomTypeDao;
import com.smartstay.exception.ValidationException;
import com.smartstay.model.BedType;
import com.smartstay.model.Reservation;
import com.smartstay.model.Room;
import com.smartstay.model.RoomStatus;
import com.smartstay.model.RoomType;

import java.sql.SQLIntegrityConstraintViolationException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Administrator room management: add, update, remove, change status, view and filter. */
public class RoomService {

    private final RoomDao roomDao = new RoomDao();
    private final RoomTypeDao roomTypeDao = new RoomTypeDao();
    private final ReservationDao reservationDao = new ReservationDao();
    private final DatabaseConnection database = DatabaseConnection.getInstance();

    public List<RoomType> findAllRoomTypes() {
        return roomTypeDao.findAll();
    }

    /** All rooms that have not been removed. */
    public List<Room> findAllRooms() {
        return roomDao.findAllActive();
    }

    public Room addRoom(String roomId, RoomType roomType, BedType bedType,
                               RoomStatus status) {
        Room room = new Room(roomId, roomType, bedType, status); // validates input
        database.inTransaction(connection -> {
            try {
                roomDao.insert(connection, room);
                return null;
            } catch (SQLIntegrityConstraintViolationException duplicate) {
                // the ID may belong to a previously removed room, which is kept for history
                throw new ValidationException("Room ID " + room.getRoomId()
                        + " is already in use (including previously removed rooms).");
            }
        });
        return room;
    }

    public void updateRoom(Room room) {
        int changed = database.inTransaction(connection -> roomDao.update(connection, room));
        if (changed == 0) {
            throw new ValidationException("Room " + room.getRoomId() + " no longer exists.");
        }
    }

    public void changeStatus(String roomId, RoomStatus status) {
        if (status == null) {
            throw new ValidationException("Please select an availability status.");
        }
        int changed = database.inTransaction(connection -> roomDao.updateStatus(connection, roomId, status));
        if (changed == 0) {
            throw new ValidationException("Room " + roomId + " no longer exists.");
        }
    }

    /** Safe removal: refused while the room still has a confirmed stay that has not ended. */
    public void removeRoom(String roomId) {
        database.inTransaction(connection -> {
            roomDao.lockById(connection, roomId).orElseThrow(
                    () -> new ValidationException("Room " + roomId + " does not exist."));
            LocalDate today = LocalDate.now();
            int upcoming = 0;
            for (Reservation reservation : reservationDao.findConfirmedByRoom(connection, roomId)) {
                if (reservation.getCheckOut().isAfter(today)) {
                    upcoming++;
                }
            }
            if (upcoming > 0) {
                throw new ValidationException("Room " + roomId + " has " + upcoming
                        + " current or upcoming reservation(s) and cannot be removed. "
                        + "Set it to Under Maintenance or cancel those reservations first.");
            }
            roomDao.deactivate(connection, roomId);
            return null;
        });
    }

    /** Filters rooms by any combination of type, status and bed type (a null criterion means "any"). */
    public List<Room> filterRooms(List<Room> rooms, RoomType roomType,
                                         RoomStatus status, BedType bedType) {
        List<Room> result = new ArrayList<>();
        for (Room room : rooms) {
            boolean typeMatches = roomType == null || room.getRoomType().equals(roomType);
            boolean statusMatches = status == null || room.getStatus() == status;
            boolean bedMatches = bedType == null || room.getBedType() == bedType;
            if (typeMatches && statusMatches && bedMatches) {
                result.add(room);
            }
        }
        return result;
    }
}
```

### Data access (JDBC DAOs)

#### src/main/java/com/smartstay/dao/AbstractJdbcDao.java

```
package com.smartstay.dao;

import com.smartstay.config.DatabaseConnection;
import com.smartstay.exception.DataAccessException;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Template Method pattern: the JDBC plumbing (open, bind, execute, map, close) is written once here. */
public abstract class AbstractJdbcDao<T, K> implements Dao<T, K> {

    protected final DatabaseConnection database;

    protected AbstractJdbcDao() {
        this.database = DatabaseConnection.getInstance();
    }

    @Override
    public Optional<T> findById(K id) {
        return queryOne(selectByIdSql(), id);
    }

    @Override
    public List<T> findAll() {
        return queryList(selectAllSql());
    }

    /** Converts the current ResultSet row into an entity. */
    protected abstract T mapRow(ResultSet resultSet) throws SQLException;

    protected abstract String selectAllSql();

    /** Must contain exactly one '?' for the primary key. */
    protected abstract String selectByIdSql();

    /** Runs a query on its own short-lived connection. */
    protected List<T> queryList(String sql, Object... params) {
        try (Connection connection = database.getConnection()) {
            return queryList(connection, sql, params);
        } catch (SQLException e) {
            throw new DataAccessException("Could not load data: " + e.getMessage(), e);
        }
    }

    /** Runs a query on the caller's connection (e.g. inside a transaction). */
    protected List<T> queryList(Connection connection, String sql, Object... params) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            bind(statement, params);
            try (ResultSet resultSet = statement.executeQuery()) {
                List<T> results = new ArrayList<>();
                while (resultSet.next()) {
                    results.add(mapRow(resultSet));
                }
                return results;
            }
        }
    }

    protected Optional<T> queryOne(String sql, Object... params) {
        List<T> results = queryList(sql, params);
        return results.isEmpty() ? Optional.empty() : Optional.of(results.get(0));
    }

    /** Executes INSERT/UPDATE/DELETE and returns the number of affected rows. */
    protected int executeUpdate(Connection connection, String sql, Object... params) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            bind(statement, params);
            return statement.executeUpdate();
        }
    }

    /** Executes an INSERT and returns the AUTO_INCREMENT key the database generated. */
    protected int executeInsert(Connection connection, String sql, Object... params) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            bind(statement, params);
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new SQLException("No generated key returned for: " + sql);
                }
                return keys.getInt(1);
            }
        }
    }

    /** Binds parameters in order; enums are stored by name (matches the MySQL ENUM values). */
    private static void bind(PreparedStatement statement, Object... params) throws SQLException {
        for (int i = 0; i < params.length; i++) {
            Object value = params[i];
            if (value instanceof Enum<?> enumValue) {
                statement.setString(i + 1, enumValue.name());
            } else {
                statement.setObject(i + 1, value); // LocalDate, BigDecimal, String, Integer, ...
            }
        }
    }
}
```

#### src/main/java/com/smartstay/dao/AdminDao.java

```
package com.smartstay.dao;

import com.smartstay.model.Administrator;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;

/** Administrator accounts (used only for login). */
public class AdminDao extends AbstractJdbcDao<Administrator, Integer> {

    private static final String SELECT_ADMINS =
            "SELECT admin_id, username, password_hash, salt, full_name, email FROM administrators";

    public Optional<Administrator> findByUsername(String username) {
        return queryOne(SELECT_ADMINS + " WHERE username = ?", username);
    }

    @Override
    protected Administrator mapRow(ResultSet resultSet) throws SQLException {
        return new Administrator(
                resultSet.getInt("admin_id"),
                resultSet.getString("username"),
                resultSet.getString("password_hash"),
                resultSet.getString("salt"),
                resultSet.getString("full_name"),
                resultSet.getString("email"));
    }

    @Override
    protected String selectAllSql() {
        return SELECT_ADMINS + " ORDER BY username";
    }

    @Override
    protected String selectByIdSql() {
        return SELECT_ADMINS + " WHERE admin_id = ?";
    }
}
```

#### src/main/java/com/smartstay/dao/Dao.java

```
package com.smartstay.dao;

import java.util.List;
import java.util.Optional;

/** Generic read operations shared by every DAO (abstraction). */
public interface Dao<T, K> {

    Optional<T> findById(K id);

    List<T> findAll();
}
```

#### src/main/java/com/smartstay/dao/GuestDao.java

```
package com.smartstay.dao;

import com.smartstay.model.Guest;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;

/** Registered guest records. */
public class GuestDao extends AbstractJdbcDao<Guest, Integer> {

    /** Column list reused by queries that join guests (alias g). */
    static final String COLUMNS = "g.guest_id, g.nic_passport, g.full_name, g.contact_number, g.email";

    private static final String SELECT_GUESTS = "SELECT " + COLUMNS + " FROM guests g";

    public Optional<Guest> findByNicPassport(String nicPassport) {
        return queryOne(SELECT_GUESTS + " WHERE g.nic_passport = ?", nicPassport);
    }

    /** Inserts the guest and returns the generated guest ID. */
    public int insert(Connection connection, Guest guest) throws SQLException {
        return executeInsert(connection,
                "INSERT INTO guests (nic_passport, full_name, contact_number, email) VALUES (?, ?, ?, ?)",
                guest.getNicPassport(), guest.getFullName(), guest.getContactNumber(), guest.getEmail());
    }

    @Override
    protected Guest mapRow(ResultSet resultSet) throws SQLException {
        return new Guest(
                resultSet.getInt("guest_id"),
                resultSet.getString("nic_passport"),
                resultSet.getString("full_name"),
                resultSet.getString("contact_number"),
                resultSet.getString("email"));
    }

    @Override
    protected String selectAllSql() {
        return SELECT_GUESTS + " ORDER BY g.full_name";
    }

    @Override
    protected String selectByIdSql() {
        return SELECT_GUESTS + " WHERE g.guest_id = ?";
    }
}
```

#### src/main/java/com/smartstay/dao/InvoiceDao.java

```
package com.smartstay.dao;

import com.smartstay.model.Invoice;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;

/** Stores invoice snapshots (one per reservation). */
public class InvoiceDao extends AbstractJdbcDao<Invoice, Integer> {

    /** Column list (alias i); some columns are aliased because room_types has the same names. */
    static final String COLUMNS = "i.invoice_id, i.nights, i.daily_rate AS inv_daily_rate, i.extra_guests, "
            + "i.base_charge, i.extra_guest_charge AS inv_extra_guest_charge, i.discount, "
            + "i.tax_rate AS inv_tax_rate, i.tax, i.advance, i.final_amount, i.generated_at";

    private static final String SELECT_INVOICES = "SELECT " + COLUMNS + " FROM invoices i";

    /** Inserts the invoice for a booking and returns the generated invoice ID. */
    public int insert(Connection connection, int bookingId, Invoice invoice) throws SQLException {
        return executeInsert(connection,
                "INSERT INTO invoices (booking_id, nights, daily_rate, extra_guests, base_charge, "
                        + "extra_guest_charge, discount, tax_rate, tax, advance, final_amount, generated_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                bookingId, invoice.getNights(), invoice.getDailyRate(), invoice.getExtraGuests(),
                invoice.getBaseCharge(), invoice.getExtraGuestCharge(), invoice.getDiscount(),
                invoice.getTaxRate(), invoice.getTax(), invoice.getAdvance(), invoice.getFinalAmount(),
                invoice.getGeneratedAt());
    }

    /** Replaces the invoice amounts after a reservation is modified. */
    public void update(Connection connection, int bookingId, Invoice invoice) throws SQLException {
        executeUpdate(connection,
                "UPDATE invoices SET nights = ?, daily_rate = ?, extra_guests = ?, base_charge = ?, "
                        + "extra_guest_charge = ?, discount = ?, tax_rate = ?, tax = ?, advance = ?, "
                        + "final_amount = ?, generated_at = ? WHERE booking_id = ?",
                invoice.getNights(), invoice.getDailyRate(), invoice.getExtraGuests(), invoice.getBaseCharge(),
                invoice.getExtraGuestCharge(), invoice.getDiscount(), invoice.getTaxRate(), invoice.getTax(),
                invoice.getAdvance(), invoice.getFinalAmount(), invoice.getGeneratedAt(), bookingId);
    }

    @Override
    protected Invoice mapRow(ResultSet resultSet) throws SQLException {
        return new Invoice(
                resultSet.getInt("invoice_id"),
                resultSet.getInt("nights"),
                resultSet.getBigDecimal("inv_daily_rate"),
                resultSet.getInt("extra_guests"),
                resultSet.getBigDecimal("base_charge"),
                resultSet.getBigDecimal("inv_extra_guest_charge"),
                resultSet.getBigDecimal("discount"),
                resultSet.getBigDecimal("inv_tax_rate"),
                resultSet.getBigDecimal("tax"),
                resultSet.getBigDecimal("advance"),
                resultSet.getBigDecimal("final_amount"),
                resultSet.getObject("generated_at", LocalDateTime.class));
    }

    @Override
    protected String selectAllSql() {
        return SELECT_INVOICES + " ORDER BY i.invoice_id";
    }

    @Override
    protected String selectByIdSql() {
        return SELECT_INVOICES + " WHERE i.invoice_id = ?";
    }
}
```

#### src/main/java/com/smartstay/dao/ReservationDao.java

```
package com.smartstay.dao;

import com.smartstay.model.Reservation;
import com.smartstay.model.ReservationStatus;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** Reservations, loaded together with their guest, room, room type and invoice in a single JOIN query. */
public class ReservationDao extends AbstractJdbcDao<Reservation, Integer> {

    private static final String SELECT_RESERVATIONS = "SELECT res.booking_id, res.check_in, res.check_out, "
            + "res.number_of_guests, res.advance_paid, res.status AS reservation_status, "
            + "res.created_at AS reservation_created_at, "
            + GuestDao.COLUMNS + ", " + RoomDao.COLUMNS + ", " + InvoiceDao.COLUMNS
            + " FROM reservations res"
            + " JOIN guests g ON g.guest_id = res.guest_id"
            + " JOIN rooms r ON r.room_id = res.room_id"
            + " JOIN room_types t ON t.type_code = r.type_code"
            + " LEFT JOIN invoices i ON i.booking_id = res.booking_id";

    private final GuestDao guestDao = new GuestDao();
    private final RoomDao roomDao = new RoomDao();
    private final InvoiceDao invoiceDao = new InvoiceDao();

    /** Confirmed reservations that have not yet ended - the only ones that can clash with a new booking. */
    public List<Reservation> findUpcomingConfirmed() {
        return queryList(SELECT_RESERVATIONS + " WHERE res.status = 'CONFIRMED' AND res.check_out > CURDATE()"
                + " ORDER BY res.check_in");
    }

    /** All confirmed reservations of one room, read inside the caller's (locking) transaction. */
    public List<Reservation> findConfirmedByRoom(Connection connection, String roomId) throws SQLException {
        return queryList(connection,
                SELECT_RESERVATIONS + " WHERE res.room_id = ? AND res.status = 'CONFIRMED'", roomId);
    }

    /** Inserts the reservation and returns the generated booking ID. */
    public int insert(Connection connection, Reservation reservation) throws SQLException {
        return executeInsert(connection,
                "INSERT INTO reservations (guest_id, room_id, check_in, check_out, number_of_guests, "
                        + "advance_paid, status, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                reservation.getGuest().getGuestId(), reservation.getRoom().getRoomId(),
                reservation.getCheckIn(), reservation.getCheckOut(), reservation.getNumberOfGuests(),
                reservation.getAdvancePaid(), reservation.getStatus(), reservation.getCreatedAt());
    }

    /** Saves modified dates and guest count. */
    public void updateStayDetails(Connection connection, Reservation reservation) throws SQLException {
        executeUpdate(connection,
                "UPDATE reservations SET check_in = ?, check_out = ?, number_of_guests = ? WHERE booking_id = ?",
                reservation.getCheckIn(), reservation.getCheckOut(), reservation.getNumberOfGuests(),
                reservation.getBookingId());
    }

    public void updateStatus(Connection connection, int bookingId, ReservationStatus status)
            throws SQLException {
        executeUpdate(connection, "UPDATE reservations SET status = ? WHERE booking_id = ?", status, bookingId);
    }

    @Override
    protected Reservation mapRow(ResultSet resultSet) throws SQLException {
        Reservation reservation = new Reservation(
                resultSet.getInt("booking_id"),
                guestDao.mapRow(resultSet),
                roomDao.mapRow(resultSet),
                resultSet.getObject("check_in", LocalDate.class),
                resultSet.getObject("check_out", LocalDate.class),
                resultSet.getInt("number_of_guests"),
                resultSet.getBigDecimal("advance_paid"),
                ReservationStatus.valueOf(resultSet.getString("reservation_status")),
                resultSet.getObject("reservation_created_at", LocalDateTime.class));
        if (resultSet.getObject("invoice_id") != null) {   // LEFT JOIN: invoice may be absent
            reservation.setInvoice(invoiceDao.mapRow(resultSet));
        }
        return reservation;
    }

    @Override
    protected String selectAllSql() {
        return SELECT_RESERVATIONS + " ORDER BY res.check_in, res.booking_id";
    }

    @Override
    protected String selectByIdSql() {
        return SELECT_RESERVATIONS + " WHERE res.booking_id = ?";
    }
}
```

#### src/main/java/com/smartstay/dao/RoomDao.java

```
package com.smartstay.dao;

import com.smartstay.model.BedType;
import com.smartstay.model.Room;
import com.smartstay.model.RoomStatus;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

/** Room records, joined with their room type. */
public class RoomDao extends AbstractJdbcDao<Room, String> {

    /** Column list reused by queries that join rooms (alias r) and room_types (alias t). */
    static final String COLUMNS = "r.room_id, r.bed_type, r.status AS room_status, r.is_active, "
            + RoomTypeDao.COLUMNS;

    private static final String SELECT_ROOMS =
            "SELECT " + COLUMNS + " FROM rooms r JOIN room_types t ON t.type_code = r.type_code";

    private final RoomTypeDao roomTypeDao = new RoomTypeDao();

    /** Rooms that have not been removed, ordered by room ID. */
    public List<Room> findAllActive() {
        return queryList(SELECT_ROOMS + " WHERE r.is_active = TRUE ORDER BY r.room_id");
    }

    /** Reads a room and LOCKS its row until the transaction ends (SELECT ... */
    public Optional<Room> lockById(Connection connection, String roomId) throws SQLException {
        List<Room> rooms = queryList(connection, SELECT_ROOMS + " WHERE r.room_id = ? FOR UPDATE", roomId);
        return rooms.isEmpty() ? Optional.empty() : Optional.of(rooms.get(0));
    }

    public void insert(Connection connection, Room room) throws SQLException {
        executeUpdate(connection,
                "INSERT INTO rooms (room_id, type_code, bed_type, status, is_active) VALUES (?, ?, ?, ?, ?)",
                room.getRoomId(), room.getRoomType().getTypeCode(), room.getBedType(), room.getStatus(),
                room.isActive());
    }

    /** Returns the number of rows changed (0 = room not found). */
    public int update(Connection connection, Room room) throws SQLException {
        return executeUpdate(connection,
                "UPDATE rooms SET type_code = ?, bed_type = ?, status = ? WHERE room_id = ? AND is_active = TRUE",
                room.getRoomType().getTypeCode(), room.getBedType(), room.getStatus(), room.getRoomId());
    }

    public int updateStatus(Connection connection, String roomId, RoomStatus status) throws SQLException {
        return executeUpdate(connection,
                "UPDATE rooms SET status = ? WHERE room_id = ? AND is_active = TRUE", status, roomId);
    }

    /** Soft delete: the row stays so past reservations and invoices remain valid. */
    public void deactivate(Connection connection, String roomId) throws SQLException {
        executeUpdate(connection, "UPDATE rooms SET is_active = FALSE WHERE room_id = ?", roomId);
    }

    @Override
    protected Room mapRow(ResultSet resultSet) throws SQLException {
        Room room = new Room(
                resultSet.getString("room_id"),
                roomTypeDao.mapRow(resultSet),
                BedType.valueOf(resultSet.getString("bed_type")),
                RoomStatus.valueOf(resultSet.getString("room_status")));
        room.setActive(resultSet.getBoolean("is_active"));
        return room;
    }

    @Override
    protected String selectAllSql() {
        return SELECT_ROOMS + " ORDER BY r.room_id";
    }

    @Override
    protected String selectByIdSql() {
        return SELECT_ROOMS + " WHERE r.room_id = ?";
    }
}
```

#### src/main/java/com/smartstay/dao/RoomTypeDao.java

```
package com.smartstay.dao;

import com.smartstay.model.RoomType;

import java.sql.ResultSet;
import java.sql.SQLException;

/** Read-only access to the room packages (Table 1). */
public class RoomTypeDao extends AbstractJdbcDao<RoomType, String> {

    /** Column list reused by queries that join room_types (alias t). */
    static final String COLUMNS = "t.type_code, t.display_name, t.daily_rate, t.complimentary_breakfast, "
            + "t.extra_guest_charge, t.tax_rate, t.base_capacity, t.max_occupancy";

    @Override
    protected RoomType mapRow(ResultSet resultSet) throws SQLException {
        return new RoomType(
                resultSet.getString("type_code"),
                resultSet.getString("display_name"),
                resultSet.getBigDecimal("daily_rate"),
                resultSet.getBoolean("complimentary_breakfast"),
                resultSet.getBigDecimal("extra_guest_charge"),
                resultSet.getBigDecimal("tax_rate"),
                resultSet.getInt("base_capacity"),
                resultSet.getInt("max_occupancy"));
    }

    @Override
    protected String selectAllSql() {
        return "SELECT " + COLUMNS + " FROM room_types t ORDER BY t.daily_rate";
    }

    @Override
    protected String selectByIdSql() {
        return "SELECT " + COLUMNS + " FROM room_types t WHERE t.type_code = ?";
    }
}
```

### Configuration

#### src/main/java/com/smartstay/config/BookingPolicy.java

```
package com.smartstay.config;

import java.math.BigDecimal;
import java.time.LocalTime;

/** Business constants taken from the coursework brief. */
public final class BookingPolicy {

    /** Refundable advance charged at the time of reservation (brief: LKR 10,000). */
    public static final BigDecimal BOOKING_ADVANCE = new BigDecimal("10000.00");

    /** Guests must book at least this many days before check-in. */
    public static final int MIN_DAYS_IN_ADVANCE = 2;

    /** No modification or cancellation within this many hours of check-in. */
    public static final int CHANGE_CUTOFF_HOURS = 24;

    /** Assumed standard check-in time used for the 24-hour rule (assumption A5). */
    public static final LocalTime CHECK_IN_TIME = LocalTime.of(14, 0);

    /** Stays of at least this many nights qualify for the long-stay discount. */
    public static final int LONG_STAY_MIN_NIGHTS = 5;

    /** Long-stay discount applied to the base room charge (12%). */
    public static final BigDecimal LONG_STAY_DISCOUNT_RATE = new BigDecimal("0.12");

    private BookingPolicy() {
        // constants only - not instantiable
    }
}
```

#### src/main/java/com/smartstay/config/DatabaseConnection.java

```
package com.smartstay.config;

import com.smartstay.exception.DataAccessException;

import java.io.IOException;
import java.io.InputStream;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;

/** Singleton that owns the database settings and hands out JDBC connections. */
public final class DatabaseConnection {

    private static final String CONFIG_FILE = "/config/db.properties";

    private static DatabaseConnection instance;

    private final String url;
    private final String username;
    private final String password;

    /** Private constructor: the only instance is created by {@link #getInstance()}. */
    private DatabaseConnection() {
        Properties properties = new Properties();
        try (InputStream input = DatabaseConnection.class.getResourceAsStream(CONFIG_FILE)) {
            if (input == null) {
                throw new DataAccessException("Configuration file not found: " + CONFIG_FILE, null);
            }
            properties.load(input);
        } catch (IOException e) {
            throw new DataAccessException("Could not read " + CONFIG_FILE, e);
        }
        this.url = properties.getProperty("db.url");
        this.username = properties.getProperty("db.username");
        this.password = properties.getProperty("db.password");
    }

    /** Lazily creates the single instance; synchronized so two threads cannot create two. */
    public static synchronized DatabaseConnection getInstance() {
        if (instance == null) {
            instance = new DatabaseConnection();
        }
        return instance;
    }

    /** Opens a new connection. The caller must close it (use try-with-resources). */
    public Connection getConnection() {
        try {
            return DriverManager.getConnection(url, username, password);
        } catch (SQLException e) {
            throw new DataAccessException(
                    "Cannot connect to the database. Check that MySQL is running and that "
                            + "config/db.properties is correct.", e);
        }
    }

    /** Runs work as one atomic transaction: commit if it completes, roll back if it throws. */
    public <R> R inTransaction(SqlWork<R> work) {
        try (Connection connection = getConnection()) {
            connection.setAutoCommit(false);
            try {
                R result = work.run(connection);
                connection.commit();
                return result;
            } catch (SQLException | RuntimeException e) {
                connection.rollback();
                throw e; // SQLException is wrapped below; RuntimeException propagates unchanged
            }
        } catch (SQLException e) {
            throw new DataAccessException("Database operation failed: " + e.getMessage(), e);
        }
    }
}
```

#### src/main/java/com/smartstay/config/SqlWork.java

```
package com.smartstay.config;

import java.sql.Connection;
import java.sql.SQLException;

/** A unit of database work executed inside a transaction by DatabaseConnection#inTransaction(SqlWork). */
@FunctionalInterface
public interface SqlWork<R> {

    R run(Connection connection) throws SQLException;
}
```

### Exceptions

#### src/main/java/com/smartstay/exception/DataAccessException.java

```
package com.smartstay.exception;

/** Thrown when the database cannot be reached or a SQL statement fails. */
public class DataAccessException extends RuntimeException {

    public DataAccessException(String message, Throwable cause) {
        super(message, cause);
    }
}
```

#### src/main/java/com/smartstay/exception/ValidationException.java

```
package com.smartstay.exception;

/** Thrown when user input or a business rule is violated (e.g. */
public class ValidationException extends RuntimeException {

    public ValidationException(String message) {
        super(message);
    }
}
```

### JavaFX application and controllers

#### src/main/java/com/smartstay/controller/BookingController.java

```
package com.smartstay.controller;

import com.smartstay.config.BookingPolicy;
import com.smartstay.exception.ValidationException;
import com.smartstay.model.Guest;
import com.smartstay.model.Reservation;
import com.smartstay.model.Room;
import com.smartstay.model.RoomType;
import com.smartstay.service.GuestService;
import com.smartstay.service.ReservationService;
import com.smartstay.service.RoomService;
import com.smartstay.util.UiHelper;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

/** Guest booking flow: search available rooms by type and dates, identify the guest, book. */
public class BookingController {

    @FXML
    private ComboBox<RoomType> roomTypeCombo;
    @FXML
    private DatePicker checkInPicker;
    @FXML
    private DatePicker checkOutPicker;
    @FXML
    private Label resultLabel;
    @FXML
    private TableView<Room> availableRoomTable;
    @FXML
    private Label selectedRoomLabel;
    @FXML
    private TextField nicPassportField;
    @FXML
    private Label guestNameLabel;
    @FXML
    private Spinner<Integer> guestCountSpinner;
    @FXML
    private Label capacityHintLabel;

    private final RoomService roomService = new RoomService();
    private final GuestService guestService = new GuestService();
    private final ReservationService reservationService = new ReservationService();
    private final Label emptyTableLabel = new Label("Choose a room type and dates, then press Search availability.");

    @FXML
    private void initialize() {
        UiHelper.run(() -> roomTypeCombo.setItems(
                FXCollections.observableArrayList(roomService.findAllRoomTypes())));
        UiHelper.keepPromptText(roomTypeCombo);
        UiHelper.configureStayPickers(checkInPicker, checkOutPicker);

        UiHelper.addColumn(availableRoomTable, "Room", Room::getRoomId);
        UiHelper.addColumn(availableRoomTable, "Type", r -> r.getRoomType().getDisplayName());
        UiHelper.addColumn(availableRoomTable, "Bed", r -> r.getBedType().getLabel());
        UiHelper.addColumn(availableRoomTable, "Daily rate", r -> UiHelper.formatMoney(r.getDailyRate()))
                .setSortable(false);
        UiHelper.addColumn(availableRoomTable, "Breakfast",
                r -> r.getRoomType().hasComplimentaryBreakfast() ? "Included" : "Not included");
        UiHelper.addColumn(availableRoomTable, "Sleeps", r -> r.getRoomType().getBaseCapacity()
                + " (max " + r.getRoomType().getMaxOccupancy() + ")");
        availableRoomTable.setPlaceholder(emptyTableLabel);
        availableRoomTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        availableRoomTable.getSelectionModel().selectedItemProperty()
                .addListener((observable, oldRoom, room) -> showSelectedRoom(room));
        showSelectedRoom(null);
    }

    @FXML
    private void handleSearchAvailability() {
        UiHelper.run(() -> {
            LocalDate checkIn = checkInPicker.getValue();
            LocalDate checkOut = checkOutPicker.getValue();
            List<Room> rooms = reservationService.findAvailableRooms(roomTypeCombo.getValue(), checkIn, checkOut);
            availableRoomTable.setItems(FXCollections.observableArrayList(rooms));
            long nights = ChronoUnit.DAYS.between(checkIn, checkOut);
            String typeText = roomTypeCombo.getValue() == null ? "" : roomTypeCombo.getValue() + " ";
            resultLabel.setText(rooms.size() + " " + typeText + "room(s) available from "
                    + UiHelper.formatDate(checkIn) + " to " + UiHelper.formatDate(checkOut)
                    + " (" + nights + " night" + (nights == 1 ? "" : "s") + ").");
            emptyTableLabel.setText("No rooms are available for these dates. Try another room type or dates.");
        });
    }

    /** Looks up the guest so the user can confirm who is booking before pressing Book. */
    @FXML
    private void handleFindGuest() {
        UiHelper.run(() -> {
            Optional<Guest> guest = guestService.findByNicPassport(nicPassportField.getText());
            guestNameLabel.getStyleClass().removeAll("success-label", "error-label");
            if (guest.isPresent()) {
                guestNameLabel.setText("✓ " + guest.get().getFullName() + " · " + guest.get().getEmail());
                guestNameLabel.getStyleClass().add("success-label");
            } else {
                guestNameLabel.setText("No guest found with this NIC/Passport. Please register first.");
                guestNameLabel.getStyleClass().add("error-label");
            }
        });
    }

    @FXML
    private void handleBook() {
        UiHelper.run(() -> {
            Room room = availableRoomTable.getSelectionModel().getSelectedItem();
            if (room == null) {
                throw new ValidationException("Please search and select an available room first.");
            }
            Guest guest = guestService.findByNicPassport(nicPassportField.getText()).orElseThrow(
                    () -> new ValidationException(
                            "Enter the NIC/Passport of a registered guest. New guests must register first."));
            int guests = guestCountSpinner.getValue();
            LocalDate checkIn = checkInPicker.getValue();
            LocalDate checkOut = checkOutPicker.getValue();
            if (checkIn == null || checkOut == null) {
                throw new ValidationException("Please select both check-in and check-out dates.");
            }
            boolean confirmed = UiHelper.confirm("Book room " + room.getRoomId() + " ("
                    + room.getRoomType() + ") for " + guest.getFullName() + "?\n\n"
                    + UiHelper.formatDate(checkIn) + " to " + UiHelper.formatDate(checkOut)
                    + ", " + guests + " guest(s).\n"
                    + "A refundable advance of " + UiHelper.formatMoney(BookingPolicy.BOOKING_ADVANCE)
                    + " is charged now.");
            if (!confirmed) {
                return;
            }
            Reservation reservation = reservationService.book(guest, room.getRoomId(), guests, checkIn, checkOut);
            InvoiceController.showDialog(reservation);
            handleSearchAvailability();   // the booked room disappears from the results
        });
    }

    /** Shows the selected room and limits the guest spinner to its maximum occupancy. */
    private void showSelectedRoom(Room room) {
        SpinnerValueFactory.IntegerSpinnerValueFactory factory =
                (SpinnerValueFactory.IntegerSpinnerValueFactory) guestCountSpinner.getValueFactory();
        if (room == null) {
            selectedRoomLabel.setText("Select a room from the results.");
            capacityHintLabel.setText("");
            return;
        }
        RoomType type = room.getRoomType();
        selectedRoomLabel.setText("Room " + room.getRoomId() + " · " + type + " · " + room.getBedType()
                + " bed\n" + UiHelper.formatMoney(type.getDailyRate()) + " per night");
        factory.setMax(type.getMaxOccupancy());
        capacityHintLabel.setText(type.getBaseCapacity() + " guests included. Each extra guest (up to "
                + type.getMaxOccupancy() + " in total) costs " + UiHelper.formatMoney(type.getExtraGuestCharge())
                + " per night.");
    }
}
```

#### src/main/java/com/smartstay/controller/DashboardController.java

```
package com.smartstay.controller;

import com.smartstay.model.Reservation;
import com.smartstay.model.Room;
import com.smartstay.model.RoomStatus;
import com.smartstay.service.ReservationSearch;
import com.smartstay.service.ReservationService;
import com.smartstay.service.RoomService;
import com.smartstay.util.UiHelper;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Administrator overview: room and booking counts plus the next week's check-ins. */
public class DashboardController {

    private static final int UPCOMING_DAYS = 7;

    @FXML
    private Label dateLabel;
    @FXML
    private Label totalRoomsLabel;
    @FXML
    private Label availableRoomsLabel;
    @FXML
    private Label maintenanceRoomsLabel;
    @FXML
    private Label todayCheckInsLabel;
    @FXML
    private Label upcomingBookingsLabel;
    @FXML
    private TableView<Reservation> upcomingTable;

    private final RoomService roomService = new RoomService();
    private final ReservationService reservationService = new ReservationService();

    @FXML
    private void initialize() {
        UiHelper.addColumn(upcomingTable, "Check-in", r -> UiHelper.formatDate(r.getCheckIn()));
        UiHelper.addColumn(upcomingTable, "Booking #", r -> String.valueOf(r.getBookingId()));
        UiHelper.addColumn(upcomingTable, "Guest", r -> r.getGuest().getFullName());
        UiHelper.addColumn(upcomingTable, "Room", r -> r.getRoom().getRoomId());
        UiHelper.addColumn(upcomingTable, "Type", r -> r.getRoom().getRoomType().getDisplayName());
        UiHelper.addColumn(upcomingTable, "Nights", r -> String.valueOf(r.getNights()));
        UiHelper.addColumn(upcomingTable, "Guests", r -> String.valueOf(r.getNumberOfGuests()));
        upcomingTable.setPlaceholder(new Label("No check-ins in the next " + UPCOMING_DAYS + " days."));
        upcomingTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        UiHelper.run(this::refresh);
    }

    private void refresh() {
        LocalDate today = LocalDate.now();
        dateLabel.setText("Overview for " + UiHelper.formatDate(today));

        List<Room> rooms = roomService.findAllRooms();
        int available = 0;
        int maintenance = 0;
        for (Room room : rooms) {
            if (room.getStatus() == RoomStatus.AVAILABLE) {
                available++;
            } else if (room.getStatus() == RoomStatus.UNDER_MAINTENANCE) {
                maintenance++;
            }
        }
        totalRoomsLabel.setText(String.valueOf(rooms.size()));
        availableRoomsLabel.setText(String.valueOf(available));
        maintenanceRoomsLabel.setText(String.valueOf(maintenance));

        // Reservations are already sorted by check-in date in the search index.
        ReservationSearch search = reservationService.buildSearchIndex();
        int checkInsToday = 0;
        for (Reservation reservation : search.findByCheckInDate(today)) {   // binary search
            if (reservation.isActive()) {
                checkInsToday++;
            }
        }
        int upcoming = 0;
        List<Reservation> nextWeek = new ArrayList<>();
        LocalDate horizon = today.plusDays(UPCOMING_DAYS);
        for (Reservation reservation : search.getSortedByCheckIn()) {
            if (!reservation.isActive() || reservation.getCheckIn().isBefore(today)) {
                continue;
            }
            if (reservation.getCheckIn().isAfter(today)) {
                upcoming++;
            }
            if (!reservation.getCheckIn().isAfter(horizon)) {
                nextWeek.add(reservation);
            }
        }
        todayCheckInsLabel.setText(String.valueOf(checkInsToday));
        upcomingBookingsLabel.setText(String.valueOf(upcoming));
        upcomingTable.setItems(FXCollections.observableArrayList(nextWeek));
    }
}
```

#### src/main/java/com/smartstay/controller/GuestController.java

```
package com.smartstay.controller;

import com.smartstay.model.Guest;
import com.smartstay.service.GuestService;
import com.smartstay.util.UiHelper;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;

/** Guest registration (everyone) and guest-record search. */
public class GuestController {

    @FXML
    private TextField nicPassportField;
    @FXML
    private TextField fullNameField;
    @FXML
    private TextField contactNumberField;
    @FXML
    private TextField emailField;
    @FXML
    private TextField searchField;
    @FXML
    private VBox guestListPane;
    @FXML
    private TableView<Guest> guestTable;

    private final GuestService guestService = new GuestService();

    @FXML
    private void initialize() {
        UiHelper.addColumn(guestTable, "NIC / Passport", Guest::getNicPassport);
        UiHelper.addColumn(guestTable, "Full name", Guest::getFullName);
        UiHelper.addColumn(guestTable, "Contact number", Guest::getContactNumber);
        UiHelper.addColumn(guestTable, "Email", Guest::getEmail);
        guestTable.setPlaceholder(new Label("No guests match your search."));
        guestTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
    }

    /** Called by the main controller after loading: shows the guest list to administrators only. */
    public void setAdminMode(boolean admin) {
        guestListPane.setVisible(admin);
        guestListPane.setManaged(admin);
        if (admin) {
            handleSearch();
        }
    }

    @FXML
    private void handleRegister() {
        UiHelper.run(() -> {
            Guest guest = guestService.register(nicPassportField.getText(), fullNameField.getText(),
                    contactNumberField.getText(), emailField.getText());
            clearForm();
            if (guestListPane.isVisible()) {
                handleSearch();
            }
            UiHelper.showInfo("Guest registered", guest.getFullName() + " is now registered.\n\n"
                    + "Use NIC/Passport " + guest.getNicPassport() + " when booking a room.");
        });
    }

    @FXML
    private void handleSearch() {
        UiHelper.run(() -> guestTable.setItems(
                FXCollections.observableArrayList(guestService.search(searchField.getText()))));
    }

    @FXML
    private void clearForm() {
        for (TextField field : new TextField[]{nicPassportField, fullNameField, contactNumberField, emailField}) {
            field.clear();
        }
        nicPassportField.requestFocus();
    }
}
```

#### src/main/java/com/smartstay/controller/InvoiceController.java

```
package com.smartstay.controller;

import com.smartstay.SmartStayApp;
import com.smartstay.billing.DiscountStrategy;
import com.smartstay.model.Guest;
import com.smartstay.model.Invoice;
import com.smartstay.model.Reservation;
import com.smartstay.model.Room;
import com.smartstay.model.RoomType;
import com.smartstay.util.UiHelper;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.GridPane;
import javafx.stage.Modality;
import javafx.stage.Stage;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;

/** Detailed invoice dialog showing every item the brief requires. */
public class InvoiceController {

    @FXML
    private Label invoiceMetaLabel;
    @FXML
    private Label statusBanner;
    @FXML
    private Label guestDetailsLabel;
    @FXML
    private Label roomDetailsLabel;
    @FXML
    private Label stayDetailsLabel;
    @FXML
    private GridPane breakdownGrid;
    @FXML
    private Label finalCaptionLabel;
    @FXML
    private Label finalAmountLabel;

    /** Opens the invoice of a reservation in a modal window. */
    public static void showDialog(Reservation reservation) {
        try {
            FXMLLoader loader = new FXMLLoader(InvoiceController.class.getResource("/fxml/invoice.fxml"));
            Parent root = loader.load();
            InvoiceController controller = loader.getController();
            controller.setReservation(reservation);
            Scene scene = new Scene(root);
            scene.getStylesheets().add(
                    InvoiceController.class.getResource(SmartStayApp.STYLESHEET).toExternalForm());
            Stage stage = new Stage();
            stage.initModality(Modality.APPLICATION_MODAL);
            stage.setTitle("Invoice - Booking #" + reservation.getBookingId());
            stage.setScene(scene);
            stage.showAndWait();
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot load invoice.fxml", e);
        }
    }

    public void setReservation(Reservation reservation) {
        Invoice invoice = reservation.getInvoice();
        Guest guest = reservation.getGuest();
        Room room = reservation.getRoom();
        RoomType type = room.getRoomType();

        invoiceMetaLabel.setText("Invoice #" + invoice.getInvoiceId() + "  ·  Booking #"
                + reservation.getBookingId() + "\nIssued " + UiHelper.formatDateTime(invoice.getGeneratedAt()));
        boolean cancelled = !reservation.isActive();
        statusBanner.setVisible(cancelled);
        statusBanner.setManaged(cancelled);
        statusBanner.setText("CANCELLED — this invoice is void and the booking advance is refundable.");

        guestDetailsLabel.setText(guest.getFullName() + "\nNIC/Passport: " + guest.getNicPassport()
                + "\nContact: " + guest.getContactNumber() + "\nEmail: " + guest.getEmail());
        roomDetailsLabel.setText("Room ID: " + room.getRoomId() + "\nRoom type: " + type.getDisplayName()
                + "\nBed type: " + room.getBedType() + "\nDaily rate: " + UiHelper.formatMoney(invoice.getDailyRate())
                + "\nBreakfast: " + (type.hasComplimentaryBreakfast() ? "Complimentary" : "Not included"));
        stayDetailsLabel.setText("Check-in: " + UiHelper.formatDate(reservation.getCheckIn())
                + "\nCheck-out: " + UiHelper.formatDate(reservation.getCheckOut())
                + "\nNights: " + invoice.getNights() + "\nGuests: " + reservation.getNumberOfGuests()
                + " (" + type.getBaseCapacity() + " included)");

        // The five steps of the brief's "Final bill calculation", in order
        int row = 0;
        addLine(row++, "1. Base room charge", UiHelper.formatMoney(invoice.getDailyRate()) + " × "
                + invoice.getNights() + " night(s)", invoice.getBaseCharge(), false);
        addLine(row++, "2. Extra guest charges", invoice.getExtraGuests() + " extra guest(s) × "
                + invoice.getNights() + " night(s)", invoice.getExtraGuestCharge(), false);
        addLine(row++, "3. Discount", DiscountStrategy.forNights(invoice.getNights()).getDescription(),
                invoice.getDiscount().negate(), false);
        addLine(row++, "Subtotal", "", invoice.getSubtotal(), true);
        addLine(row++, "4. Tax", UiHelper.formatPercent(invoice.getTaxRate()) + " (" + type.getDisplayName()
                + ")", invoice.getTax(), false);
        addLine(row++, "Total charges", "", invoice.getTotalBeforeAdvance(), true);
        addLine(row, "5. Less booking advance", "Refundable advance paid at reservation",
                invoice.getAdvance().negate(), false);

        if (cancelled) {
            finalCaptionLabel.setText("Booking cancelled — nothing payable; advance to refund");
            finalAmountLabel.setText(UiHelper.formatMoney(invoice.getAdvance()));
        } else if (invoice.isRefundDue()) {
            finalCaptionLabel.setText("Refund due to guest");
            finalAmountLabel.setText(UiHelper.formatMoney(invoice.getFinalAmount().negate()));
        } else {
            finalCaptionLabel.setText("Final amount payable");
            finalAmountLabel.setText(UiHelper.formatMoney(invoice.getFinalAmount()));
        }
    }

    @FXML
    private void handleClose() {
        ((Stage) finalAmountLabel.getScene().getWindow()).close();
    }

    private void addLine(int row, String item, String detail, BigDecimal amount, boolean emphasised) {
        Label itemLabel = new Label(item);
        Label detailLabel = new Label(detail);
        Label amountLabel = new Label(UiHelper.formatMoney(amount));
        detailLabel.getStyleClass().add("hint");
        if (emphasised) {
            itemLabel.getStyleClass().add("invoice-emphasis");
            amountLabel.getStyleClass().add("invoice-emphasis");
        }
        breakdownGrid.addRow(row, itemLabel, detailLabel, amountLabel);
    }
}
```

#### src/main/java/com/smartstay/controller/LoginController.java

```
package com.smartstay.controller;

import com.smartstay.exception.DataAccessException;
import com.smartstay.exception.ValidationException;
import com.smartstay.model.Administrator;
import com.smartstay.service.AuthService;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;

import java.io.IOException;
import java.io.UncheckedIOException;

/** Start screen: administrator sign-in or guest entry. */
public class LoginController {

    @FXML
    private TextField usernameField;
    @FXML
    private PasswordField passwordField;
    @FXML
    private Label errorLabel;

    private final AuthService authService = new AuthService();

    @FXML
    private void handleLogin() {
        try {
            Administrator admin = authService.login(usernameField.getText(), passwordField.getText());
            openMainWindow(admin);
        } catch (ValidationException | DataAccessException e) {
            // inline message keeps the user on the form instead of a pop-up
            errorLabel.setText(e.getMessage());
            errorLabel.setVisible(true);
            errorLabel.setManaged(true);
            passwordField.clear();
            passwordField.requestFocus();
        }
    }

    @FXML
    private void handleGuestEntry() {
        openMainWindow(null);
    }

    /** Swaps the scene's content to the main shell; admin == null means guest mode. */
    private void openMainWindow(Administrator admin) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/main.fxml"));
            Parent root = loader.load();
            MainController mainController = loader.getController();
            usernameField.getScene().setRoot(root);
            mainController.setCurrentAdmin(admin);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot load main.fxml", e);
        }
    }
}
```

#### src/main/java/com/smartstay/controller/MainController.java

```
package com.smartstay.controller;

import com.smartstay.model.Administrator;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;

/** Application shell: sidebar navigation on the left, the selected screen in the centre. */
public class MainController {

    private static final String ACTIVE_STYLE = "nav-button-active";

    @FXML
    private StackPane contentArea;
    @FXML
    private VBox adminMenu;
    @FXML
    private Label userLabel;
    @FXML
    private Button dashboardButton;
    @FXML
    private Button roomsButton;
    @FXML
    private Button guestsButton;
    @FXML
    private Button bookingButton;
    @FXML
    private Button reservationsButton;
    @FXML
    private Button logoutButton;

    private Administrator currentAdmin;

    /** Configures the menu for an administrator, or for guest mode when admin is null. */
    public void setCurrentAdmin(Administrator admin) {
        this.currentAdmin = admin;
        boolean isAdmin = admin != null;
        adminMenu.setVisible(isAdmin);
        adminMenu.setManaged(isAdmin);
        userLabel.setText(isAdmin ? admin.getFullName() + "\n" + admin.getRole() : "Guest access");
        guestsButton.setText(isAdmin ? "Guests" : "Register");
        logoutButton.setText(isAdmin ? "Sign out" : "Exit guest mode");
        if (isAdmin) {
            showDashboard();
        } else {
            showBooking();
        }
    }

    @FXML
    private void showDashboard() {
        loadView("dashboard.fxml", dashboardButton);
    }

    @FXML
    private void showRooms() {
        loadView("rooms.fxml", roomsButton);
    }

    @FXML
    private void showGuests() {
        GuestController controller = loadView("guests.fxml", guestsButton);
        controller.setAdminMode(currentAdmin != null); // guest list is visible to administrators only
    }

    @FXML
    private void showBooking() {
        loadView("booking.fxml", bookingButton);
    }

    @FXML
    private void showReservations() {
        loadView("reservations.fxml", reservationsButton);
    }

    @FXML
    private void logout() {
        try {
            Parent login = FXMLLoader.load(getClass().getResource("/fxml/login.fxml"));
            contentArea.getScene().setRoot(login);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot load login.fxml", e);
        }
    }

    /** Loads an FXML screen into the content area, highlights its menu button and returns its controller. */
    private <C> C loadView(String fxmlFile, Button navButton) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/" + fxmlFile));
            Parent view = loader.load();
            contentArea.getChildren().setAll(view);
            for (Button button : List.of(dashboardButton, roomsButton, guestsButton, bookingButton, reservationsButton)) {
                button.getStyleClass().remove(ACTIVE_STYLE);
            }
            navButton.getStyleClass().add(ACTIVE_STYLE);
            return loader.getController();
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot load " + fxmlFile, e);
        }
    }
}
```

#### src/main/java/com/smartstay/controller/ReservationController.java

```
package com.smartstay.controller;

import com.smartstay.SmartStayApp;
import com.smartstay.exception.ValidationException;
import com.smartstay.model.Reservation;
import com.smartstay.service.ReservationSearch;
import com.smartstay.service.ReservationService;
import com.smartstay.util.UiHelper;
import javafx.collections.FXCollections;
import javafx.css.PseudoClass;
import javafx.fxml.FXML;
import javafx.scene.control.ButtonType;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** Reservations screen: search, invoice viewing, modification and cancellation. */
public class ReservationController {

    private static final PseudoClass CANCELLED = PseudoClass.getPseudoClass("cancelled");

    @FXML
    private TableView<Reservation> reservationTable;
    @FXML
    private TextField bookingIdField;
    @FXML
    private TextField guestNameField;
    @FXML
    private DatePicker checkInFilterPicker;
    @FXML
    private Label resultLabel;

    private final ReservationService reservationService = new ReservationService();
    private ReservationSearch searchIndex = new ReservationSearch(List.of());

    @FXML
    private void initialize() {
        UiHelper.addColumn(reservationTable, "Booking #", r -> String.valueOf(r.getBookingId()));
        UiHelper.addColumn(reservationTable, "Guest", r -> r.getGuest().getFullName());
        UiHelper.addColumn(reservationTable, "Room", r -> r.getRoom().getRoomId());
        UiHelper.addColumn(reservationTable, "Type", r -> r.getRoom().getRoomType().getDisplayName());
        UiHelper.addColumn(reservationTable, "Check-in", r -> UiHelper.formatDate(r.getCheckIn()))
                .setSortable(false);
        UiHelper.addColumn(reservationTable, "Check-out", r -> UiHelper.formatDate(r.getCheckOut()))
                .setSortable(false);
        UiHelper.addColumn(reservationTable, "Nights", r -> String.valueOf(r.getNights()));
        UiHelper.addColumn(reservationTable, "Guests", r -> String.valueOf(r.getNumberOfGuests()));
        UiHelper.addColumn(reservationTable, "Status", r -> r.getStatus().getLabel());
        UiHelper.addColumn(reservationTable, "Payable", ReservationController::payableText)
                .setSortable(false);
        UiHelper.applyDateFormat(checkInFilterPicker);
        reservationTable.setPlaceholder(new Label("No reservations found."));
        reservationTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        // grey out cancelled reservations
        reservationTable.setRowFactory(table -> new TableRow<>() {
            @Override
            protected void updateItem(Reservation item, boolean empty) {
                super.updateItem(item, empty);
                pseudoClassStateChanged(CANCELLED, item != null && !item.isActive());
            }
        });
        UiHelper.run(this::reload);
    }

    @FXML
    private void handleSearchByBookingId() {
        UiHelper.run(() -> {
            int bookingId = parseBookingId(bookingIdField.getText());
            List<Reservation> result = searchIndex.findByBookingId(bookingId).map(List::of).orElse(List.of());
            show(result, "Booking #" + bookingId);
        });
    }

    @FXML
    private void handleSearchByGuestName() {
        UiHelper.run(() -> {
            String name = guestNameField.getText();
            if (name == null || name.isBlank()) {
                throw new ValidationException("Enter all or part of a guest's name.");
            }
            show(searchIndex.findByGuestName(name), "Guest name contains \"" + name.trim() + "\"");
        });
    }

    @FXML
    private void handleFilterByCheckIn() {
        UiHelper.run(() -> {
            LocalDate date = checkInFilterPicker.getValue();
            if (date == null) {
                throw new ValidationException("Please choose a check-in date.");
            }
            show(searchIndex.findByCheckInDate(date), "Checking in on " + UiHelper.formatDate(date));
        });
    }

    @FXML
    private void handleShowAll() {
        bookingIdField.clear();
        guestNameField.clear();
        checkInFilterPicker.setValue(null);
        UiHelper.run(this::reload);
    }

    @FXML
    private void handleViewInvoice() {
        UiHelper.run(() -> InvoiceController.showDialog(requireSelection()));
    }

    @FXML
    private void handleModify() {
        UiHelper.run(() -> {
            Reservation selected = requireSelection();
            reservationService.checkChangeAllowed(selected);   // fail before the user fills in the dialog
            showModifyDialog(selected).ifPresent(changes -> {
                Reservation updated = reservationService.modify(selected.getBookingId(),
                        changes.checkIn(), changes.checkOut(), changes.guests());
                reload();
                InvoiceController.showDialog(updated);
            });
        });
    }

    @FXML
    private void handleCancel() {
        UiHelper.run(() -> {
            Reservation selected = requireSelection();
            reservationService.checkChangeAllowed(selected);
            if (UiHelper.confirm("Cancel booking #" + selected.getBookingId() + " for "
                    + selected.getGuest().getFullName() + " (room " + selected.getRoom().getRoomId() + ", "
                    + UiHelper.formatDate(selected.getCheckIn()) + " to "
                    + UiHelper.formatDate(selected.getCheckOut()) + ")?\n\n"
                    + "The refundable advance of " + UiHelper.formatMoney(selected.getAdvancePaid())
                    + " will be returned to the guest.")) {
                reservationService.cancel(selected.getBookingId());
                reload();
                UiHelper.showInfo("Reservation cancelled",
                        "Booking #" + selected.getBookingId() + " was cancelled and its dates are free again.");
            }
        });
    }

    /** Reloads reservations from the database and rebuilds the search index. */
    private void reload() {
        searchIndex = reservationService.buildSearchIndex();
        show(searchIndex.getSortedByCheckIn(), "All reservations (sorted by check-in date)");
    }

    private void show(List<Reservation> reservations, String description) {
        reservationTable.setItems(FXCollections.observableArrayList(reservations));
        resultLabel.setText(description + " — " + reservations.size() + " result(s)");
    }

    private Reservation requireSelection() {
        Reservation selected = reservationTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            throw new ValidationException("Please select a reservation in the table first.");
        }
        return selected;
    }

    /** "LKR 5,400.00", "Refund LKR 3,400.00" when the advance exceeds the bill, or "Void" if cancelled. */
    private static String payableText(Reservation reservation) {
        if (!reservation.isActive()) {
            return "Void";
        }
        if (reservation.getInvoice() == null) {
            return "-";
        }
        if (reservation.getInvoice().isRefundDue()) {
            return "Refund " + UiHelper.formatMoney(reservation.getInvoice().getFinalAmount().negate());
        }
        return UiHelper.formatMoney(reservation.getInvoice().getFinalAmount());
    }

    private static int parseBookingId(String text) {
        try {
            return Integer.parseInt(text.trim());
        } catch (NumberFormatException | NullPointerException e) {
            throw new ValidationException("Booking ID must be a number, e.g. 1002.");
        }
    }

    /** New values entered in the modify dialog. */
    private record StayChanges(LocalDate checkIn, LocalDate checkOut, int guests) {
    }

    /** Dialog pre-filled with the current dates and guest count; empty if the user cancels. */
    private Optional<StayChanges> showModifyDialog(Reservation reservation) {
        DatePicker checkIn = new DatePicker(reservation.getCheckIn());
        DatePicker checkOut = new DatePicker(reservation.getCheckOut());
        UiHelper.configureStayPickers(checkIn, checkOut);
        int maxGuests = reservation.getRoom().getRoomType().getMaxOccupancy();
        Spinner<Integer> guests = new Spinner<>(1, maxGuests, Math.min(reservation.getNumberOfGuests(), maxGuests));

        GridPane form = new GridPane();
        form.setHgap(12);
        form.setVgap(10);
        form.addRow(0, new Label("Check-in"), checkIn);
        form.addRow(1, new Label("Check-out"), checkOut);
        form.addRow(2, new Label("Guests (max " + maxGuests + ")"), guests);

        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Modify booking #" + reservation.getBookingId());
        dialog.setHeaderText("Room " + reservation.getRoom().getRoomId() + " · "
                + reservation.getGuest().getFullName() + "\nThe invoice will be recalculated.");
        dialog.getDialogPane().setContent(form);
        dialog.getDialogPane().getButtonTypes().setAll(ButtonType.OK, ButtonType.CANCEL);
        dialog.getDialogPane().getStylesheets().add(
                getClass().getResource(SmartStayApp.STYLESHEET).toExternalForm());

        return dialog.showAndWait()
                .filter(button -> button == ButtonType.OK)
                .map(button -> new StayChanges(checkIn.getValue(), checkOut.getValue(), guests.getValue()));
    }
}
```

#### src/main/java/com/smartstay/controller/RoomController.java

```
package com.smartstay.controller;

import com.smartstay.exception.ValidationException;
import com.smartstay.model.BedType;
import com.smartstay.model.Room;
import com.smartstay.model.RoomStatus;
import com.smartstay.model.RoomType;
import com.smartstay.service.RoomService;
import com.smartstay.util.UiHelper;
import javafx.collections.FXCollections;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;

import java.util.List;

/** Administrator room management: add, update, remove, change status, view and filter rooms. */
public class RoomController {

    @FXML
    private TableView<Room> roomTable;
    @FXML
    private Label formTitleLabel;
    @FXML
    private TextField roomIdField;
    @FXML
    private ComboBox<RoomType> roomTypeCombo;
    @FXML
    private ComboBox<BedType> bedTypeCombo;
    @FXML
    private ComboBox<RoomStatus> statusCombo;
    @FXML
    private ComboBox<RoomType> filterTypeCombo;
    @FXML
    private ComboBox<RoomStatus> filterStatusCombo;
    @FXML
    private ComboBox<BedType> filterBedCombo;
    @FXML
    private Button addButton;
    @FXML
    private Button updateButton;
    @FXML
    private Button removeButton;

    private final RoomService roomService = new RoomService();
    private List<Room> allRooms = List.of();

    @FXML
    private void initialize() {
        UiHelper.addColumn(roomTable, "Room ID", Room::getRoomId);
        UiHelper.addColumn(roomTable, "Type", r -> r.getRoomType().getDisplayName());
        UiHelper.addColumn(roomTable, "Bed", r -> r.getBedType().getLabel());
        UiHelper.addColumn(roomTable, "Daily rate", r -> UiHelper.formatMoney(r.getDailyRate()))
                .setSortable(false);
        UiHelper.addColumn(roomTable, "Breakfast", r -> r.getRoomType().hasComplimentaryBreakfast() ? "Yes" : "No");
        UiHelper.addColumn(roomTable, "Capacity", r -> r.getRoomType().getBaseCapacity()
                + " (max " + r.getRoomType().getMaxOccupancy() + ")");
        UiHelper.addColumn(roomTable, "Status", r -> r.getStatus().getLabel());
        roomTable.setPlaceholder(new Label("No rooms match the selected filters."));
        roomTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        roomTable.getSelectionModel().selectedItemProperty()
                .addListener((observable, oldRoom, room) -> showInForm(room));

        UiHelper.run(() -> {
            List<RoomType> roomTypes = roomService.findAllRoomTypes();
            roomTypeCombo.setItems(FXCollections.observableArrayList(roomTypes));
            filterTypeCombo.setItems(FXCollections.observableArrayList(roomTypes));
        });
        bedTypeCombo.setItems(FXCollections.observableArrayList(BedType.values()));
        filterBedCombo.setItems(FXCollections.observableArrayList(BedType.values()));
        statusCombo.setItems(FXCollections.observableArrayList(RoomStatus.values()));
        filterStatusCombo.setItems(FXCollections.observableArrayList(RoomStatus.values()));
        statusCombo.setValue(RoomStatus.AVAILABLE);
        for (ComboBox<?> combo : List.of(roomTypeCombo, bedTypeCombo, filterTypeCombo, filterStatusCombo, filterBedCombo)) {
            UiHelper.keepPromptText(combo);
        }
        setEditMode(false);
        UiHelper.run(this::refreshTable);
    }

    @FXML
    private void handleAdd() {
        UiHelper.run(() -> {
            Room room = roomService.addRoom(roomIdField.getText(), roomTypeCombo.getValue(),
                    bedTypeCombo.getValue(), statusCombo.getValue());
            refreshTable();
            handleClearForm();
            UiHelper.showInfo("Room added", "Room " + room.getRoomId() + " (" + room.getRoomType()
                    + ", " + room.getBedType() + " bed) was added.");
        });
    }

    @FXML
    private void handleUpdate() {
        UiHelper.run(() -> {
            Room selected = requireSelection();
            // build a new object so the table's copy is untouched if validation fails
            Room changed = new Room(selected.getRoomId(), roomTypeCombo.getValue(),
                    bedTypeCombo.getValue(), statusCombo.getValue());
            roomService.updateRoom(changed);
            refreshTable();
            selectRoom(changed.getRoomId());
            UiHelper.showInfo("Room updated", "Room " + changed.getRoomId() + " was updated.");
        });
    }

    @FXML
    private void handleRemove() {
        UiHelper.run(() -> {
            Room selected = requireSelection();
            if (UiHelper.confirm("Remove room " + selected.getRoomId() + "?\n\n"
                    + "It will no longer appear in searches. Rooms with current or upcoming "
                    + "reservations cannot be removed.")) {
                roomService.removeRoom(selected.getRoomId());
                refreshTable();
                handleClearForm();
                UiHelper.showInfo("Room removed", "Room " + selected.getRoomId() + " was removed.");
            }
        });
    }

    /** Quick status buttons below the table; each button's userData holds the status name. */
    @FXML
    private void handleChangeStatus(ActionEvent event) {
        UiHelper.run(() -> {
            Room selected = requireSelection();
            RoomStatus status = RoomStatus.valueOf((String) ((Node) event.getSource()).getUserData());
            roomService.changeStatus(selected.getRoomId(), status);
            refreshTable();
            selectRoom(selected.getRoomId());
        });
    }

    @FXML
    private void handleFilter() {
        roomTable.setItems(FXCollections.observableArrayList(roomService.filterRooms(allRooms,
                filterTypeCombo.getValue(), filterStatusCombo.getValue(), filterBedCombo.getValue())));
    }

    @FXML
    private void handleClearFilter() {
        filterTypeCombo.setValue(null);
        filterStatusCombo.setValue(null);
        filterBedCombo.setValue(null);
        handleFilter();
    }

    @FXML
    private void handleClearForm() {
        roomTable.getSelectionModel().clearSelection();
        showInForm(null);
    }

    private void refreshTable() {
        allRooms = roomService.findAllRooms();
        handleFilter();
    }

    /** Fills the form with the selected room (edit mode) or resets it (add mode). */
    private void showInForm(Room room) {
        setEditMode(room != null);
        roomIdField.setText(room == null ? "" : room.getRoomId());
        roomTypeCombo.setValue(room == null ? null : room.getRoomType());
        bedTypeCombo.setValue(room == null ? null : room.getBedType());
        statusCombo.setValue(room == null ? RoomStatus.AVAILABLE : room.getStatus());
    }

    private void setEditMode(boolean editing) {
        formTitleLabel.setText(editing ? "Edit room" : "Add a room");
        roomIdField.setDisable(editing);           // the ID is the primary key and cannot change
        addButton.setVisible(!editing);
        addButton.setManaged(!editing);
        for (Button button : List.of(updateButton, removeButton)) {
            button.setVisible(editing);
            button.setManaged(editing);
        }
    }

    private void selectRoom(String roomId) {
        for (Room room : roomTable.getItems()) {
            if (room.getRoomId().equals(roomId)) {
                roomTable.getSelectionModel().select(room);
                return;
            }
        }
    }

    private Room requireSelection() {
        Room selected = roomTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            throw new ValidationException("Please select a room in the table first.");
        }
        return selected;
    }
}
```

### Application entry points and UI utilities

#### src/main/java/com/smartstay/Launcher.java

```
package com.smartstay;

import javafx.application.Application;

/** Entry point. */
public class Launcher {

    public static void main(String[] args) {
        Application.launch(SmartStayApp.class, args);
    }
}
```

#### src/main/java/com/smartstay/SmartStayApp.java

```
package com.smartstay;

import com.smartstay.config.DatabaseConnection;
import com.smartstay.exception.DataAccessException;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.stage.Stage;

import java.io.IOException;
import java.sql.Connection;
import java.sql.SQLException;

/** JavaFX application: checks the database, then shows the login screen. */
public class SmartStayApp extends Application {

    public static final String STYLESHEET = "/css/smartstay.css";

    @Override
    public void start(Stage primaryStage) throws IOException {
        if (!isDatabaseReachable()) {
            return; // an error dialog has been shown and the app is closing
        }
        Parent root = FXMLLoader.load(getClass().getResource("/fxml/login.fxml"));
        Scene scene = new Scene(root, 1100, 700);
        scene.getStylesheets().add(getClass().getResource(STYLESHEET).toExternalForm());
        primaryStage.setTitle("SmartStay Hotel Booking System");
        primaryStage.setMinWidth(1000);
        primaryStage.setMinHeight(650);
        primaryStage.setScene(scene);
        primaryStage.setMaximized(true);   // tables need the width; min size keeps small screens usable
        primaryStage.show();
    }

    /** Fails fast with a clear message instead of crashing later on the first query. */
    private boolean isDatabaseReachable() {
        try (Connection connection = DatabaseConnection.getInstance().getConnection()) {
            return connection.isValid(3);
        } catch (DataAccessException | SQLException e) {
            Alert alert = new Alert(Alert.AlertType.ERROR, e.getMessage());
            alert.setHeaderText("Database unavailable");
            alert.showAndWait();
            Platform.exit();
            return false;
        }
    }
}
```

#### src/main/java/com/smartstay/util/UiHelper.java

```
package com.smartstay.util;

import com.smartstay.SmartStayApp;
import com.smartstay.config.BookingPolicy;
import com.smartstay.exception.DataAccessException;
import com.smartstay.exception.ValidationException;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.css.PseudoClass;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DateCell;
import javafx.scene.control.DatePicker;
import javafx.scene.control.ListCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.Region;
import javafx.util.converter.LocalDateStringConverter;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.function.Function;

/** Reusable UI helpers shared by all controllers (dialogs, formatting, tables, date pickers). */
public final class UiHelper {

    private static final PseudoClass PROMPT = PseudoClass.getPseudoClass("prompt");
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH);
    private static final DateTimeFormatter INPUT_DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter DATE_TIME_FORMAT =
            DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm", Locale.ENGLISH);

    private UiHelper() {
    }

    public static void showError(String message) {
        Alert alert = createAlert(Alert.AlertType.ERROR, "Action not completed", message);
        alert.showAndWait();
    }

    public static void showInfo(String title, String message) {
        Alert alert = createAlert(Alert.AlertType.INFORMATION, title, message);
        alert.showAndWait();
    }

    /** Yes/No confirmation for destructive or chargeable actions. Returns true on Yes. */
    public static boolean confirm(String message) {
        Alert alert = createAlert(Alert.AlertType.CONFIRMATION, "Please confirm", message);
        alert.getButtonTypes().setAll(ButtonType.YES, ButtonType.NO);
        return alert.showAndWait().orElse(ButtonType.NO) == ButtonType.YES;
    }

    /** Runs a UI action and turns expected failures into friendly dialogs. */
    public static void run(Runnable action) {
        try {
            action.run();
        } catch (ValidationException e) {
            showError(e.getMessage());
        } catch (DataAccessException e) {
            showError("A database error occurred, so nothing was changed.\n\n" + e.getMessage());
        }
    }

    /** "LKR 63,382.40" - always two decimals, thousands separators. */
    public static String formatMoney(BigDecimal amount) {
        DecimalFormat format = new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(Locale.US));
        return "LKR " + format.format(amount);
    }

    /** 0.1200 -> "12%". */
    public static String formatPercent(BigDecimal rate) {
        return rate.movePointRight(2).stripTrailingZeros().toPlainString() + "%";
    }

    public static String formatDate(LocalDate date) {
        return date.format(DATE_FORMAT);
    }

    public static String formatDateTime(LocalDateTime dateTime) {
        return dateTime.format(DATE_TIME_FORMAT);
    }

    /** Adds a read-only text column to a table and returns it. */
    public static <T> TableColumn<T, String> addColumn(TableView<T> table, String title, Function<T, String> getter) {
        TableColumn<T, String> column = new TableColumn<>(title);
        column.setCellValueFactory(cell -> new ReadOnlyStringWrapper(getter.apply(cell.getValue())));
        table.getColumns().add(column);
        return column;
    }

    /** Guides the user to valid dates by disabling impossible check-in and check-out days. */
    public static void configureStayPickers(DatePicker checkInPicker, DatePicker checkOutPicker) {
        applyDateFormat(checkInPicker);
        applyDateFormat(checkOutPicker);
        LocalDate earliestCheckIn = LocalDate.now().plusDays(BookingPolicy.MIN_DAYS_IN_ADVANCE);
        checkInPicker.setDayCellFactory(picker -> new DateCell() {
            @Override
            public void updateItem(LocalDate date, boolean empty) {
                super.updateItem(date, empty);
                setDisable(empty || date.isBefore(earliestCheckIn));
            }
        });
        checkOutPicker.setDayCellFactory(picker -> new DateCell() {
            @Override
            public void updateItem(LocalDate date, boolean empty) {
                super.updateItem(date, empty);
                LocalDate checkIn = checkInPicker.getValue();
                LocalDate firstAllowed = checkIn != null ? checkIn.plusDays(1) : earliestCheckIn.plusDays(1);
                setDisable(empty || date.isBefore(firstAllowed));
            }
        });
        checkInPicker.valueProperty().addListener((observable, oldValue, newCheckIn) -> {
            LocalDate checkOut = checkOutPicker.getValue();
            if (newCheckIn != null && (checkOut == null || !checkOut.isAfter(newCheckIn))) {
                checkOutPicker.setValue(newCheckIn.plusDays(1));
            }
        });
    }

    /** Day/month/year entry and display (Sri Lankan convention) instead of the OS locale default. */
    public static void applyDateFormat(DatePicker picker) {
        picker.setConverter(new LocalDateStringConverter(INPUT_DATE_FORMAT, INPUT_DATE_FORMAT));
        picker.setPromptText("dd/mm/yyyy");
    }

    /** Works around a JavaFX quirk: once a ComboBox value is set back to null its prompt text disappears. */
    public static <T> void keepPromptText(ComboBox<T> comboBox) {
        comboBox.setButtonCell(new ListCell<>() {
            @Override
            protected void updateItem(T item, boolean empty) {
                super.updateItem(item, empty);
                boolean showPrompt = empty || item == null;
                setText(showPrompt ? comboBox.getPromptText() : item.toString());
                pseudoClassStateChanged(PROMPT, showPrompt);
            }
        });
    }

    private static Alert createAlert(Alert.AlertType type, String title, String message) {
        Alert alert = new Alert(type, message);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.getDialogPane().getStylesheets().add(
                UiHelper.class.getResource(SmartStayApp.STYLESHEET).toExternalForm());
        alert.getDialogPane().setMinWidth(420);
        alert.getDialogPane().setMinHeight(Region.USE_PREF_SIZE);   // grow to fit long messages instead of "..."
        return alert;
    }
}
```

### Unit and integration tests (JUnit 5)

#### src/test/java/com/smartstay/billing/InvoiceCalculatorTest.java

```
package com.smartstay.billing;

import com.smartstay.TestData;
import com.smartstay.model.Invoice;
import com.smartstay.model.Reservation;
import com.smartstay.model.RoomStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Verifies the brief's 5-step bill calculation, including boundary cases. */
class InvoiceCalculatorTest {

    private static final LocalDate CHECK_IN = LocalDate.of(2026, 12, 1);

    private final InvoiceCalculator calculator = new InvoiceCalculator();

    private Invoice invoiceFor(String type, int nights, int guests) {
        Reservation reservation = TestData.confirmed(1,
                TestData.room("101", TestData.roomType(type), RoomStatus.AVAILABLE),
                CHECK_IN, CHECK_IN.plusDays(nights), guests);
        return calculator.calculate(reservation);
    }

    /** The first 8 rows are the seed invoices #1001-#1008 in sample-data.sql. */
    @ParameterizedTest(name = "{0}, {1} nights, {2} guests -> payable {7}")
    @CsvSource({
            // type,       nights, guests, base,     extra,    discount, tax,      final
            "STANDARD,      2, 2, 12000.00,     0.00,     0.00,  1200.00,   3200.00",
            "DELUXE,        6, 4, 54000.00, 18000.00,  6480.00,  7862.40,  63382.40",
            "SUITE,         2, 3, 28000.00,     0.00,     0.00,  4200.00,  22200.00",
            "FAMILY_SUITE,  5, 6, 90000.00, 25000.00, 10800.00, 15630.00, 109830.00",
            "STANDARD,      4, 1, 24000.00,     0.00,     0.00,  2400.00,  16400.00",
            "DELUXE,        4, 2, 36000.00,     0.00,     0.00,  4320.00,  30320.00",
            "STANDARD,      3, 2, 18000.00,     0.00,     0.00,  1800.00,   9800.00",
            "STANDARD,      1, 1,  6000.00,     0.00,     0.00,   600.00,  -3400.00",
            // boundaries: 4 nights (no discount) vs 5 nights (discount); capacity vs capacity+1
            "DELUXE,        4, 3, 36000.00,  6000.00,     0.00,  5040.00,  37040.00",
            "DELUXE,        5, 2, 45000.00,     0.00,  5400.00,  4752.00,  34352.00",
            "SUITE,         1, 3, 14000.00,     0.00,     0.00,  2100.00,   6100.00",
            "SUITE,         1, 4, 14000.00,  2000.00,     0.00,  2400.00,   8400.00"
    })
    void calculatesEveryStepInOrder(String type, int nights, int guests, String base, String extra,
                                    String discount, String tax, String finalAmount) {
        Invoice invoice = invoiceFor(type, nights, guests);

        assertEquals(nights, invoice.getNights());
        assertEquals(new BigDecimal(base), invoice.getBaseCharge(), "step 1 base charge");
        assertEquals(new BigDecimal(extra), invoice.getExtraGuestCharge(), "step 2 extra guests");
        assertEquals(new BigDecimal(discount), invoice.getDiscount(), "step 3 discount");
        assertEquals(new BigDecimal(tax), invoice.getTax(), "step 4 tax");
        assertEquals(new BigDecimal("10000.00"), invoice.getAdvance(), "step 5 advance");
        assertEquals(new BigDecimal(finalAmount), invoice.getFinalAmount(), "final payable");
    }

    @Test
    void totalsAreConsistent() {
        Invoice invoice = invoiceFor("DELUXE", 6, 4);
        assertEquals(new BigDecimal("65520.00"), invoice.getSubtotal());
        assertEquals(new BigDecimal("73382.40"), invoice.getTotalBeforeAdvance());
        assertEquals(invoice.getTotalBeforeAdvance().subtract(invoice.getAdvance()), invoice.getFinalAmount());
        assertEquals(2, invoice.getExtraGuests());
    }

    @Test
    void refundIsDueWhenAdvanceExceedsBill() {
        assertTrue(invoiceFor("STANDARD", 1, 1).isRefundDue());
        assertFalse(invoiceFor("STANDARD", 2, 2).isRefundDue());
    }

    @Test
    void discountStrategyFactoryUsesFiveNightThreshold() {
        assertInstanceOf(NoDiscount.class, DiscountStrategy.forNights(4));
        assertInstanceOf(LongStayDiscount.class, DiscountStrategy.forNights(5));
        assertEquals("Long-stay discount (12% of base charge)", DiscountStrategy.forNights(7).getDescription());
    }
}
```

#### src/test/java/com/smartstay/DatabaseIntegrationTest.java

```
package com.smartstay;

import com.smartstay.billing.InvoiceCalculator;
import com.smartstay.config.DatabaseConnection;
import com.smartstay.exception.ValidationException;
import com.smartstay.model.Invoice;
import com.smartstay.model.Reservation;
import com.smartstay.model.RoomType;
import com.smartstay.service.AuthService;
import com.smartstay.service.ReservationService;
import com.smartstay.service.RoomService;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.sql.Connection;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Read-only checks against the real MySQL database loaded with
 * database/schema.sql + sample-data.sql. Skipped (not failed) when MySQL is not running.
 */
class DatabaseIntegrationTest {

    @BeforeAll
    static void requireDatabase() {
        boolean reachable;
        try (Connection connection = DatabaseConnection.getInstance().getConnection()) {
            reachable = connection.isValid(3);
        } catch (Exception e) {
            reachable = false;
        }
        assumeTrue(reachable, "MySQL not reachable - integration tests skipped");
    }

    @Test
    void roomPackagesMatchTableOneOfTheBrief() {
        List<RoomType> types = new RoomService().findAllRoomTypes();
        assertEquals(List.of("Standard", "Deluxe", "Suite", "Family Suite"),
                types.stream().map(RoomType::getDisplayName).toList());
        assertEquals(new BigDecimal("18000.00"), types.get(3).getDailyRate());
        assertEquals(new BigDecimal("0.1200"), types.get(1).getTaxRate());
    }

    /** Cross-checks every stored seed invoice against the Java calculator. */
    @Test
    void storedInvoicesMatchCalculator() {
        InvoiceCalculator calculator = new InvoiceCalculator();
        List<Reservation> reservations = new ReservationService().findAll();
        assertTrue(reservations.size() >= 8);
        for (Reservation reservation : reservations) {
            Invoice stored = reservation.getInvoice();
            assertNotNull(stored, "invoice for #" + reservation.getBookingId());
            Invoice expected = calculator.calculate(reservation);
            String label = "booking #" + reservation.getBookingId();
            assertEquals(expected.getBaseCharge(), stored.getBaseCharge(), label);
            assertEquals(expected.getExtraGuestCharge(), stored.getExtraGuestCharge(), label);
            assertEquals(expected.getDiscount(), stored.getDiscount(), label);
            assertEquals(expected.getTax(), stored.getTax(), label);
            assertEquals(expected.getFinalAmount(), stored.getFinalAmount(), label);
        }
    }

    @Test
    void adminLoginAcceptsCorrectPasswordOnly() {
        AuthService auth = new AuthService();
        assertEquals("admin", auth.login("admin", "Admin@123").getUsername());
        assertThrows(ValidationException.class, () -> auth.login("admin", "wrong"));
        assertThrows(ValidationException.class, () -> auth.login("nobody", "Admin@123"));
    }
}
```

#### src/test/java/com/smartstay/model/ModelValidationTest.java

```
package com.smartstay.model;

import com.smartstay.TestData;
import com.smartstay.exception.ValidationException;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Encapsulation: entities reject invalid data at construction / in setters. */
class ModelValidationTest {

    @Test
    void validGuestIsNormalised() {
        Guest guest = new Guest(0, " 958765432v ", " Kavindi Silva ", "077-123 4567", "k@example.com");
        assertEquals("958765432V", guest.getNicPassport());
        assertEquals("Kavindi Silva", guest.getFullName());
        assertEquals("0771234567", guest.getContactNumber());
        assertEquals("Guest", guest.getRole());
    }

    @Test
    void guestRequiresEveryField() {
        assertThrows(ValidationException.class, () -> new Guest(0, "", "A B", "0771234567", "a@b.com"));
        assertThrows(ValidationException.class, () -> new Guest(0, "N1234567", " ", "0771234567", "a@b.com"));
        assertThrows(ValidationException.class, () -> new Guest(0, "N1234567", "A B", null, "a@b.com"));
        assertThrows(ValidationException.class, () -> new Guest(0, "N1234567", "A B", "0771234567", ""));
    }

    @Test
    void guestRejectsMalformedValues() {
        assertThrows(ValidationException.class, () -> new Guest(0, "12", "A B", "0771234567", "a@b.com"));
        assertThrows(ValidationException.class, () -> new Guest(0, "N1234567", "R2D2", "0771234567", "a@b.com"));
        assertThrows(ValidationException.class, () -> new Guest(0, "N1234567", "A B", "phone", "a@b.com"));
        assertThrows(ValidationException.class, () -> new Guest(0, "N1234567", "A B", "0771234567", "not-an-email"));
    }

    @Test
    void roomValidatesIdAndRequiredFields() {
        Room room = new Room(" a-12 ", TestData.SUITE, BedType.KING, RoomStatus.AVAILABLE);
        assertEquals("A-12", room.getRoomId());
        assertEquals(TestData.SUITE.getDailyRate(), room.getDailyRate());
        assertThrows(ValidationException.class,
                () -> new Room("10 1", TestData.SUITE, BedType.KING, RoomStatus.AVAILABLE));
        assertThrows(ValidationException.class,
                () -> new Room("101", null, BedType.KING, RoomStatus.AVAILABLE));
        assertThrows(ValidationException.class, () -> room.setStatus(null));
    }

    @Test
    void reservationComputesNightsAndOverlap() {
        Room room = TestData.room("101", TestData.STANDARD, RoomStatus.AVAILABLE);
        Reservation stay = TestData.confirmed(1, room, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 6), 2);
        assertEquals(5, stay.getNights());
        assertTrue(stay.overlaps(LocalDate.of(2026, 12, 5), LocalDate.of(2026, 12, 8)));
        assertFalse(stay.overlaps(LocalDate.of(2026, 12, 6), LocalDate.of(2026, 12, 8)));
        assertThrows(ValidationException.class, () -> stay.setNumberOfGuests(0));
        assertThrows(ValidationException.class,
                () -> stay.setStayDates(LocalDate.of(2026, 12, 6), LocalDate.of(2026, 12, 6)));
    }

    @Test
    void roomTypeCountsExtraGuests() {
        assertEquals(0, TestData.FAMILY_SUITE.extraGuestsFor(4));
        assertEquals(2, TestData.FAMILY_SUITE.extraGuestsFor(6));
        assertEquals(0, TestData.STANDARD.extraGuestsFor(1));
    }
}
```

#### src/test/java/com/smartstay/service/AvailabilityFinderTest.java

```
package com.smartstay.service;

import com.smartstay.TestData;
import com.smartstay.model.Reservation;
import com.smartstay.model.ReservationStatus;
import com.smartstay.model.Room;
import com.smartstay.model.RoomStatus;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Room availability search by type and date range. */
class AvailabilityFinderTest {

    private final AvailabilityFinder finder = new AvailabilityFinder();

    private final Room std101 = TestData.room("101", TestData.STANDARD, RoomStatus.AVAILABLE);
    private final Room std102 = TestData.room("102", TestData.STANDARD, RoomStatus.AVAILABLE);
    private final Room std103 = TestData.room("103", TestData.STANDARD, RoomStatus.UNDER_MAINTENANCE);
    private final Room std104 = removedRoom();
    private final Room dlx201 = TestData.room("201", TestData.DELUXE, RoomStatus.AVAILABLE);
    private final List<Room> rooms = List.of(std101, std102, std103, std104, dlx201);

    // 101 booked 20-23 Nov; 102 had a booking for the same dates but it was cancelled
    private final List<Reservation> reservations = List.of(
            TestData.confirmed(1001, std101, d(20), d(23), 2),
            TestData.reservation(1002, TestData.guest(2, "Other Guest"), std102, d(20), d(23), 2,
                    ReservationStatus.CANCELLED));

    private Room removedRoom() {
        Room room = TestData.room("104", TestData.STANDARD, RoomStatus.AVAILABLE);
        room.setActive(false);
        return room;
    }

    private List<String> availableIds(com.smartstay.model.RoomType type, LocalDate in, LocalDate out) {
        return finder.findAvailableRooms(rooms, reservations, type, in, out).stream()
                .map(Room::getRoomId).toList();
    }

    @Test
    void excludesClashingMaintenanceRemovedAndOtherTypes() {
        assertEquals(List.of("102"), availableIds(TestData.STANDARD, d(21), d(22)));
    }

    @Test
    void backToBackStayIsAvailable() {
        assertEquals(List.of("101", "102"), availableIds(TestData.STANDARD, d(23), d(25)));
    }

    @Test
    void nullTypeSearchesAllTypes() {
        assertEquals(List.of("102", "201"), availableIds(null, d(21), d(22)));
    }

    @Test
    void noRoomsOfTypeGivesEmptyResult() {
        assertEquals(List.of(), availableIds(TestData.SUITE, d(21), d(22)));
    }

    private static LocalDate d(int dayOfNovember) {
        return LocalDate.of(2026, 11, dayOfNovember);
    }
}
```

#### src/test/java/com/smartstay/service/ReservationSearchTest.java

```
package com.smartstay.service;

import com.smartstay.TestData;
import com.smartstay.model.Reservation;
import com.smartstay.model.ReservationStatus;
import com.smartstay.model.Room;
import com.smartstay.model.RoomStatus;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** HashMap lookup, name search and binary search by check-in date. */
class ReservationSearchTest {

    private final Room room = TestData.room("101", TestData.STANDARD, RoomStatus.AVAILABLE);

    // deliberately unsorted input, with two reservations on 14 Nov
    private final ReservationSearch search = new ReservationSearch(List.of(
            make(1001, "Nimal Perera", 19),
            make(1009, "Chen Wei", 14),
            make(1003, "James Wilson", 9),
            make(1002, "Kavindi Silva", 14),
            make(1004, "Fathima Rizwan", 23)));

    private Reservation make(int bookingId, String guestName, int checkInDay) {
        LocalDate checkIn = LocalDate.of(2026, 11, checkInDay);
        return TestData.reservation(bookingId, TestData.guest(bookingId, guestName), room,
                checkIn, checkIn.plusDays(2), 1, ReservationStatus.CONFIRMED);
    }

    private static List<Integer> ids(List<Reservation> reservations) {
        return reservations.stream().map(Reservation::getBookingId).toList();
    }

    @Test
    void findsByBookingId() {
        assertEquals("Kavindi Silva", search.findByBookingId(1002).orElseThrow().getGuest().getFullName());
        assertTrue(search.findByBookingId(9999).isEmpty());
    }

    @Test
    void findsByPartialGuestNameIgnoringCase() {
        assertEquals(List.of(1001), ids(search.findByGuestName("pere")));
        assertEquals(List.of(1001), ids(search.findByGuestName("  NIMAL ")));
        // Wilson (9 Nov), Wei (14 Nov), Rizwan (23 Nov): results come back in check-in order
        assertEquals(List.of(1003, 1009, 1004), ids(search.findByGuestName("w")));
        assertTrue(search.findByGuestName("Nobody").isEmpty());
        assertTrue(search.findByGuestName("   ").isEmpty());
    }

    @Test
    void binarySearchFindsAllReservationsOnADate() {
        assertEquals(List.of(1002, 1009), ids(search.findByCheckInDate(LocalDate.of(2026, 11, 14))));
        assertEquals(List.of(1003), ids(search.findByCheckInDate(LocalDate.of(2026, 11, 9))));  // first element
        assertEquals(List.of(1004), ids(search.findByCheckInDate(LocalDate.of(2026, 11, 23)))); // last element
    }

    @Test
    void binarySearchReturnsEmptyForDatesWithNoCheckIns() {
        assertTrue(search.findByCheckInDate(LocalDate.of(2026, 11, 1)).isEmpty());  // before all
        assertTrue(search.findByCheckInDate(LocalDate.of(2026, 11, 15)).isEmpty()); // between
        assertTrue(search.findByCheckInDate(LocalDate.of(2026, 12, 31)).isEmpty()); // after all
        assertTrue(new ReservationSearch(List.of()).findByCheckInDate(LocalDate.of(2026, 11, 9)).isEmpty());
    }

    @Test
    void sortsByCheckInThenBookingId() {
        assertEquals(List.of(1003, 1002, 1009, 1001, 1004), ids(search.getSortedByCheckIn()));
        assertThrows(UnsupportedOperationException.class, () -> search.getSortedByCheckIn().clear());
    }
}
```

#### src/test/java/com/smartstay/service/ReservationValidatorTest.java

```
package com.smartstay.service;

import com.smartstay.TestData;
import com.smartstay.exception.ValidationException;
import com.smartstay.model.Reservation;
import com.smartstay.model.ReservationStatus;
import com.smartstay.model.Room;
import com.smartstay.model.RoomStatus;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Booking rules, tested at a fixed "now" of 9 Nov 2026 10:00 (Sri Lanka time). */
class ReservationValidatorTest {

    private static final ZoneId ZONE = ZoneId.of("Asia/Colombo");
    private static final LocalDate TODAY = LocalDate.of(2026, 11, 9);

    private final ReservationValidator validator = validatorAt(TODAY.atTime(10, 0));
    private final Room room101 = TestData.room("101", TestData.DELUXE, RoomStatus.AVAILABLE);

    private static ReservationValidator validatorAt(LocalDateTime now) {
        return new ReservationValidator(Clock.fixed(now.atZone(ZONE).toInstant(), ZONE));
    }

    private static void assertRejected(Runnable check) {
        assertThrows(ValidationException.class, check::run);
    }

    // ---------- 2-day advance booking and date validation ----------

    @Test
    void checkInTwoDaysAheadIsAccepted() {
        assertDoesNotThrow(() -> validator.validateStayDates(TODAY.plusDays(2), TODAY.plusDays(3)));
    }

    @Test
    void checkInOneDayAheadIsRejected() {
        assertRejected(() -> validator.validateStayDates(TODAY.plusDays(1), TODAY.plusDays(3)));
    }

    @Test
    void checkInTodayOrInThePastIsRejected() {
        assertRejected(() -> validator.validateStayDates(TODAY, TODAY.plusDays(2)));
        assertRejected(() -> validator.validateStayDates(TODAY.minusDays(5), TODAY.plusDays(2)));
    }

    @Test
    void checkOutMustBeAfterCheckIn() {
        assertRejected(() -> validator.validateStayDates(TODAY.plusDays(5), TODAY.plusDays(5)));
        assertRejected(() -> validator.validateStayDates(TODAY.plusDays(5), TODAY.plusDays(4)));
    }

    @Test
    void missingDatesAreRejected() {
        assertRejected(() -> validator.validateStayDates(null, TODAY.plusDays(5)));
        assertRejected(() -> validator.validateStayDates(TODAY.plusDays(5), null));
    }

    // ---------- number of guests ----------

    @Test
    void guestCountMustBeBetweenOneAndMaxOccupancy() {
        assertDoesNotThrow(() -> validator.validateGuestCount(TestData.DELUXE, 1));
        assertDoesNotThrow(() -> validator.validateGuestCount(TestData.DELUXE, 4)); // max occupancy
        assertRejected(() -> validator.validateGuestCount(TestData.DELUXE, 5));
        assertRejected(() -> validator.validateGuestCount(TestData.DELUXE, 0));
    }

    // ---------- room availability status ----------

    @Test
    void onlyAvailableActiveRoomsCanBeReserved() {
        assertDoesNotThrow(() -> validator.validateRoomBookable(room101));
        assertRejected(() -> validator.validateRoomBookable(
                TestData.room("102", TestData.DELUXE, RoomStatus.RESERVED)));
        assertRejected(() -> validator.validateRoomBookable(
                TestData.room("103", TestData.DELUXE, RoomStatus.UNDER_MAINTENANCE)));
        Room removed = TestData.room("104", TestData.DELUXE, RoomStatus.AVAILABLE);
        removed.setActive(false);
        assertRejected(() -> validator.validateRoomBookable(removed));
    }

    // ---------- overlapping reservations (existing stay: 20 Nov -> 23 Nov) ----------

    private final List<Reservation> existing = List.of(TestData.confirmed(1001, room101,
            LocalDate.of(2026, 11, 20), LocalDate.of(2026, 11, 23), 2));

    @Test
    void overlappingStaysAreRejected() {
        assertRejected(() -> validator.validateNoOverlap(d(20), d(23), existing, 0)); // identical
        assertRejected(() -> validator.validateNoOverlap(d(21), d(22), existing, 0)); // inside
        assertRejected(() -> validator.validateNoOverlap(d(18), d(21), existing, 0)); // overlaps start
        assertRejected(() -> validator.validateNoOverlap(d(22), d(25), existing, 0)); // overlaps end
        assertRejected(() -> validator.validateNoOverlap(d(19), d(25), existing, 0)); // surrounds
    }

    @Test
    void backToBackStaysAreAllowed() {
        assertDoesNotThrow(() -> validator.validateNoOverlap(d(23), d(25), existing, 0)); // check-in on check-out day
        assertDoesNotThrow(() -> validator.validateNoOverlap(d(17), d(20), existing, 0)); // check-out on check-in day
    }

    @Test
    void cancelledAndSelfReservationsAreIgnored() {
        Reservation cancelled = TestData.reservation(1002, TestData.guest(2, "Other Guest"),
                room101, d(20), d(23), 2, ReservationStatus.CANCELLED);
        assertDoesNotThrow(() -> validator.validateNoOverlap(d(20), d(23), List.of(cancelled), 0));
        assertDoesNotThrow(() -> validator.validateNoOverlap(d(21), d(24), existing, 1001)); // modifying #1001
    }

    // ---------- 24-hour modification / cancellation rule (check-in 14:00) ----------

    private final Reservation tomorrow = TestData.confirmed(1003, room101,
            TODAY.plusDays(1), TODAY.plusDays(3), 2);

    @Test
    void changeAllowedBeforeCutoff() {
        // check-in 10 Nov 14:00 -> cut-off 9 Nov 14:00
        assertDoesNotThrow(() -> validatorAt(TODAY.atTime(10, 0)).validateChangeAllowed(tomorrow));
        assertDoesNotThrow(() -> validatorAt(TODAY.atTime(13, 59)).validateChangeAllowed(tomorrow));
    }

    @Test
    void changeRejectedAtAndAfterCutoff() {
        assertRejected(() -> validatorAt(TODAY.atTime(14, 0)).validateChangeAllowed(tomorrow));
        assertRejected(() -> validatorAt(TODAY.atTime(20, 0)).validateChangeAllowed(tomorrow));
        assertRejected(() -> validator.validateChangeAllowed(
                TestData.confirmed(1004, room101, TODAY, TODAY.plusDays(2), 2))); // checks in today
    }

    @Test
    void cancelledReservationCannotBeChangedAgain() {
        Reservation cancelled = TestData.reservation(1005, TestData.guest(3, "Third Guest"),
                room101, d(25), d(27), 1, ReservationStatus.CANCELLED);
        assertRejected(() -> validator.validateChangeAllowed(cancelled));
    }

    private static LocalDate d(int dayOfNovember) {
        return LocalDate.of(2026, 11, dayOfNovember);
    }
}
```

#### src/test/java/com/smartstay/TestData.java

```
package com.smartstay;

import com.smartstay.model.BedType;
import com.smartstay.model.Guest;
import com.smartstay.model.Reservation;
import com.smartstay.model.ReservationStatus;
import com.smartstay.model.Room;
import com.smartstay.model.RoomStatus;
import com.smartstay.model.RoomType;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** Test fixtures mirroring Table 1 of the brief and database/sample-data.sql. */
public final class TestData {

    public static final RoomType STANDARD = new RoomType("STANDARD", "Standard",
            new BigDecimal("6000.00"), false, new BigDecimal("1000.00"), new BigDecimal("0.1000"), 2, 4);
    public static final RoomType DELUXE = new RoomType("DELUXE", "Deluxe",
            new BigDecimal("9000.00"), true, new BigDecimal("1500.00"), new BigDecimal("0.1200"), 2, 4);
    public static final RoomType SUITE = new RoomType("SUITE", "Suite",
            new BigDecimal("14000.00"), true, new BigDecimal("2000.00"), new BigDecimal("0.1500"), 3, 5);
    public static final RoomType FAMILY_SUITE = new RoomType("FAMILY_SUITE", "Family Suite",
            new BigDecimal("18000.00"), true, new BigDecimal("2500.00"), new BigDecimal("0.1500"), 4, 6);

    private TestData() {
    }

    public static RoomType roomType(String code) {
        return switch (code) {
            case "STANDARD" -> STANDARD;
            case "DELUXE" -> DELUXE;
            case "SUITE" -> SUITE;
            case "FAMILY_SUITE" -> FAMILY_SUITE;
            default -> throw new IllegalArgumentException(code);
        };
    }

    public static Guest guest(int guestId, String fullName) {
        return new Guest(guestId, String.format("TEST%04d", guestId), fullName,
                "0771234567", "guest" + guestId + "@example.com");
    }

    public static Room room(String roomId, RoomType type, RoomStatus status) {
        return new Room(roomId, type, BedType.DOUBLE, status);
    }

    public static Reservation reservation(int bookingId, Guest guest, Room room,
                                                 LocalDate checkIn, LocalDate checkOut, int guests,
                                                 ReservationStatus status) {
        return new Reservation(bookingId, guest, room, checkIn, checkOut, guests,
                new BigDecimal("10000.00"), status, LocalDateTime.of(2026, 11, 1, 9, 0));
    }

    public static Reservation confirmed(int bookingId, Room room, LocalDate checkIn,
                                               LocalDate checkOut, int guests) {
        return reservation(bookingId, guest(1, "Test Guest"), room, checkIn, checkOut, guests,
                ReservationStatus.CONFIRMED);
    }
}
```

### Database scripts (MySQL)

#### database/sample-data.sql

```
-- =====================================================================
-- SmartStay sample data. Run AFTER schema.sql:
--   mysql -u root -p smartstay < database/sample-data.sql
-- Reservation dates are relative to CURDATE() so the demo data never
-- goes stale. Invoice amounts depend only on nights/guests/room type,
-- so they are fixed values (hand-checked against the 5-step bill).
-- Admin login: admin / Admin@123
-- =====================================================================
USE smartstay;

-- Table 1 of the brief + capacity assumptions (A1).
INSERT INTO room_types VALUES
('STANDARD',     'Standard',      6000.00, FALSE, 1000.00, 0.1000, 2, 4),
('DELUXE',       'Deluxe',        9000.00, TRUE,  1500.00, 0.1200, 2, 4),
('SUITE',        'Suite',        14000.00, TRUE,  2000.00, 0.1500, 3, 5),
('FAMILY_SUITE', 'Family Suite', 18000.00, TRUE,  2500.00, 0.1500, 4, 6);

INSERT INTO rooms (room_id, type_code, bed_type, status) VALUES
('101', 'STANDARD',     'SINGLE', 'AVAILABLE'),
('102', 'STANDARD',     'DOUBLE', 'AVAILABLE'),
('103', 'STANDARD',     'DOUBLE', 'AVAILABLE'),
('104', 'STANDARD',     'SINGLE', 'UNDER_MAINTENANCE'),
('201', 'DELUXE',       'QUEEN',  'AVAILABLE'),
('202', 'DELUXE',       'DOUBLE', 'AVAILABLE'),
('203', 'DELUXE',       'QUEEN',  'AVAILABLE'),
('204', 'DELUXE',       'KING',   'RESERVED'),
('301', 'SUITE',        'KING',   'AVAILABLE'),
('302', 'SUITE',        'QUEEN',  'AVAILABLE'),
('303', 'SUITE',        'KING',   'AVAILABLE'),
('401', 'FAMILY_SUITE', 'KING',   'AVAILABLE'),
('402', 'FAMILY_SUITE', 'KING',   'AVAILABLE'),
('403', 'FAMILY_SUITE', 'QUEEN',  'AVAILABLE');

INSERT INTO guests (nic_passport, full_name, contact_number, email) VALUES
('199012345678', 'Nimal Perera',    '0771234567',     'nimal.perera@example.com'),
('958765432V',   'Kavindi Silva',   '0712345678',     'kavindi.silva@example.com'),
('N1234567',     'James Wilson',    '+447700900123',  'james.wilson@example.co.uk'),
('200156789012', 'Fathima Rizwan',  '0759876543',     'fathima.rizwan@example.com'),
('E12345678',    'Chen Wei',        '+8613800138000', 'chen.wei@example.cn'),
('198834567890', 'Sajith Fernando', '0763456789',     'sajith.fernando@example.com'),
('Z9876543',     'Anjali Kumar',    '+919876543210',  'anjali.kumar@example.in');

INSERT INTO administrators (username, password_hash, salt, full_name, email) VALUES
('admin',
 '8519d141f4efdd801bb024c91b5d0001d8a5bd06841b2f2b8bfd40489456f7d2',
 '5c63d7cdee8224e2cd96e6d80a03c380',
 'System Administrator', 'admin@smartstay.lk');

-- Each row exercises a specific rule (see comment).
INSERT INTO reservations (guest_id, room_id, check_in, check_out, number_of_guests, advance_paid, status) VALUES
-- 1001 normal 2-night Standard stay
(1, '101', CURDATE() + INTERVAL 10 DAY, CURDATE() + INTERVAL 12 DAY, 2, 10000.00, 'CONFIRMED'),
-- 1002 worked example: Deluxe, 6 nights, 4 guests (2 extra) + long-stay discount
(2, '201', CURDATE() + INTERVAL 5 DAY,  CURDATE() + INTERVAL 11 DAY, 4, 10000.00, 'CONFIRMED'),
-- 1003 checks in today -> cancel/modify must be BLOCKED (24h rule) at any time of day
(3, '301', CURDATE(),                   CURDATE() + INTERVAL 2 DAY,  3, 10000.00, 'CONFIRMED'),
-- 1004 discount boundary: exactly 5 nights, Family Suite, 6 guests (2 extra)
(4, '401', CURDATE() + INTERVAL 14 DAY, CURDATE() + INTERVAL 19 DAY, 6, 10000.00, 'CONFIRMED'),
-- 1005 stay in progress (started 3 days ago), 4 nights -> no discount
(5, '102', CURDATE() - INTERVAL 3 DAY,  CURDATE() + INTERVAL 1 DAY,  1, 10000.00, 'CONFIRMED'),
-- 1006 cancelled reservation
(1, '202', CURDATE() + INTERVAL 20 DAY, CURDATE() + INTERVAL 24 DAY, 2, 10000.00, 'CANCELLED'),
-- 1007 back-to-back with 1001 (check-in = 1001's check-out) -> NOT an overlap
(6, '101', CURDATE() + INTERVAL 12 DAY, CURDATE() + INTERVAL 15 DAY, 2, 10000.00, 'CONFIRMED'),
-- 1008 advance exceeds bill -> refund due (assumption A4)
(7, '103', CURDATE() + INTERVAL 7 DAY,  CURDATE() + INTERVAL 8 DAY,  1, 10000.00, 'CONFIRMED');

-- booking, nights, rate, extraGuests, base, extra, discount, taxRate, tax, advance, final
INSERT INTO invoices (booking_id, nights, daily_rate, extra_guests, base_charge, extra_guest_charge,
                      discount, tax_rate, tax, advance, final_amount) VALUES
(1001, 2,  6000.00, 0, 12000.00,     0.00,     0.00, 0.1000,  1200.00, 10000.00,   3200.00),
(1002, 6,  9000.00, 2, 54000.00, 18000.00,  6480.00, 0.1200,  7862.40, 10000.00,  63382.40),
(1003, 2, 14000.00, 0, 28000.00,     0.00,     0.00, 0.1500,  4200.00, 10000.00,  22200.00),
(1004, 5, 18000.00, 2, 90000.00, 25000.00, 10800.00, 0.1500, 15630.00, 10000.00, 109830.00),
(1005, 4,  6000.00, 0, 24000.00,     0.00,     0.00, 0.1000,  2400.00, 10000.00,  16400.00),
(1006, 4,  9000.00, 0, 36000.00,     0.00,     0.00, 0.1200,  4320.00, 10000.00,  30320.00),
(1007, 3,  6000.00, 0, 18000.00,     0.00,     0.00, 0.1000,  1800.00, 10000.00,   9800.00),
(1008, 1,  6000.00, 0,  6000.00,     0.00,     0.00, 0.1000,   600.00, 10000.00,  -3400.00);
```

#### database/schema.sql

```
-- =====================================================================
-- SmartStay Hotel Booking System - MySQL 8 schema (3NF)
-- Student ID: 358842 | Module: CI6115
-- Run:  mysql -u root -p < database/schema.sql
-- Re-running this script DROPS and recreates the database.
-- =====================================================================

DROP DATABASE IF EXISTS smartstay;
CREATE DATABASE smartstay CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE smartstay;

-- ---------------------------------------------------------------------
-- Room packages (Table 1 of the brief). The daily rate is room-type
-- specific, so it lives here once instead of being repeated on every room.
-- base_capacity / max_occupancy are documented assumptions (configurable).
-- ---------------------------------------------------------------------
CREATE TABLE room_types (
    type_code               VARCHAR(20)   NOT NULL,
    display_name            VARCHAR(50)   NOT NULL,
    daily_rate              DECIMAL(10,2) NOT NULL,
    complimentary_breakfast BOOLEAN       NOT NULL,
    extra_guest_charge      DECIMAL(10,2) NOT NULL,   -- per extra guest, per night
    tax_rate                DECIMAL(5,4)  NOT NULL,   -- 0.1000 = 10%
    base_capacity           INT           NOT NULL,   -- guests included in the rate
    max_occupancy           INT           NOT NULL,   -- hard upper limit incl. extra guests
    CONSTRAINT pk_room_types PRIMARY KEY (type_code),
    CONSTRAINT uq_room_types_name UNIQUE (display_name),
    CONSTRAINT chk_rt_rate      CHECK (daily_rate > 0),
    CONSTRAINT chk_rt_extra     CHECK (extra_guest_charge >= 0),
    CONSTRAINT chk_rt_tax       CHECK (tax_rate >= 0 AND tax_rate < 1),
    CONSTRAINT chk_rt_capacity  CHECK (base_capacity > 0 AND max_occupancy >= base_capacity)
);

-- ---------------------------------------------------------------------
-- Physical rooms. status is the admin-managed operational state;
-- date clashes are prevented by the overlap check, not by this column.
-- is_active = FALSE means "removed" (soft delete keeps invoice history).
-- ---------------------------------------------------------------------
CREATE TABLE rooms (
    room_id    VARCHAR(10) NOT NULL,
    type_code  VARCHAR(20) NOT NULL,
    bed_type   ENUM('SINGLE','DOUBLE','QUEEN','KING')            NOT NULL,
    status     ENUM('AVAILABLE','RESERVED','UNDER_MAINTENANCE')  NOT NULL DEFAULT 'AVAILABLE',
    is_active  BOOLEAN     NOT NULL DEFAULT TRUE,
    CONSTRAINT pk_rooms PRIMARY KEY (room_id),
    CONSTRAINT fk_rooms_type FOREIGN KEY (type_code) REFERENCES room_types (type_code)
        ON UPDATE CASCADE ON DELETE RESTRICT,
    INDEX idx_rooms_type_status (type_code, status)
);

-- ---------------------------------------------------------------------
-- Registered guests. NIC/Passport identifies a guest uniquely.
-- ---------------------------------------------------------------------
CREATE TABLE guests (
    guest_id       INT          NOT NULL AUTO_INCREMENT,
    nic_passport   VARCHAR(20)  NOT NULL,
    full_name      VARCHAR(100) NOT NULL,
    contact_number VARCHAR(20)  NOT NULL,
    email          VARCHAR(100) NOT NULL,
    created_at     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_guests PRIMARY KEY (guest_id),
    CONSTRAINT uq_guests_nic UNIQUE (nic_passport),
    INDEX idx_guests_name (full_name)
);

-- ---------------------------------------------------------------------
-- Administrator accounts. Passwords are stored as salted PBKDF2 hashes.
-- ---------------------------------------------------------------------
CREATE TABLE administrators (
    admin_id      INT          NOT NULL AUTO_INCREMENT,
    username      VARCHAR(50)  NOT NULL,
    password_hash CHAR(64)     NOT NULL,   -- hex PBKDF2WithHmacSHA256, 256-bit
    salt          CHAR(32)     NOT NULL,   -- hex, 16 random bytes
    full_name     VARCHAR(100) NOT NULL,
    email         VARCHAR(100) NOT NULL,
    CONSTRAINT pk_administrators PRIMARY KEY (admin_id),
    CONSTRAINT uq_administrators_username UNIQUE (username)
);

-- ---------------------------------------------------------------------
-- Reservations. Intervals are half-open [check_in, check_out), so a
-- check-out day may equal another booking's check-in day.
-- ---------------------------------------------------------------------
CREATE TABLE reservations (
    booking_id       INT           NOT NULL AUTO_INCREMENT,
    guest_id         INT           NOT NULL,
    room_id          VARCHAR(10)   NOT NULL,
    check_in         DATE          NOT NULL,
    check_out        DATE          NOT NULL,
    number_of_guests INT           NOT NULL,
    advance_paid     DECIMAL(10,2) NOT NULL,
    status           ENUM('CONFIRMED','CANCELLED') NOT NULL DEFAULT 'CONFIRMED',
    created_at       TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_reservations PRIMARY KEY (booking_id),
    CONSTRAINT fk_res_guest FOREIGN KEY (guest_id) REFERENCES guests (guest_id)
        ON UPDATE CASCADE ON DELETE RESTRICT,
    CONSTRAINT fk_res_room  FOREIGN KEY (room_id)  REFERENCES rooms (room_id)
        ON UPDATE CASCADE ON DELETE RESTRICT,
    CONSTRAINT chk_res_dates  CHECK (check_out > check_in),
    CONSTRAINT chk_res_guests CHECK (number_of_guests > 0),
    INDEX idx_res_room_dates (room_id, check_in, check_out),  -- overlap check
    INDEX idx_res_check_in (check_in)                          -- view by check-in date
) AUTO_INCREMENT = 1001;

-- ---------------------------------------------------------------------
-- Invoices. One per reservation (composition: deleted with it).
-- Amounts are snapshotted so later rate changes never rewrite old bills.
-- ---------------------------------------------------------------------
CREATE TABLE invoices (
    invoice_id         INT           NOT NULL AUTO_INCREMENT,
    booking_id         INT           NOT NULL,
    nights             INT           NOT NULL,
    daily_rate         DECIMAL(10,2) NOT NULL,
    extra_guests       INT           NOT NULL,
    base_charge        DECIMAL(12,2) NOT NULL,   -- step 1
    extra_guest_charge DECIMAL(12,2) NOT NULL,   -- step 2
    discount           DECIMAL(12,2) NOT NULL,   -- step 3
    tax_rate           DECIMAL(5,4)  NOT NULL,
    tax                DECIMAL(12,2) NOT NULL,   -- step 4
    advance            DECIMAL(10,2) NOT NULL,   -- step 5
    final_amount       DECIMAL(12,2) NOT NULL,   -- negative = refund due to guest
    generated_at       TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_invoices PRIMARY KEY (invoice_id),
    CONSTRAINT uq_invoices_booking UNIQUE (booking_id),
    CONSTRAINT fk_inv_booking FOREIGN KEY (booking_id) REFERENCES reservations (booking_id)
        ON UPDATE CASCADE ON DELETE CASCADE
);
```

# Academic integrity declaration

"I have read and accepted all points in the Academic Integrity / Similarity Declaration 2026/7"

Student ID: 358842
