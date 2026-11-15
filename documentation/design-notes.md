# SmartStay – Design Notes (Phase 2)

Student ID 358842 · Module CI6115 · Source for the report's "Class Diagram Discussion",
"Assumptions" and "Design Patterns" sections. Keep in sync with `uml/*.puml`.

## 1. Approved decisions

| # | Decision | Rationale |
|---|---|---|
| D1 | Student-ID prefix on class names in the UML diagrams only (`358842Guest`); plain Java names in the code (`Guest`) | The brief requires every class name in the *diagram* to be prefixed with the student ID. In the code, ordinary meaningful names follow Java conventions, and Java does not allow a class name to start with a digit. Apart from the prefix, diagram and code match exactly. |
| D2 | Extra-guest charge = extra guests × charge × **nights** | The charge sits beside a *daily* rate in Table 1; charging it per night is consistent with that. |
| D3 | Room status is the **admin-managed operational state**; date clashes are handled by the overlap algorithm | If booking set the room to *Reserved*, one future booking would block the room for every other date. Booking still requires status = *Available* (brief rule). |
| D4 | **Modify reservation** (dates, guest count) is implemented | The 24-hour rule names modification; the 30-mark criterion requires *all* business rules to be enforced. |
| D5 | **Administrator login only**; guest functions are reachable from the start screen without an account | The brief gives guests no login requirement; admins need protected room management. |

## 2. Assumptions (only those the scenario forces)

| # | Assumption |
|---|---|
| A1 | Base capacity: Standard 2, Deluxe 2, Suite 3, Family Suite 4. Max occupancy = capacity + 2. Stored in `room_types`, so configurable without code changes. |
| A2 | See D2. |
| A3 | Tax is applied to (base − discount + extra-guest charges), following the brief's step order 1→4. The discount applies to the **base** charge only ("12 % discount on the base room charge"). |
| A4 | If the advance exceeds the bill total, the final amount is negative and is shown as **"Refund due to guest"**. |
| A5 | Standard check-in time is 14:00. "Within 24 hours of check-in" ⇒ cancel/modify allowed only before `checkIn 14:00 − 24h`. |
| A6 | Cancelling refunds the advance (it is "refundable"); the reservation becomes CANCELLED and its invoice is shown as void. |
| A7 | "At least 2 days in advance" ⇒ `checkIn ≥ today + 2`. Minimum stay 1 night (`checkOut > checkIn`). |
| A8 | Stay intervals are half-open `[checkIn, checkOut)`: a guest may check in on the day another checks out. |
| A9 | Money is rounded HALF_UP to 2 decimal places after each bill step. |

## 3. Final bill algorithm (BR-08)

