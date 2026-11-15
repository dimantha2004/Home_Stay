# SmartStay Hotel Booking System - Test Cases and Results

**Module:** CI6115 Programming III - Patterns and Algorithms  
**Student ID:** 358842  
**Execution dates:** GUI tests 09 November 2026; system and unit tests re-executed on 10 November 2026 after the final renaming of the class identifiers (see Section 2). **T** = the execution date of each run.

---

## 1. Testing approach

### 1.1 Test levels

| Level | What is tested | How it is executed | Evidence |
|---|---|---|---|
| Unit | Individual classes in isolation: invoice calculator, discount strategy, booking validator, availability algorithm, search algorithms, model validation | JUnit 5 (`mvn test`), with a fixed `Clock` so that date rules can be tested at exact moments | Section 4 (extracted from Maven Surefire reports) |
| System (service + database) | Every functional requirement and business rule end-to-end through the service layer against the real MySQL database | `TestCaseRunner` executes each case and records the actual result returned | Section 3 and `test-evidence/system-test-run.log` |
| GUI | Behaviour visible only in the JavaFX interface: navigation, guest/admin modes, dialogs, inline messages, date restrictions, invoice layout | Run in the real application; each case has a screenshot | Section 2 and `screenshots/gui-tests/` |

The brief states that "general testing procedures are sufficient" and that automation is not required. Automation was still used for the system level because it makes the **Actual Result** column verifiable: the program writes what the system actually returned.

### 1.2 Test design techniques

- **Equivalence partitioning.** Valid and invalid classes for each input: NIC/passport format, email, contact number, room ID, dates, guest count and room status.
- **Boundary value analysis.** The tested boundaries are:
  - check-in at today+1 (rejected) and today+2 (accepted)
  - 4 nights (no discount) and 5 nights (discount)
  - guests equal to base capacity and capacity+1 (extra charge starts)
  - guests equal to maximum occupancy and max+1 (rejected)
  - NIC length 5, 6 and 13 characters; contact number with 8 and 9 digits
  - back-to-back stays (check-out day = next check-in day)
  - the 24-hour change cut-off at 13:59 vs 14:00
  - an advance larger than the bill (refund)
- **Invalid and negative testing.** Missing fields, malformed input, duplicates, non-existent IDs, overlapping dates, wrong room status, unregistered guests, and actions on cancelled bookings.
- **Concurrency.** Eight simultaneous bookings of the same room and dates (TC-BK-18).
- **Mutation check.** A deliberate defect (discount 10% instead of 12%) was planted. The system tests then failed in 4 cases (TC-IN-04, TC-IN-05, TC-IN-07 and TC-IN-10), which shows the tests detect calculation errors. The defect was reverted, and the results reported here are from the correct code.

### 1.3 Test environment

| Item | Value |
|---|---|
| Operating system | Windows 10 Home 22H2 (10.0.19045) |
| Java | JDK 21.0.2, compiled with `--release 17` |
| Build | Apache Maven 3.9.11 |
| GUI | JavaFX 21.0.5 (FXML + CSS) |
| Database | MySQL Community Server 8.0.35, schema `database/schema.sql`, data `database/sample-data.sql` |
| Test data | Sample data is reloaded before every test run. Its dates are relative to the execution day, so the same tests remain valid on any day. |

### 1.4 Template

Every test case uses the standard template: **Test Case ID, Type (Normal / Boundary / Invalid), Test Scenario, Preconditions, Test Steps, Test Data, Expected Result, Actual Result, Status (Pass / Fail).**

### 1.5 Results summary

| Level | Test cases | Passed | Failed |
|---|---|---|---|
| GUI (Section 2) | 15 | 15 | 0 |
| System - service + database (Section 3) | 94 | 94 | 0 |
| Unit / integration - JUnit (Section 4) | 46 | 46 | 0 |
| **Total** | **155** | **155** | **0** |

### 1.6 Requirement coverage (traceability)

| Requirement (brief) | Test cases |
|---|---|
| Guest registration: NIC/Passport, name, contact number, email (BR-01) | TC-GR-01 to TC-GR-15, UI-04 |
| Administrator: add, update and remove rooms | TC-RM-02 to TC-RM-08, TC-RM-12 to TC-RM-16, UI-12, UI-15 |
| Administrator: manage availability status | TC-RM-09, TC-AV-03, TC-BK-09, TC-BK-10 |
| Administrator: view all rooms | TC-RM-01, TC-RM-10, TC-RM-11 |
| Search available rooms by type and date | TC-AV-01 to TC-AV-10, UI-05 |
| Make reservations; only Available rooms; required fields | TC-BK-01 to TC-BK-18, UI-06, UI-07, UI-13 |
| Refundable LKR 10,000 advance | TC-BK-16, TC-IN-01 to TC-IN-09 |
| Book at least 2 days in advance | TC-AV-07, TC-BK-01 to TC-BK-04, TC-MD-05, UT (validator) |
| No overlapping reservations | TC-AV-01, TC-AV-02, TC-BK-05 to TC-BK-08, TC-BK-18, TC-MD-02, TC-MD-03 |
| Search by guest name or booking ID | TC-SR-01 to TC-SR-05, UI-09, UI-10 |
| View reservations by check-in date | TC-SR-06 to TC-SR-09 |
| Cancel eligible reservations; no change within 24 hours | TC-CN-01 to TC-CN-06, TC-MD-01, TC-MD-04, UI-11, UT (validator, 13:59 / 14:00) |
| Final bill steps 1-5; 12% discount for 5+ nights; tax by room type | TC-IN-01 to TC-IN-10, UT (calculator data rows 1-12) |
| Detailed invoice contents | UI-08, TC-IN-09 |
| Administrator authentication (design decision D5) | TC-AU-01 to TC-AU-04, UI-01 to UI-03 |
| Robustness: database unavailable | UI-14 |

---

## 2. GUI test cases

Executed on 09 Nov 2026 in the running application (`mvn javafx:run`). On 10 Nov 2026 the source-code classes were given their final plain Java names (for example `BookingController`; the `358842` prefix is used in the UML diagrams); the rename changed no behaviour, all unit and system tests were re-executed afterwards (Sections 3 and 4), and the renamed application was started, signed in and booked through again to confirm the GUI. The database was freshly loaded beforehand. Each case has a screenshot in `documentation/screenshots/gui-tests/` named after its ID.

