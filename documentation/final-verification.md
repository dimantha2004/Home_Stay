# Final verification – SmartStay (CI6115, Student ID 358842)

Verified 10 November 2026 against the coursework brief (`PROGRAMMING_III.pdf`) and the finished project.

## Verification runs (10 Nov 2026)

| Check | Result |
|---|---|
| `mvn clean package` on a freshly loaded database | BUILD SUCCESS; 46 / 46 JUnit tests passed; jar built |
| System test runner (94 cases) on clean sample data | 94 passed, 0 failed (`test-evidence/phase8-verification-run.log`) |
| Application started with `run.bat` (packaged jar, no Maven/IDE) | Window opened; admin login → dashboard with sample data |
| UML ↔ code check (script) | Every class, field and method in `src/main/java` appears in `uml/*.puml` |
| Student-ID prefix check (script) | Every class in all 6 UML diagrams is named `358842…`; the 46 code types use plain Java names |
| PDF content check (script) | Integrity sentence (exact), Parts 1–3, all 94 TC / 15 UI / 46 UT test rows present, no failed test |

## Brief requirements

| Brief item | Evidence | Status |
|---|---|---|
| Room attributes: ID, type, bed type, daily rate (type-specific), availability status | `358842Room`, `358842RoomType`, `rooms` / `room_types` tables | ✔ |
| Table 1 packages (rate, breakfast, extra-guest charge, tax) | `sample-data.sql`; TC-IN-01 to TC-IN-07; UT-02 (`roomPackagesMatchTableOneOfTheBrief`) | ✔ |
| Guest registration: NIC/Passport, name, contact, email | TC-GR-01 to TC-GR-15 | ✔ |
| LKR 10,000 refundable advance at reservation | TC-BK-16, invoice step 5 | ✔ |
| Only Available rooms can be reserved | TC-AV-03, TC-BK-09, TC-BK-10 | ✔ |
| Booking requires type, guests, check-in, check-out | TC-AV-10, TC-BK-13, UI-06 | ✔ |
| Book at least 2 days in advance | TC-BK-01 to TC-BK-04, TC-AV-07, UI-05 | ✔ |
| No modify/cancel within 24 h of check-in | TC-MD-04, TC-CN-02, TC-CN-03, UT validator 13:59/14:00 | ✔ |
| 12% discount on base for 5+ nights | TC-IN-02, TC-IN-04, TC-IN-05, TC-IN-07 | ✔ |
| Bill steps 1–5 in order | `358842InvoiceCalculator`; TC-IN-01 to TC-IN-10 | ✔ |
| Admin: add / update / remove rooms; manage status; view all | TC-RM-01 to TC-RM-16, UI-12, UI-15 | ✔ |
| Guest: register; search rooms by type and date; reserve | TC-GR-*, TC-AV-*, TC-BK-* | ✔ |
| Guest: search reservations by name or booking ID | TC-SR-01 to TC-SR-05, UI-09, UI-10 | ✔ |
| Guest: view reservations by check-in date | TC-SR-06 to TC-SR-09 | ✔ |
| Guest: cancel eligible reservations | TC-CN-01 to TC-CN-06 | ✔ |
| Invoice shows room, guest, dates, nights, guests, extras, discount, tax, advance, final amount | UI-08 (Figure 12 in report) | ✔ |
| Deliverable 1: class diagram + discussion | Report Section 4 (6 diagrams, responsibilities, relationships, decisions) | ✔ |
| Deliverable 2: source code with classes/objects, OOP, data structures, algorithms | `src/`; report Section 5 with 12 code listings | ✔ |
| Deliverable 3: full set of test cases (standard template) | Report Section 6; `test-cases/358842_Test_Cases.md` | ✔ |
| Every class in the diagram prefixed with student ID | Every diagram class is named `358842…` (e.g. `358842BookingController`); the code uses the plain names (`BookingController`) (report 4.1) | ✔ |
| Screenshots of code and user interface | Report 5.4 (code listings from source) and 5.6 (14 UI screenshots) | ✔ (see note 1) |
| Integrity declaration sentence | Report cover and final page | ✔ |
| Report as PDF + code and libraries in a single ZIP | `submission/358842_SmartStay_Report.pdf` + `submission/358842_SmartStay_Project.zip` (includes `dist/lib`) | ✔ |

## Marking rubric

| Criterion (marks) | What the first-class band asks for | Evidence |
|---|---|---|
| CD – classes and objects (5) | All relevant classes identified and scoped | 46 types, responsibilities table (report 4.2) |
| CD – fields and methods (5) | Correct types, visibility, responsibilities for every class | Full members with types and visibility; script-verified against code |
| CD – associations (5) | Associations, multiplicities, inheritance, composition | Inheritance, realisation, association with multiplicities, composition, aggregation (report 4.3) |
| CD – naming (5) | Meaningful names; every class prefixed | `358842` prefix on every class in the diagrams; meaningful plain names in code |
| Functional modules (30) | All admin, guest, invoice functions; all rules and bill steps | 155 / 155 tests pass; brief-requirements table above |
| OOP concepts (10) | Encapsulation, inheritance, polymorphism, abstraction; design matches diagram | Report 4.5, 4.6; UML check |
| Data structures (5) | Well chosen and justified | Report 5.2 |
| Algorithms (5) | Correct, efficient search, validation, billing | Report 5.3 (Big-O), Listings 1, 4–7, 10 |
| Test cases (10) | Standard template; normal, boundary and invalid; clear results | Report Section 6 (155 cases with actual results) |
| Code clarity (5) | Code shows the algorithm | Numbered bill steps, two-pass availability, commented binary search |
| Naming (5) | Conventional names | Java naming conventions throughout |
| Comments (5) | Concise, informative comments | Javadoc on classes and public methods; algorithm comments |
| UI/UX (5) | Clear prompts, validation, errors; UX evaluated | Report 5.6, 5.7 (Nielsen heuristics), GUI tests UI-01 to UI-15 |

## Notes for the student before submitting

1. The brief asks for "screenshots of the code". The report shows code as listings taken directly from the source files with real line numbers. If your tutor expects literal IDE screenshots, add a few from IntelliJ (`::figure` lines in `report/report.md`, then rebuild).
2. The cover shows only the student ID (all the brief requires); add your name in `report/build_report.py` if you wish.
3. Check the references against your own reading and set your own access dates.
4. Check Kingston's and the module's guidance on the use of generative AI tools and declare their use if required.
5. The ZIP contains `db.properties` with the local MySQL password used during development; change it if that password is used anywhere else.