```
1  base      = dailyRate × nights
2  extra     = max(0, guests − baseCapacity) × extraGuestCharge × nights
3  discount  = nights ≥ 5 ? base × 12% : 0                 (Strategy)
   subtotal  = base + extra − discount
4  tax       = subtotal × taxRate(roomType)
   total     = subtotal + tax
5  payable   = total − 10,000 advance                      (negative ⇒ refund)
```
Worked example (Deluxe, 6 nights, 4 guests): 54,000 + 18,000 − 6,480 = 65,520; tax 7,862.40;
total 73,382.40; payable **63,382.40**. (Seed booking #1002.)

## 4. Class responsibilities

| Class | Responsibility |
|---|---|
| `358842Person` (abstract) | Shared identity of people in the system (name, email) with validated setters; abstract `getRole()`. |
| `358842Guest` | Registered customer: NIC/Passport (unique), contact number. |
| `358842Administrator` | Staff account: username, salted PBKDF2 hash. |
| `358842RoomType` | A room package from Table 1 (rate, breakfast, extra charge, tax, capacity). Immutable. `extraGuestsFor(n)`. |
| `358842Room` | Physical room: ID, type, bed type, status, active flag. `isBookable()`. |
| `358842Reservation` | A guest's stay in a room; owns its invoice. `getNights()`, `overlaps()`. |
| `358842Invoice` | Snapshot of the five bill steps; `isRefundDue()`. |
| `358842InvoiceCalculator` | Executes the 5-step bill in the brief's exact order. |
| `358842DiscountStrategy` + 2 impls | Interchangeable discount rules; `forNights()` factory chooses one. |
| `358842ReservationValidator` | All booking rules (dates, 2-day, occupancy, status, overlap, 24h). Takes a `Clock` so date rules are testable. |
| `358842AvailabilityFinder` | Room-availability algorithm (HashSet of clashing rooms). |
| `358842ReservationSearch` | In-memory indexes: HashMap by booking ID, sorted ArrayList + binary search by check-in. |
| `358842*Service` | Use-case orchestration and transactions; no UI, no SQL. |
| `358842Dao` / `358842AbstractJdbcDao` / 6 DAOs | All SQL, PreparedStatement only, ResultSet ↔ object mapping. |
| `358842DatabaseConnection` | Singleton: DB settings + `inTransaction()` (commit/rollback). |
| `358842BookingPolicy` | Business constants from the brief, in one place. |
| Controllers | Read inputs, call services, display results/alerts. No SQL, no calculations. |

## 5. Relationships (why each UML connector was chosen)

| Relationship | Type | Justification |
|---|---|---|
| Person ◁ Guest, Administrator | Inheritance | Genuine IS-A; shared fields/validation written once; `getRole()` overridden (polymorphism). |
| Room → RoomType (0..* : 1) | Association | Many rooms share one package; a type exists without rooms. |
| Reservation → Guest, Room (0..* : 1) | Association | A reservation references existing guests/rooms; they outlive it. |
| Reservation ◆ Invoice (1 : 0..1) | **Composition** | An invoice has no meaning without its reservation (DB: `ON DELETE CASCADE`). |
| ReservationSearch ◇ Reservation | **Aggregation** | The index groups shared Reservation objects it does not own. |
| DiscountStrategy ◁┄ LongStay/NoDiscount | Realization | Strategy pattern: billing code calls `calculateDiscount()` polymorphically. |
| Dao ◁┄ AbstractJdbcDao ◁ 6 DAOs | Realization + inheritance | Abstraction + Template Method: query plumbing written once. |
| ReservationService ◆ Validator, AvailabilityFinder, InvoiceCalculator | Composition | Helpers created and owned by the service. |
| ReservationDao → GuestDao, RoomDao, InvoiceDao; RoomDao → RoomTypeDao | Association | One JOIN query loads a reservation with its guest, room, type and invoice; each table's row mapping is written once and reused (no N+1 queries, no duplicated mapping code). |

## 6. Patterns (and why not more)

| Pattern | Where | Why it earns its place |
|---|---|---|
| Singleton | `358842DatabaseConnection` | One source of DB configuration and transaction handling. |
| Strategy | `358842DiscountStrategy` | Discount rule is swappable without touching the calculator. |
| Factory Method | `358842DiscountStrategy.forNights()` | Selection logic (≥5 nights) lives in one place. |
| DAO | `dao` package | Isolates SQL from business logic. |
| Template Method | `358842AbstractJdbcDao` | Removes duplicated JDBC boilerplate from 6 DAOs. |
| MVC (JavaFX) | FXML views + controllers + services | Separation of UI and logic. |

Not used: Observer/Builder/Abstract Factory, which had no genuine need here.

## 7. Algorithms & data structures

| Algorithm | Data structure | Complexity |
|---|---|---|
| Overlap test `a.in < b.out && b.in < a.out` | — | O(1) |
| Available rooms: collect clashing room IDs, then filter | `HashSet<String>`, `ArrayList<Room>` | O(R + B) time, O(B) space |
| Booking-ID lookup | `HashMap<Integer, Reservation>` | O(1) average |
| Guest-name search (case-insensitive substring) | `ArrayList` linear scan | O(n·m) |
| Reservations by check-in date | `ArrayList` sorted with `Comparator` + binary search (lower bound) | O(n log n) build, O(log n + k) query |
| Room filter (type/status/bed, any combination) | linear scan | O(R) |
| Validation | fail-fast rule sequence | O(1) + O(B_room) overlap |
| Invoice | `BigDecimal` | O(1) |

Concurrency: booking runs in one transaction that locks the room row
(`SELECT … FOR UPDATE`), re-reads that room's confirmed reservations, re-validates
overlap, then inserts the reservation and invoice. Two simultaneous bookings for the same
room are serialized, so the second sees the first and is rejected.