| Test Case ID | Type | Test Scenario | Preconditions | Test Steps | Test Data | Expected Result | Actual Result | Status |
|---|---|---|---|---|---|---|---|---|
| UI-01 | Normal | Administrator signs in | App started; login screen shown | Enter credentials; click Sign in | admin / Admin@123 | Dashboard opens with administrator menu (Dashboard, Rooms) | Dashboard opened showing 14 total rooms, 12 available, 1 under maintenance, 1 check-in today, 5 upcoming bookings; Administration menu visible | **Pass** |
| UI-02 | Invalid | Wrong password | Login screen | Enter username and wrong password; press Enter | admin / wrongpass | Inline red message, password cleared, user stays on form | Inline message "Invalid username or password." shown under the password field; password field emptied and focused | **Pass** |
| UI-03 | Invalid | Sign in with empty fields | Login screen | Click Sign in without typing | (blank) / (blank) | Inline message asking for both fields | Inline message "Please enter both username and password." shown | **Pass** |
| UI-04 | Normal | Guest mode hides administrator functions and other guests' data | Login screen | Click "Continue as guest"; open Register | - | Sidebar shows only Register, Find & Book, Reservations; Register screen shows the form without the guest list | Sidebar showed "Guest access" with only Register, Find & Book and Reservations; Register screen showed only the registration form (no guest table) | **Pass** |
| UI-05 | Boundary | Date picker prevents check-in earlier than T+2 | Find & Book screen | Open the check-in calendar | Today = 09 Nov 2026 | 1-10 Nov disabled (greyed); 11 Nov onwards selectable | Days 1-10 November shown greyed and not selectable; 11 November onwards selectable | **Pass** |
| UI-06 | Invalid | Book without choosing a room | Find & Book; no search performed | Click Book room | - | Error dialog explaining a room must be selected | Dialog "Please search and select an available room first." | **Pass** |
| UI-07 | Normal | Booking requires confirmation; "No" books nothing | Suite search for 29 Nov - 02 Dec 2026 performed; room 301 selected; guest 958765432V found | Click Book room; read dialog; click No | Room 301; Kavindi Silva; 1 guest | Dialog shows room, guest, dates, guests and the LKR 10,000 advance; after No, room 301 is still available | Dialog: "Book room 301 (Suite) for Kavindi Silva? 29 Nov 2026 to 02 Dec 2026, 1 guest(s). A refundable advance of LKR 10,000.00 is charged now." After No, room 301 still listed in the results | **Pass** |
| UI-08 | Normal | Invoice shows every item the brief requires | As UI-07 | Click Book room; click Yes | Room 301 Suite; 29 Nov - 02 Dec 2026 (3 nights); 1 guest | Invoice shows room details (ID, type, bed, rate), guest details, dates, nights, guests, base charge, extra guests, discount, tax, advance and final amount: 42,000 + 0 − 0 + 6,300 − 10,000 = LKR 38,300.00 | Invoice #9 for booking #1009 shown with all listed fields: base LKR 42,000.00; extra LKR 0.00; discount LKR 0.00; subtotal LKR 42,000.00; tax 15% LKR 6,300.00; total LKR 48,300.00; advance LKR −10,000.00; **Final amount payable LKR 38,300.00** | **Pass** |
| UI-09 | Invalid | Non-numeric booking ID | Reservations screen | Type text in Booking ID; press Enter | abc | Error dialog asking for a number | Dialog "Booking ID must be a number, e.g. 1002." | **Pass** |
| UI-10 | Invalid | Search with no matches shows an empty-state message | Reservations screen | Type a name; press Enter | Xyz | Result line shows 0 results; table shows a friendly placeholder | Result line "Guest name contains "Xyz" — 0 result(s)"; table shows "No reservations found." | **Pass** |
| UI-11 | Normal | Cancelled reservations are visually distinguished | Sample data (#1006 cancelled) | Click Show all | - | #1006 greyed out with Payable "Void"; #1008 shows a refund instead of a negative amount | Row #1006 greyed with status Cancelled and Payable "Void"; #1008 Payable "Refund LKR 3,400.00" | **Pass** |
| UI-12 | Normal | Removing a room asks for confirmation; "No" keeps it | Rooms screen | Select room 102; click Remove room; click No | Room 102 | Confirmation dialog; room 102 still listed afterwards | Dialog "Remove room 102? It will no longer appear in searches…" shown; after No, room 102 still listed as Available | **Pass** |
| UI-13 | Invalid | Unregistered guest identified at booking | Find & Book screen | Enter NIC; press Enter (Find) | ZZ999999 | Inline message telling the user to register first | Inline red message "No guest found with this NIC/Passport. Please register first." | **Pass** |
| UI-14 | Invalid | Database unavailable at start-up | `db.properties` temporarily set to a wrong password (restored afterwards) | Start the application | Wrong DB password | Clear error dialog; application closes instead of crashing later | Dialog "Database unavailable — Cannot connect to the database. Check that MySQL is running and that config/db.properties is correct."; after OK the application process ended | **Pass** |
| UI-15 | Invalid | Required room type missing when adding a room | Rooms screen, add mode | Enter Room ID only; click Add room | 506; no type, no bed | Error dialog for the first missing field; nothing saved | Dialog "Please select a room type."; room 506 not added | **Pass** |

**Note on UI-07/UI-08:** the planned test data was 2 guests. The automated click on the guest spinner did not register, so the booking was made with 1 guest. Both values are within the Suite's base capacity of 3, so the expected invoice is the same. The actual data used (1 guest) is recorded above.

---


---

## 3. System test cases (service layer + MySQL)

Executed: 10 Nov 2026, 03:38 by `documentation/test-evidence/TestCaseRunner.java` on a freshly loaded sample database. T = execution date (10 Nov 2026). Actual results are written by the program from what each call returned; nothing in the Actual or Status columns is typed by hand.

| Section | Passed | Failed |
|---|---|---|
| A. Administrator authentication | 4 | 0 |
| B. Guest registration (FR-G1, BR-01) | 15 | 0 |
| C. Room management (FR-A1 to FR-A5) | 16 | 0 |
| D. Room availability search (FR-G2, BR-03) | 10 | 0 |
| E. Making reservations (FR-G3, BR-02 to BR-05, BR-09) | 18 | 0 |
| F. Invoice calculation (BR-07, BR-08, FR-I1) | 10 | 0 |
| G. Reservation search (FR-G4, FR-G5, FR-G6) | 9 | 0 |
| H. Modifying and cancelling reservations (FR-G7, BR-06) | 12 | 0 |
| **Total** | **94** | **0** |

### A. Administrator authentication

| Test Case ID | Type | Test Scenario | Preconditions | Test Steps | Test Data | Expected Result | Actual Result | Status |
|---|---|---|---|---|---|---|---|---|
| TC-AU-01 | Normal | Administrator signs in with correct credentials | Admin account exists (sample data) | Enter username and password; click Sign in | admin / Admin@123 | Login succeeds for 'admin' | Login succeeded: admin | **Pass** |
| TC-AU-02 | Invalid | Wrong password is refused | Admin account exists | Enter username and wrong password; click Sign in | admin / wrongpass | Rejected: "Invalid username or password." | Rejected: "Invalid username or password." | **Pass** |
| TC-AU-03 | Invalid | Unknown username gets the same message (no user enumeration) | - | Enter unknown username; click Sign in | nobody / Admin@123 | Rejected: "Invalid username or password." | Rejected: "Invalid username or password." | **Pass** |
| TC-AU-04 | Invalid | Empty credentials are refused | - | Leave both fields blank; click Sign in | (blank) / (blank) | Rejected: asks for both username and password | Rejected: "Please enter both username and password." | **Pass** |

### B. Guest registration (FR-G1, BR-01)

| Test Case ID | Type | Test Scenario | Preconditions | Test Steps | Test Data | Expected Result | Actual Result | Status |
|---|---|---|---|---|---|---|---|---|
| TC-GR-01 | Normal | Register a guest with a new 12-digit NIC | NIC not yet registered | Open Register; fill all four fields; click Register guest | 200045678912; Amaya Perera; 0771112223; amaya@example.com | Guest saved with a new guest ID | Saved as guest #8 (Amaya Perera) | **Pass** |
| TC-GR-02 | Normal | Register an international guest (passport + international number) | - | Fill form; click Register guest | P7654321; John Smith; +447911123456; john.smith@example.co.uk | Guest saved | Saved as guest #9 | **Pass** |
| TC-GR-03 | Normal | Old-format NIC with lowercase 'v' is accepted and normalised | - | Fill form; click Register guest | 901234567v; Dilini Fernando; 077-123 9876; dilini@example.com | Saved with NIC 901234567V and contact 0771239876 | Saved with NIC 901234567V and contact 0771239876 | **Pass** |
| TC-GR-04 | Invalid | Duplicate NIC/Passport is refused | TC-GR-01 executed | Register again with the same NIC | 200045678912; Other Name; 0770000000; other@example.com | Rejected: guest already registered | Rejected: "A guest with NIC/Passport 200045678912 is already registered." | **Pass** |
| TC-GR-05 | Invalid | Full name is mandatory | - | Leave Full name blank; click Register guest | 200045678913; (blank); 0771112223; a@example.com | Rejected: "Full name is required." | Rejected: "Full name is required." | **Pass** |
| TC-GR-06 | Invalid | Email without @ is refused | - | Enter malformed email; click Register guest | 200045678913; Test Guest; 0771112223; amaya.example.com | Rejected: asks for a valid email | Rejected: "Please enter a valid email address, e.g. name@example.com." | **Pass** |
| TC-GR-07 | Invalid | Contact number containing letters is refused | - | Enter letters in contact number; click Register guest | 200045678913; Test Guest; 07ABC12345; t@example.com | Rejected: contact number format message | Rejected: "Contact number must be 9-15 digits, optionally starting with + (e.g. 0771234567)." | **Pass** |
| TC-GR-08 | Boundary | Contact number with 8 digits (one below minimum) | - | Register | 200045678913; Test Guest; 07712345; t@example.com | Rejected: contact number format message | Rejected: "Contact number must be 9-15 digits, optionally starting with + (e.g. 0771234567)." | **Pass** |
| TC-GR-09 | Boundary | Contact number with exactly 9 digits (minimum) | - | Register | 200045678914; Nine Digit; 077123456; nine@example.com | Guest saved | Saved as guest #12 | **Pass** |
| TC-GR-10 | Boundary | NIC/Passport with 5 characters (one below minimum) | - | Register | AB123; Short Id; 0771112223; s@example.com | Rejected: NIC/Passport must be 6-12 letters or digits | Rejected: "NIC/Passport must be 6-12 letters or digits (e.g. 199012345678, 958765432V, N1234567)." | **Pass** |
| TC-GR-11 | Boundary | NIC/Passport with exactly 6 characters (minimum) | - | Register | AB1234; Six Chars; 0771112223; six@example.com | Guest saved | Saved as guest #13 | **Pass** |
| TC-GR-12 | Boundary | NIC/Passport with 13 characters (one above maximum) | - | Register | 1234567890123; Long Id; 0771112223; l@example.com | Rejected: NIC/Passport must be 6-12 letters or digits | Rejected: "NIC/Passport must be 6-12 letters or digits (e.g. 199012345678, 958765432V, N1234567)." | **Pass** |
| TC-GR-13 | Invalid | Name containing digits is refused | - | Register | 200045678915; John2; 0771112223; j@example.com | Rejected: name may contain only letters... | Rejected: "Full name may contain only letters, spaces, apostrophes, dots and hyphens (max 100)." | **Pass** |
| TC-GR-14 | Normal | Administrator searches guest records by partial name | TC-GR-01 executed | Guests screen; type search text; click Search | perera | Nimal Perera and Amaya Perera are listed | Amaya Perera, Nimal Perera | **Pass** |
| TC-GR-15 | Normal | Find a guest by NIC/Passport, ignoring case (used when booking) | TC-GR-02 executed | Find & Book; enter NIC/Passport; click Find | p7654321 | John Smith found | John Smith | **Pass** |

### C. Room management (FR-A1 to FR-A5)

| Test Case ID | Type | Test Scenario | Preconditions | Test Steps | Test Data | Expected Result | Actual Result | Status |
|---|---|---|---|---|---|---|---|---|
| TC-RM-01 | Normal | View all room records | Sample data loaded | Open Rooms screen | - | 14 rooms listed | 14 rooms listed | **Pass** |
| TC-RM-02 | Normal | Add a new room | Room 501 does not exist | Fill form; click Add room | 501; Suite; King; Available | Room 501 added and listed | Room 501 added and listed | **Pass** |
| TC-RM-03 | Invalid | Duplicate room ID is refused | TC-RM-02 executed | Add room with same ID | 501; Deluxe; Queen; Available | Rejected: room ID already in use | Rejected: "Room ID 501 is already in use (including previously removed rooms)." | **Pass** |
| TC-RM-04 | Invalid | Room ID is mandatory | - | Leave Room ID blank; click Add room | (blank); Suite; King; Available | Rejected: "Room ID is required." | Rejected: "Room ID is required." | **Pass** |
| TC-RM-05 | Invalid | Room ID with a space is refused | - | Add room | 5 01; Suite; King; Available | Rejected: room ID format message | Rejected: "Room ID must be 1-10 letters, digits or hyphens (e.g. 101)." | **Pass** |
| TC-RM-06 | Invalid | Room type is mandatory | - | Leave Room type empty; click Add room | 502; (none); King; Available | Rejected: "Please select a room type." | Rejected: "Please select a room type." | **Pass** |
| TC-RM-07 | Invalid | Bed type is mandatory | - | Leave Bed type empty; click Add room | 502; Suite; (none); Available | Rejected: "Please select a bed type." | Rejected: "Please select a bed type." | **Pass** |
| TC-RM-08 | Normal | Update a room's type and bed type | Room 501 exists | Select room 501; change fields; click Save changes | 501 -> Family Suite; Queen | Room 501 is Family Suite / Queen, rate LKR 18000.00 | Room 501 is Family Suite / Queen, rate LKR 18000.00 | **Pass** |
| TC-RM-09 | Normal | Change a room's availability status | Room 501 exists | Select room 501; click Under Maintenance | 501 -> Under Maintenance | Room 501 status is Under Maintenance | Room 501 status is Under Maintenance | **Pass** |
| TC-RM-10 | Normal | Filter rooms by type and status together | Sample data loaded | Choose filter Type=Standard and Status=Under Maintenance | Standard + Under Maintenance | Only room 104 | 104 | **Pass** |
| TC-RM-11 | Normal | Filter rooms by bed type | TC-RM-08 executed (501 is now Queen) | Choose filter Bed=King | King | 204, 301, 303, 401, 402 | 204, 301, 303, 401, 402 | **Pass** |
| TC-RM-12 | Invalid | Room with upcoming bookings cannot be removed | Room 101 has bookings #1001 and #1007 | Select room 101; click Remove room; confirm | 101 | Rejected: room has 2 current or upcoming reservation(s) | Rejected: "Room 101 has 2 current or upcoming reservation(s) and cannot be removed. Set it to Under Maintenance or cancel those reservations first." | **Pass** |
| TC-RM-13 | Boundary | Room with a stay in progress cannot be removed | Room 102 has booking #1005 (07 Nov 2026 (T-3) to 11 Nov 2026 (T+1)) | Select room 102; Remove; confirm | 102 | Rejected: room has 1 current or upcoming reservation(s) | Rejected: "Room 102 has 1 current or upcoming reservation(s) and cannot be removed. Set it to Under Maintenance or cancel those reservations first." | **Pass** |
| TC-RM-14 | Normal | Room without bookings is removed safely (soft delete) | Room 501 has no bookings | Select room 501; Remove room; confirm | 501 | Room 501 no longer listed; record kept in database as inactive | Listed: false; database record active: false | **Pass** |
| TC-RM-15 | Invalid | ID of a removed room cannot be reused | TC-RM-14 executed | Add room 501 again | 501; Suite; King; Available | Rejected: room ID already in use (including removed rooms) | Rejected: "Room ID 501 is already in use (including previously removed rooms)." | **Pass** |
| TC-RM-16 | Invalid | Removing a non-existent room | - | Remove room 999 | 999 | Rejected: "Room 999 does not exist." | Rejected: "Room 999 does not exist." | **Pass** |

### D. Room availability search (FR-G2, BR-03)

| Test Case ID | Type | Test Scenario | Preconditions | Test Steps | Test Data | Expected Result | Actual Result | Status |
|---|---|---|---|---|---|---|---|---|
| TC-AV-01 | Normal | Search Standard rooms; booked and maintenance rooms excluded | #1001 books room 101 20 Nov 2026 (T+10)-22 Nov 2026 (T+12); room 104 Under Maintenance | Find & Book; Type=Standard; enter dates; Search | Standard; 20 Nov 2026 (T+10) to 22 Nov 2026 (T+12) | 102, 103 | 102, 103 | **Pass** |
| TC-AV-02 | Boundary | Back-to-back stays are not treated as overlaps | #1001 (room 101) starts 20 Nov 2026 (T+10); #1008 (room 103) ends 18 Nov 2026 (T+8) | Search | Standard; 18 Nov 2026 (T+8) to 20 Nov 2026 (T+10) | 101, 102, 103 (101 and 103 are back-to-back) | 101, 102, 103 | **Pass** |
| TC-AV-03 | Normal | Room with status Reserved is never offered | Room 204 status = Reserved | Search | Deluxe; 10 Dec 2026 (T+30) to 11 Dec 2026 (T+31) | 201, 202, 203 (204 excluded) | 201, 202, 203 | **Pass** |
| TC-AV-04 | Normal | Cancelled booking does not block its dates | #1006 (room 202, 30 Nov 2026 (T+20)-04 Dec 2026 (T+24)) is Cancelled | Search | Deluxe; 30 Nov 2026 (T+20) to 04 Dec 2026 (T+24) | 201, 202, 203 (202 included) | 201, 202, 203 | **Pass** |
| TC-AV-05 | Normal | Search with no room type returns all free, bookable rooms | #1002 books 201 15 Nov 2026 (T+5)-21 Nov 2026 (T+11) | Leave Type empty; Search | Any type; 15 Nov 2026 (T+5) to 16 Nov 2026 (T+6) | 101, 102, 103, 202, 203, 301, 302, 303, 401, 402, 403 | 101, 102, 103, 202, 203, 301, 302, 303, 401, 402, 403 | **Pass** |
| TC-AV-06 | Normal | Family Suite search excludes the booked suite | #1004 books 401 24 Nov 2026 (T+14)-29 Nov 2026 (T+19) | Search | Family Suite; 25 Nov 2026 (T+15) to 26 Nov 2026 (T+16) | 402, 403 | 402, 403 | **Pass** |
| TC-AV-07 | Boundary | Search for check-in tomorrow violates the 2-day rule | - | Search | Standard; 11 Nov 2026 (T+1) to 13 Nov 2026 (T+3) | Rejected: bookings must be made at least 2 days in advance | Rejected: "Bookings must be made at least 2 days in advance. The earliest possible check-in date is 12 Nov 2026." | **Pass** |
| TC-AV-08 | Invalid | Check-out equal to check-in | - | Search | Standard; 15 Nov 2026 (T+5) to 15 Nov 2026 (T+5) | Rejected: check-out must be after check-in | Rejected: "Check-out date must be after the check-in date (minimum stay is one night)." | **Pass** |
| TC-AV-09 | Invalid | Check-out before check-in | - | Search | Standard; 16 Nov 2026 (T+6) to 14 Nov 2026 (T+4) | Rejected: check-out must be after check-in | Rejected: "Check-out date must be after the check-in date (minimum stay is one night)." | **Pass** |
| TC-AV-10 | Invalid | Dates not selected | - | Search without dates | Standard; (no dates) | Rejected: asks for both dates | Rejected: "Please select both check-in and check-out dates." | **Pass** |

### E. Making reservations (FR-G3, BR-02 to BR-05, BR-09)

| Test Case ID | Type | Test Scenario | Preconditions | Test Steps | Test Data | Expected Result | Actual Result | Status |
|---|---|---|---|---|---|---|---|---|
| TC-BK-01 | Boundary | Book exactly 2 days in advance (earliest allowed) | Guest Amaya Perera registered | Search Suite; select 302; enter NIC; Book room; confirm | 302; 12 Nov 2026 (T+2) to 13 Nov 2026 (T+3); 2 guests | Booking confirmed | Booked #1009 (room 302, 1 night(s)) | **Pass** |
| TC-BK-02 | Boundary | Book 1 day in advance | - | Book | 303; 11 Nov 2026 (T+1) to 13 Nov 2026 (T+3) | Rejected: at least 2 days in advance | Rejected: "Bookings must be made at least 2 days in advance. The earliest possible check-in date is 12 Nov 2026." | **Pass** |
| TC-BK-03 | Invalid | Book for today | - | Book | 303; 10 Nov 2026 (T) to 11 Nov 2026 (T+1) | Rejected: at least 2 days in advance | Rejected: "Bookings must be made at least 2 days in advance. The earliest possible check-in date is 12 Nov 2026." | **Pass** |
| TC-BK-04 | Invalid | Book with a check-in date in the past | - | Book (date typed manually) | 303; 09 Nov 2026 (T-1) to 11 Nov 2026 (T+1) | Rejected: at least 2 days in advance | Rejected: "Bookings must be made at least 2 days in advance. The earliest possible check-in date is 12 Nov 2026." | **Pass** |
| TC-BK-05 | Invalid | Exactly the same dates as an existing booking | #1002 books 201 15 Nov 2026 (T+5)-21 Nov 2026 (T+11) | Book | 201; 15 Nov 2026 (T+5) to 21 Nov 2026 (T+11) | Rejected: room already booked (#1002) | Rejected: "Room 201 is already booked from 15 Nov 2026 to 21 Nov 2026 (booking #1002). Please choose other dates or another room." | **Pass** |
| TC-BK-06 | Invalid | Partial overlap at the end of an existing booking | #1002 books 201 15 Nov 2026 (T+5)-21 Nov 2026 (T+11) | Book | 201; 20 Nov 2026 (T+10) to 23 Nov 2026 (T+13) | Rejected: room already booked (#1002) | Rejected: "Room 201 is already booked from 15 Nov 2026 to 21 Nov 2026 (booking #1002). Please choose other dates or another room." | **Pass** |
| TC-BK-07 | Invalid | New stay surrounds an existing booking | #1002 books 201 15 Nov 2026 (T+5)-21 Nov 2026 (T+11) | Book | 201; 14 Nov 2026 (T+4) to 22 Nov 2026 (T+12) | Rejected: room already booked (#1002) | Rejected: "Room 201 is already booked from 15 Nov 2026 to 21 Nov 2026 (booking #1002). Please choose other dates or another room." | **Pass** |
| TC-BK-08 | Boundary | Check-in on the day the previous guest checks out | #1002 ends 21 Nov 2026 (T+11) | Book | 201; 21 Nov 2026 (T+11) to 23 Nov 2026 (T+13) | Booking confirmed | Booked #1010 (room 201, 2 night(s)) | **Pass** |
| TC-BK-09 | Invalid | Room whose status is Reserved | Room 204 status = Reserved | Book | 204; 10 Dec 2026 (T+30) to 11 Dec 2026 (T+31) | Rejected: room is currently Reserved | Rejected: "Room 204 is currently Reserved and cannot be reserved." | **Pass** |
| TC-BK-10 | Invalid | Room under maintenance | Room 104 status = Under Maintenance | Book | 104; 10 Dec 2026 (T+30) to 11 Dec 2026 (T+31) | Rejected: room is currently Under Maintenance | Rejected: "Room 104 is currently Under Maintenance and cannot be reserved." | **Pass** |
| TC-BK-11 | Boundary | Number of guests equal to maximum occupancy | Deluxe max occupancy = 4 | Book | 202; 10 Dec 2026 (T+30) to 11 Dec 2026 (T+31); 4 guests | Booking confirmed | Booked #1011 (room 202, 1 night(s)) | **Pass** |
| TC-BK-12 | Boundary | Number of guests one above maximum occupancy | Deluxe max occupancy = 4 | Book | 203; 10 Dec 2026 (T+30) to 11 Dec 2026 (T+31); 5 guests | Rejected: room accommodates at most 4 guests | Rejected: "A Deluxe room can accommodate at most 4 guests (2 included + extra guests)." | **Pass** |
| TC-BK-13 | Invalid | Zero guests | - | Book | 203; 10 Dec 2026 (T+30) to 11 Dec 2026 (T+31); 0 guests | Rejected: at least 1 guest | Rejected: "Number of guests must be at least 1." | **Pass** |
| TC-BK-14 | Invalid | Guest who has not registered | NIC NEWGUEST1 not registered | Book | 203; 10 Dec 2026 (T+30) to 11 Dec 2026 (T+31); guest NEWGUEST1 | Rejected: select a registered guest | Rejected: "Please select a registered guest before booking." | **Pass** |
| TC-BK-15 | Normal | Re-book the dates of a cancelled reservation | #1006 (room 202) is Cancelled | Book | 202; 30 Nov 2026 (T+20) to 04 Dec 2026 (T+24); 2 guests | Booking confirmed | Booked #1012 (room 202, 4 night(s)) | **Pass** |
| TC-BK-16 | Normal | Booking is stored as Confirmed with the LKR 10,000 advance | TC-BK-01 executed | Reservations; search the new booking ID | Booking from TC-BK-01 | Status Confirmed; advance 10000.00 | Status Confirmed; advance 10000.00 | **Pass** |
| TC-BK-17 | Invalid | Room that does not exist | - | Book | 999; 10 Dec 2026 (T+30) to 11 Dec 2026 (T+31) | Rejected: "Room 999 does not exist." | Rejected: "Room 999 does not exist." | **Pass** |
| TC-BK-18 | Boundary | Eight simultaneous bookings of the same room and dates (concurrency) | Room 303 free 30 Dec 2026 (T+50)-01 Jan 2027 (T+52) | 8 threads call Book at the same instant | 303; 30 Dec 2026 (T+50) to 01 Jan 2027 (T+52) | Exactly 1 booking succeeds; 7 are rejected as overlapping | 1 succeeded, 7 rejected | **Pass** |

### F. Invoice calculation (BR-07, BR-08, FR-I1)

| Test Case ID | Type | Test Scenario | Preconditions | Test Steps | Test Data | Expected Result | Actual Result | Status |
|---|---|---|---|---|---|---|---|---|
| TC-IN-01 | Normal | Standard room, 2 nights, guests within capacity, 10% tax | Room 102 free | Book via Find & Book; open invoice | 102; 09 Jan 2027 (T+60) to 11 Jan 2027 (T+62); 2 guests | base 12000.00; extra 0.00; discount 0.00; tax 1200.00; advance 10000.00; payable 3200.00 | base 12000.00; extra 0.00; discount 0.00; tax 1200.00; advance 10000.00; payable 3200.00 | **Pass** |
| TC-IN-02 | Boundary | 4 nights (one below discount threshold), guests = capacity | Room 202 free | Book via Find & Book; open invoice | 202; 09 Jan 2027 (T+60) to 13 Jan 2027 (T+64); 2 guests | base 36000.00; extra 0.00; discount 0.00; tax 4320.00; advance 10000.00; payable 30320.00 | base 36000.00; extra 0.00; discount 0.00; tax 4320.00; advance 10000.00; payable 30320.00 | **Pass** |
| TC-IN-03 | Boundary | One guest above capacity: extra charge per guest per night | Room 203 free | Book via Find & Book; open invoice | 203; 09 Jan 2027 (T+60) to 13 Jan 2027 (T+64); 3 guests (capacity 2) | base 36000.00; extra 6000.00; discount 0.00; tax 5040.00; advance 10000.00; payable 37040.00 | base 36000.00; extra 6000.00; discount 0.00; tax 5040.00; advance 10000.00; payable 37040.00 | **Pass** |
| TC-IN-04 | Boundary | Exactly 5 nights: 12% discount on base charge | Room 201 free | Book via Find & Book; open invoice | 201; 09 Jan 2027 (T+60) to 14 Jan 2027 (T+65); 2 guests | base 45000.00; extra 0.00; discount 5400.00; tax 4752.00; advance 10000.00; payable 34352.00 | base 45000.00; extra 0.00; discount 5400.00; tax 4752.00; advance 10000.00; payable 34352.00 | **Pass** |
| TC-IN-05 | Normal | Discount applies to base charge only, not extra-guest charges | Room 401 free | Book via Find & Book; open invoice | 401; 09 Jan 2027 (T+60) to 14 Jan 2027 (T+65); 6 guests (capacity 4) | base 90000.00; extra 25000.00; discount 10800.00; tax 15630.00; advance 10000.00; payable 109830.00 | base 90000.00; extra 25000.00; discount 10800.00; tax 15630.00; advance 10000.00; payable 109830.00 | **Pass** |
| TC-IN-06 | Normal | Suite tax rate 15% | Room 301 free | Book via Find & Book; open invoice | 301; 09 Jan 2027 (T+60) to 10 Jan 2027 (T+61); 3 guests | base 14000.00; extra 0.00; discount 0.00; tax 2100.00; advance 10000.00; payable 6100.00 | base 14000.00; extra 0.00; discount 0.00; tax 2100.00; advance 10000.00; payable 6100.00 | **Pass** |
| TC-IN-07 | Normal | Family Suite, 7 nights: discount then 15% tax on the discounted subtotal | Room 402 free | Book via Find & Book; open invoice | 402; 09 Jan 2027 (T+60) to 16 Jan 2027 (T+67); 4 guests | base 126000.00; extra 0.00; discount 15120.00; tax 16632.00; advance 10000.00; payable 117512.00 | base 126000.00; extra 0.00; discount 15120.00; tax 16632.00; advance 10000.00; payable 117512.00 | **Pass** |
| TC-IN-08 | Boundary | Advance larger than the bill gives a refund | Room 103 free | Book via Find & Book; open invoice | 103; 09 Jan 2027 (T+60) to 10 Jan 2027 (T+61); 1 guest | payable -3400.00 and invoice marked 'Refund due' | payable -3400.00; refund due: true | **Pass** |
| TC-IN-09 | Normal | Worked example from the analysis (stored seed invoice #1002) | Sample data loaded | Reservations; select #1002; View invoice | #1002: Deluxe, 6 nights, 4 guests | base 54000.00; extra 18000.00; discount 6480.00; tax 7862.40; advance 10000.00; payable 63382.40 | base 54000.00; extra 18000.00; discount 6480.00; tax 7862.40; advance 10000.00; payable 63382.40 | **Pass** |
| TC-IN-10 | Normal | Every stored invoice equals a fresh recalculation | All tests above executed | Recalculate each reservation's invoice and compare with the stored one | All reservations | 0 mismatches | 21 invoices checked, 0 mismatches | **Pass** |

### G. Reservation search (FR-G4, FR-G5, FR-G6)

| Test Case ID | Type | Test Scenario | Preconditions | Test Steps | Test Data | Expected Result | Actual Result | Status |
|---|---|---|---|---|---|---|---|---|
| TC-SR-01 | Normal | Search by existing booking ID | Sample data loaded | Reservations; enter ID; click Find | 1002 | #1002 Kavindi Silva, room 201 | #1002 Kavindi Silva, room 201 | **Pass** |
| TC-SR-02 | Invalid | Search by a booking ID that does not exist | - | Enter ID; click Find | 9999 | Not found (empty result) | Not found | **Pass** |
| TC-SR-03 | Normal | Search by partial guest name (lower case) | Sample data loaded | Enter name; click Search | nimal | #1001, #1006 | #1001, #1006 | **Pass** |
| TC-SR-04 | Normal | Search by guest name in upper case | - | Enter name; click Search | SILVA | #1002 | #1002 | **Pass** |
| TC-SR-05 | Invalid | Guest name with no match | - | Enter name; click Search | Xyz | No results | No results | **Pass** |
| TC-SR-06 | Normal | View reservations by check-in date (one match) | #1002 checks in 15 Nov 2026 (T+5) | Choose check-in date; click View | 15 Nov 2026 (T+5) | #1002 | #1002 | **Pass** |
| TC-SR-07 | Normal | View by check-in date with several matches (binary search returns all) | Section F created 8 bookings checking in 09 Jan 2027 (T+60) | Choose date; View | 09 Jan 2027 (T+60) | 8 reservations, in booking-ID order | 8 reservations, in booking-ID order | **Pass** |
| TC-SR-08 | Invalid | Check-in date with no reservations | - | Choose date; View | 17 Feb 2027 (T+99) | No results | No results | **Pass** |
| TC-SR-09 | Normal | All reservations are listed in check-in order | - | Click Show all | - | Check-in dates are in ascending order | 21 reservations; ascending: true | **Pass** |

### H. Modifying and cancelling reservations (FR-G7, BR-06)

| Test Case ID | Type | Test Scenario | Preconditions | Test Steps | Test Data | Expected Result | Actual Result | Status |
|---|---|---|---|---|---|---|---|---|
| TC-MD-01 | Normal | Change the number of guests; invoice is recalculated | Booking from TC-BK-01 (Suite 302, 1 night, check-in 12 Nov 2026 (T+2)) | Select booking; Modify; set guests; OK | 4 guests (capacity 3) | 4 guests; payable 8400.00 | 4 guests; payable 8400.00 | **Pass** |
| TC-MD-02 | Invalid | Extend a stay into another guest's booking | #1001 (101, 20 Nov 2026 (T+10)-22 Nov 2026 (T+12)); #1007 (101) starts 22 Nov 2026 (T+12) | Select #1001; Modify; change check-out; OK | #1001 -> 20 Nov 2026 (T+10) to 23 Nov 2026 (T+13) | Rejected: room already booked (#1007) | Rejected: "Room 101 is already booked from 22 Nov 2026 to 25 Nov 2026 (booking #1007). Please choose other dates or another room." | **Pass** |
| TC-MD-03 | Normal | Move a stay so it overlaps only its own old dates | #1001 (101, 20 Nov 2026 (T+10)-22 Nov 2026 (T+12)) | Select #1001; Modify; change dates; OK | #1001 -> 19 Nov 2026 (T+9) to 21 Nov 2026 (T+11) | Accepted; 2 nights; payable 3200.00 | Accepted; 2 nights; payable 3200.00 | **Pass** |
| TC-MD-04 | Invalid | Modify a booking that checks in today (inside 24 hours) | #1003 checks in 10 Nov 2026 (T) | Select #1003; Modify | #1003 | Rejected: not allowed within 24 hours of check-in | Rejected: "Reservation #1003 can no longer be modified or cancelled: changes are not allowed within 24 hours of check-in (deadline was 09 Nov 2026 14:00)." | **Pass** |
| TC-MD-05 | Invalid | Move a booking to a date less than 2 days away | #1004 checks in 24 Nov 2026 (T+14) | Select #1004; Modify; new dates; OK | #1004 -> 11 Nov 2026 (T+1) to 13 Nov 2026 (T+3) | Rejected: at least 2 days in advance | Rejected: "Bookings must be made at least 2 days in advance. The earliest possible check-in date is 12 Nov 2026." | **Pass** |
| TC-MD-06 | Boundary | Increase guests above maximum occupancy | #1002 Deluxe (max 4) | Select #1002; Modify; guests = 5; OK | #1002 -> 5 guests | Rejected: at most 4 guests | Rejected: "A Deluxe room can accommodate at most 4 guests (2 included + extra guests)." | **Pass** |
| TC-CN-01 | Normal | Cancel an eligible booking; its room becomes available again | #1004 (401, 24 Nov 2026 (T+14)-29 Nov 2026 (T+19)) Confirmed | Select #1004; Cancel reservation; Yes | #1004 | Status Cancelled; Family Suite search 25 Nov 2026 (T+15)-26 Nov 2026 (T+16) returns 401, 402, 403 | Status Cancelled; available: 401, 402, 403 | **Pass** |
| TC-CN-02 | Invalid | Cancel a booking that checks in today (inside 24 hours) | #1003 checks in 10 Nov 2026 (T) | Select #1003; Cancel reservation | #1003 | Rejected: not allowed within 24 hours of check-in | Rejected: "Reservation #1003 can no longer be modified or cancelled: changes are not allowed within 24 hours of check-in (deadline was 09 Nov 2026 14:00)." | **Pass** |
| TC-CN-03 | Invalid | Cancel a stay already in progress | #1005 checked in 07 Nov 2026 (T-3) | Select #1005; Cancel reservation | #1005 | Rejected: not allowed within 24 hours of check-in | Rejected: "Reservation #1005 can no longer be modified or cancelled: changes are not allowed within 24 hours of check-in (deadline was 06 Nov 2026 14:00)." | **Pass** |
| TC-CN-04 | Invalid | Cancel a booking that is already cancelled | #1006 is Cancelled | Select #1006; Cancel reservation | #1006 | Rejected: already cancelled | Rejected: "Reservation #1006 is already cancelled." | **Pass** |
| TC-CN-05 | Invalid | Modify a cancelled booking | #1006 is Cancelled | Select #1006; Modify | #1006 | Rejected: already cancelled | Rejected: "Reservation #1006 is already cancelled." | **Pass** |
| TC-CN-06 | Invalid | Cancel a booking ID that does not exist | - | Cancel #9999 | 9999 | Rejected: "Booking #9999 was not found." | Rejected: "Booking #9999 was not found." | **Pass** |

---

## 4. Unit and integration tests (JUnit 5)

Executed with `mvn clean package` on 10 Nov 2026, 03:38. Results below are extracted automatically from Maven Surefire's XML reports (`target/surefire-reports`).

| Test class | Tests | Failures | Errors | Skipped |
|---|---|---|---|---|
| DatabaseIntegrationTest | 3 | 0 | 0 | 0 |
| InvoiceCalculatorTest | 15 | 0 | 0 | 0 |
| ModelValidationTest | 6 | 0 | 0 | 0 |
| AvailabilityFinderTest | 4 | 0 | 0 | 0 |
| ReservationSearchTest | 5 | 0 | 0 | 0 |
| ReservationValidatorTest | 13 | 0 | 0 | 0 |

| # | Test class | Test method / case | Result |
|---|---|---|---|
| UT-01 | DatabaseIntegrationTest | storedInvoicesMatchCalculator | Pass |
| UT-02 | DatabaseIntegrationTest | roomPackagesMatchTableOneOfTheBrief | Pass |
| UT-03 | DatabaseIntegrationTest | adminLoginAcceptsCorrectPasswordOnly | Pass |
| UT-04 | InvoiceCalculatorTest | refundIsDueWhenAdvanceExceedsBill | Pass |
| UT-05 | InvoiceCalculatorTest | totalsAreConsistent | Pass |
| UT-06 | InvoiceCalculatorTest | calculatesEveryStepInOrder, data row 1 | Pass |
| UT-07 | InvoiceCalculatorTest | calculatesEveryStepInOrder, data row 2 | Pass |
| UT-08 | InvoiceCalculatorTest | calculatesEveryStepInOrder, data row 3 | Pass |
| UT-09 | InvoiceCalculatorTest | calculatesEveryStepInOrder, data row 4 | Pass |
| UT-10 | InvoiceCalculatorTest | calculatesEveryStepInOrder, data row 5 | Pass |
| UT-11 | InvoiceCalculatorTest | calculatesEveryStepInOrder, data row 6 | Pass |
| UT-12 | InvoiceCalculatorTest | calculatesEveryStepInOrder, data row 7 | Pass |
| UT-13 | InvoiceCalculatorTest | calculatesEveryStepInOrder, data row 8 | Pass |
| UT-14 | InvoiceCalculatorTest | calculatesEveryStepInOrder, data row 9 | Pass |
| UT-15 | InvoiceCalculatorTest | calculatesEveryStepInOrder, data row 10 | Pass |
| UT-16 | InvoiceCalculatorTest | calculatesEveryStepInOrder, data row 11 | Pass |
| UT-17 | InvoiceCalculatorTest | calculatesEveryStepInOrder, data row 12 | Pass |
| UT-18 | InvoiceCalculatorTest | discountStrategyFactoryUsesFiveNightThreshold | Pass |
| UT-19 | ModelValidationTest | reservationComputesNightsAndOverlap | Pass |
| UT-20 | ModelValidationTest | guestRejectsMalformedValues | Pass |
| UT-21 | ModelValidationTest | roomTypeCountsExtraGuests | Pass |
| UT-22 | ModelValidationTest | roomValidatesIdAndRequiredFields | Pass |
| UT-23 | ModelValidationTest | guestRequiresEveryField | Pass |
| UT-24 | ModelValidationTest | validGuestIsNormalised | Pass |
| UT-25 | AvailabilityFinderTest | backToBackStayIsAvailable | Pass |
| UT-26 | AvailabilityFinderTest | nullTypeSearchesAllTypes | Pass |
| UT-27 | AvailabilityFinderTest | noRoomsOfTypeGivesEmptyResult | Pass |
| UT-28 | AvailabilityFinderTest | excludesClashingMaintenanceRemovedAndOtherTypes | Pass |
| UT-29 | ReservationSearchTest | findsByPartialGuestNameIgnoringCase | Pass |
| UT-30 | ReservationSearchTest | binarySearchReturnsEmptyForDatesWithNoCheckIns | Pass |
| UT-31 | ReservationSearchTest | binarySearchFindsAllReservationsOnADate | Pass |
| UT-32 | ReservationSearchTest | findsByBookingId | Pass |
| UT-33 | ReservationSearchTest | sortsByCheckInThenBookingId | Pass |
| UT-34 | ReservationValidatorTest | missingDatesAreRejected | Pass |
| UT-35 | ReservationValidatorTest | checkInTwoDaysAheadIsAccepted | Pass |
| UT-36 | ReservationValidatorTest | checkInTodayOrInThePastIsRejected | Pass |
| UT-37 | ReservationValidatorTest | changeAllowedBeforeCutoff | Pass |
| UT-38 | ReservationValidatorTest | guestCountMustBeBetweenOneAndMaxOccupancy | Pass |
| UT-39 | ReservationValidatorTest | overlappingStaysAreRejected | Pass |
| UT-40 | ReservationValidatorTest | onlyAvailableActiveRoomsCanBeReserved | Pass |
| UT-41 | ReservationValidatorTest | backToBackStaysAreAllowed | Pass |
| UT-42 | ReservationValidatorTest | cancelledReservationCannotBeChangedAgain | Pass |
| UT-43 | ReservationValidatorTest | cancelledAndSelfReservationsAreIgnored | Pass |
| UT-44 | ReservationValidatorTest | checkOutMustBeAfterCheckIn | Pass |
| UT-45 | ReservationValidatorTest | checkInOneDayAheadIsRejected | Pass |
| UT-46 | ReservationValidatorTest | changeRejectedAtAndAfterCutoff | Pass |

**Calculator data rows (UT data rows 1-12):** rows 1-8 reproduce seed invoices #1001-#1008 (`sample-data.sql`); row 9 Deluxe 4 nights 3 guests (capacity+1, no discount); row 10 Deluxe 5 nights 2 guests (discount boundary); rows 11-12 Suite 1 night with 3 guests (= capacity) and 4 guests (capacity+1).

---

## 5. Defects found during development testing

| # | Found by | Defect | Fix | Re-test |
|---|---|---|---|---|
| D-01 | JUnit `ReservationSearchTest` (Phase 4) | Expected value in the test was wrong ("w" also matches "Rizwan"; results are in check-in order). The code was correct. | Test expectation corrected | Pass |
| D-02 | GUI testing (Phase 5) | Combo boxes showed blank instead of their prompt text after being cleared (JavaFX behaviour) | `358842UiHelper.keepPromptText()` custom button cell | Pass (screenshot 15-rooms-prompt-fixed) |
| D-03 | GUI testing | Long confirmation messages truncated with "…" | Dialog minimum height = preferred size | Pass (UI-07, UI-12) |
| D-04 | GUI testing | Invoice of a cancelled booking still said "Final amount payable" | Cancelled invoices show "nothing payable; advance to refund" | Pass (UI-11) |
| D-05 | GUI testing | Payable column showed negative amounts ("LKR -3,400.00") | Shows "Refund LKR 3,400.00" or "Void" | Pass (UI-11) |
| D-06 | GUI testing | Date fields used US format (MM/dd/yyyy) | dd/MM/yyyy converter on all date pickers | Pass (UI-05, UI-07) |
| D-07 | GUI testing | Booking panel layout shifted when a room was selected | Fixed minimum heights for the dynamic labels | Pass |
| D-08 | GUI testing | Filter bar truncated at the default window size | Window opens maximised; toolbar controls keep their preferred width | Pass |
| D-09 | Sample-data review | Booking #1003 (check-in tomorrow) was only blocked by the 24-hour rule after 14:00 | Check-in moved to today, so it is always inside the window | Pass (TC-MD-04, TC-CN-02) |

