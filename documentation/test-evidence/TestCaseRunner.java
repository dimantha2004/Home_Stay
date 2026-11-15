import com.smartstay.billing.InvoiceCalculator;
import com.smartstay.dao.RoomDao;
import com.smartstay.exception.ValidationException;
import com.smartstay.model.*;
import com.smartstay.service.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Executes the documented system test cases against the real MySQL database
 * (freshly loaded with database/schema.sql + sample-data.sql) and writes the
 * test-case table with the ACTUAL results observed in this run.
 *
 * Run from the project root after `mvn compile`:
 *   java -cp "target/classes;<mysql-connector-j.jar>" documentation/test-evidence/TestCaseRunner.java
 *
 * Dates are relative to the execution day T (sample data is relative to CURDATE()).
 * WARNING: modifies the database - reload the sample data afterwards.
 */
public class TestCaseRunner {

    static final LocalDate T = LocalDate.now();
    static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH);

    static final List<String> markdown = new ArrayList<>();
    static final Map<String, int[]> sectionCounts = new LinkedHashMap<>();
    static String section;
    static int passed, failed;

    static final GuestService guests = new GuestService();
    static final RoomService rooms = new RoomService();
    static final ReservationService reservations = new ReservationService();
    static final AuthService auth = new AuthService();

    static Guest amaya;        // registered in TC-GR-01, used for bookings
    static int firstBookingId;        // created in TC-BK-01, modified in TC-MD-01

    interface Action { String run() throws Exception; }

    // ------------------------------------------------------------------ helpers

    /** "11 Nov 2026 (T+2)" */
    static String d(int offset) {
        String rel = offset == 0 ? "T" : (offset > 0 ? "T+" + offset : "T" + offset);
        return T.plusDays(offset).format(DATE) + " (" + rel + ")";
    }

    static LocalDate t(int offset) { return T.plusDays(offset); }

    static void section(String title) {
        section = title;
        sectionCounts.put(title, new int[2]);
        markdown.add("");
        markdown.add("### " + title);
        markdown.add("");
        markdown.add("| Test Case ID | Type | Test Scenario | Preconditions | Test Steps | Test Data | Expected Result | Actual Result | Status |");
        markdown.add("|---|---|---|---|---|---|---|---|---|");
    }

    static void tc(String id, String type, String scenario, String preconditions, String steps, String data,
                   String expected, Action action, Predicate<String> passIf) {
        String actual;
        try {
            actual = action.run();
        } catch (ValidationException e) {
            actual = "Rejected: \"" + e.getMessage() + "\"";
        } catch (Exception e) {
            actual = "ERROR: " + e;
        }
        boolean ok = passIf.test(actual);
        if (ok) passed++; else failed++;
        sectionCounts.get(section)[ok ? 0 : 1]++;
        markdown.add("| " + String.join(" | ", cell(id), type, cell(scenario), cell(preconditions), cell(steps),
                cell(data), cell(expected), cell(actual), ok ? "**Pass**" : "**FAIL**") + " |");
        System.out.println((ok ? "PASS " : "FAIL ") + id + " -> " + actual);
    }

    static String cell(String s) { return s.replace("|", "\\|").replace("\n", " "); }

    static Predicate<String> rejected(String fragment) {
        return a -> a.startsWith("Rejected") && a.contains(fragment);
    }

    static Predicate<String> is(String expected) { return a -> a.equals(expected); }

    static RoomType type(String code) {
        return rooms.findAllRoomTypes().stream().filter(r -> r.getTypeCode().equals(code)).findFirst().orElseThrow();
    }

    static String ids(List<Room> list) {
        return list.stream().map(Room::getRoomId).collect(Collectors.joining(", "));
    }

    static String bookingIds(List<Reservation> list) {
        return list.isEmpty() ? "No results"
                : list.stream().map(r -> "#" + r.getBookingId()).collect(Collectors.joining(", "));
    }

    static String money(Invoice i) {
        return "base " + i.getBaseCharge() + "; extra " + i.getExtraGuestCharge() + "; discount " + i.getDiscount()
                + "; tax " + i.getTax() + "; advance " + i.getAdvance() + "; payable " + i.getFinalAmount();
    }

    static String bookAndBill(String roomId, int from, int to, int guestCount) {
        return money(reservations.book(amaya, roomId, guestCount, t(from), t(to)).getInvoice());
    }

    static String book(String roomId, int from, int to, int guestCount) {
        Reservation r = reservations.book(amaya, roomId, guestCount, t(from), t(to));
        return "Booked #" + r.getBookingId() + " (room " + r.getRoom().getRoomId() + ", " + r.getNights() + " night(s))";
    }

    static Reservation find(int bookingId) {
        return reservations.buildSearchIndex().findByBookingId(bookingId).orElseThrow();
    }

    // ------------------------------------------------------------------ test cases

    public static void main(String[] args) throws Exception {
        LocalDateTime started = LocalDateTime.now();

        section("A. Administrator authentication");
        tc("TC-AU-01", "Normal", "Administrator signs in with correct credentials", "Admin account exists (sample data)",
                "Enter username and password; click Sign in", "admin / Admin@123", "Login succeeds for 'admin'",
                () -> "Login succeeded: " + auth.login("admin", "Admin@123").getUsername(), is("Login succeeded: admin"));
        tc("TC-AU-02", "Invalid", "Wrong password is refused", "Admin account exists",
                "Enter username and wrong password; click Sign in", "admin / wrongpass",
                "Rejected: \"Invalid username or password.\"",
                () -> auth.login("admin", "wrongpass").getUsername(), rejected("Invalid username or password."));
        tc("TC-AU-03", "Invalid", "Unknown username gets the same message (no user enumeration)", "-",
                "Enter unknown username; click Sign in", "nobody / Admin@123",
                "Rejected: \"Invalid username or password.\"",
                () -> auth.login("nobody", "Admin@123").getUsername(), rejected("Invalid username or password."));
        tc("TC-AU-04", "Invalid", "Empty credentials are refused", "-", "Leave both fields blank; click Sign in",
                "(blank) / (blank)", "Rejected: asks for both username and password",
                () -> auth.login("", "").getUsername(), rejected("Please enter both username and password."));

        section("B. Guest registration (FR-G1, BR-01)");
        tc("TC-GR-01", "Normal", "Register a guest with a new 12-digit NIC", "NIC not yet registered",
                "Open Register; fill all four fields; click Register guest",
                "200045678912; Amaya Perera; 0771112223; amaya@example.com", "Guest saved with a new guest ID",
                () -> {
                    amaya = guests.register("200045678912", "Amaya Perera", "0771112223", "amaya@example.com");
                    return "Saved as guest #" + amaya.getGuestId() + " (" + amaya.getFullName() + ")";
                }, a -> a.startsWith("Saved as guest #"));
        tc("TC-GR-02", "Normal", "Register an international guest (passport + international number)", "-",
                "Fill form; click Register guest", "P7654321; John Smith; +447911123456; john.smith@example.co.uk",
                "Guest saved", () -> "Saved as guest #" + guests.register("P7654321", "John Smith", "+447911123456",
                        "john.smith@example.co.uk").getGuestId(), a -> a.startsWith("Saved as guest #"));
        tc("TC-GR-03", "Normal", "Old-format NIC with lowercase 'v' is accepted and normalised", "-",
                "Fill form; click Register guest", "901234567v; Dilini Fernando; 077-123 9876; dilini@example.com",
                "Saved with NIC 901234567V and contact 0771239876",
                () -> {
                    Guest g = guests.register("901234567v", "Dilini Fernando", "077-123 9876", "dilini@example.com");
                    return "Saved with NIC " + g.getNicPassport() + " and contact " + g.getContactNumber();
                }, is("Saved with NIC 901234567V and contact 0771239876"));
        tc("TC-GR-04", "Invalid", "Duplicate NIC/Passport is refused", "TC-GR-01 executed",
                "Register again with the same NIC", "200045678912; Other Name; 0770000000; other@example.com",
                "Rejected: guest already registered",
                () -> guests.register("200045678912", "Other Name", "0770000000", "other@example.com").toString(),
                rejected("already registered"));
        tc("TC-GR-05", "Invalid", "Full name is mandatory", "-", "Leave Full name blank; click Register guest",
                "200045678913; (blank); 0771112223; a@example.com", "Rejected: \"Full name is required.\"",
                () -> guests.register("200045678913", " ", "0771112223", "a@example.com").toString(),
                rejected("Full name is required."));
        tc("TC-GR-06", "Invalid", "Email without @ is refused", "-", "Enter malformed email; click Register guest",
                "200045678913; Test Guest; 0771112223; amaya.example.com", "Rejected: asks for a valid email",
                () -> guests.register("200045678913", "Test Guest", "0771112223", "amaya.example.com").toString(),
                rejected("valid email address"));
        tc("TC-GR-07", "Invalid", "Contact number containing letters is refused", "-",
                "Enter letters in contact number; click Register guest",
                "200045678913; Test Guest; 07ABC12345; t@example.com", "Rejected: contact number format message",
                () -> guests.register("200045678913", "Test Guest", "07ABC12345", "t@example.com").toString(),
                rejected("Contact number must be 9-15 digits"));
        tc("TC-GR-08", "Boundary", "Contact number with 8 digits (one below minimum)", "-", "Register",
                "200045678913; Test Guest; 07712345; t@example.com", "Rejected: contact number format message",
                () -> guests.register("200045678913", "Test Guest", "07712345", "t@example.com").toString(),
                rejected("Contact number must be 9-15 digits"));
        tc("TC-GR-09", "Boundary", "Contact number with exactly 9 digits (minimum)", "-", "Register",
                "200045678914; Nine Digit; 077123456; nine@example.com", "Guest saved",
                () -> "Saved as guest #" + guests.register("200045678914", "Nine Digit", "077123456",
                        "nine@example.com").getGuestId(), a -> a.startsWith("Saved as guest #"));
        tc("TC-GR-10", "Boundary", "NIC/Passport with 5 characters (one below minimum)", "-", "Register",
                "AB123; Short Id; 0771112223; s@example.com", "Rejected: NIC/Passport must be 6-12 letters or digits",
                () -> guests.register("AB123", "Short Id", "0771112223", "s@example.com").toString(),
                rejected("NIC/Passport must be 6-12"));
        tc("TC-GR-11", "Boundary", "NIC/Passport with exactly 6 characters (minimum)", "-", "Register",
                "AB1234; Six Chars; 0771112223; six@example.com", "Guest saved",
                () -> "Saved as guest #" + guests.register("AB1234", "Six Chars", "0771112223", "six@example.com")
                        .getGuestId(), a -> a.startsWith("Saved as guest #"));
        tc("TC-GR-12", "Boundary", "NIC/Passport with 13 characters (one above maximum)", "-", "Register",
                "1234567890123; Long Id; 0771112223; l@example.com", "Rejected: NIC/Passport must be 6-12 letters or digits",
                () -> guests.register("1234567890123", "Long Id", "0771112223", "l@example.com").toString(),
                rejected("NIC/Passport must be 6-12"));
        tc("TC-GR-13", "Invalid", "Name containing digits is refused", "-", "Register",
                "200045678915; John2; 0771112223; j@example.com", "Rejected: name may contain only letters...",
                () -> guests.register("200045678915", "John2", "0771112223", "j@example.com").toString(),
                rejected("Full name may contain only letters"));
        tc("TC-GR-14", "Normal", "Administrator searches guest records by partial name", "TC-GR-01 executed",
                "Guests screen; type search text; click Search", "perera",
                "Nimal Perera and Amaya Perera are listed",
                () -> guests.search("perera").stream().map(Guest::getFullName).sorted()
                        .collect(Collectors.joining(", ")), is("Amaya Perera, Nimal Perera"));
        tc("TC-GR-15", "Normal", "Find a guest by NIC/Passport, ignoring case (used when booking)", "TC-GR-02 executed",
                "Find & Book; enter NIC/Passport; click Find", "p7654321", "John Smith found",
                () -> guests.findByNicPassport("p7654321").map(Guest::getFullName).orElse("Not found"),
                is("John Smith"));

        section("C. Room management (FR-A1 to FR-A5)");
        tc("TC-RM-01", "Normal", "View all room records", "Sample data loaded", "Open Rooms screen", "-",
                "14 rooms listed", () -> rooms.findAllRooms().size() + " rooms listed", is("14 rooms listed"));
        tc("TC-RM-02", "Normal", "Add a new room", "Room 501 does not exist", "Fill form; click Add room",
                "501; Suite; King; Available", "Room 501 added and listed",
                () -> {
                    rooms.addRoom("501", type("SUITE"), BedType.KING, RoomStatus.AVAILABLE);
                    return rooms.findAllRooms().stream().anyMatch(r -> r.getRoomId().equals("501"))
                            ? "Room 501 added and listed" : "Not listed";
                }, is("Room 501 added and listed"));
        tc("TC-RM-03", "Invalid", "Duplicate room ID is refused", "TC-RM-02 executed", "Add room with same ID",
                "501; Deluxe; Queen; Available", "Rejected: room ID already in use",
                () -> rooms.addRoom("501", type("DELUXE"), BedType.QUEEN, RoomStatus.AVAILABLE).getRoomId(),
                rejected("already in use"));
        tc("TC-RM-04", "Invalid", "Room ID is mandatory", "-", "Leave Room ID blank; click Add room",
                "(blank); Suite; King; Available", "Rejected: \"Room ID is required.\"",
                () -> rooms.addRoom(" ", type("SUITE"), BedType.KING, RoomStatus.AVAILABLE).getRoomId(),
                rejected("Room ID is required."));
        tc("TC-RM-05", "Invalid", "Room ID with a space is refused", "-", "Add room", "5 01; Suite; King; Available",
                "Rejected: room ID format message",
                () -> rooms.addRoom("5 01", type("SUITE"), BedType.KING, RoomStatus.AVAILABLE).getRoomId(),
                rejected("Room ID must be 1-10"));
        tc("TC-RM-06", "Invalid", "Room type is mandatory", "-", "Leave Room type empty; click Add room",
                "502; (none); King; Available", "Rejected: \"Please select a room type.\"",
                () -> rooms.addRoom("502", null, BedType.KING, RoomStatus.AVAILABLE).getRoomId(),
                rejected("Please select a room type."));
        tc("TC-RM-07", "Invalid", "Bed type is mandatory", "-", "Leave Bed type empty; click Add room",
                "502; Suite; (none); Available", "Rejected: \"Please select a bed type.\"",
                () -> rooms.addRoom("502", type("SUITE"), null, RoomStatus.AVAILABLE).getRoomId(),
                rejected("Please select a bed type."));
        tc("TC-RM-08", "Normal", "Update a room's type and bed type", "Room 501 exists",
                "Select room 501; change fields; click Save changes", "501 -> Family Suite; Queen",
                "Room 501 is Family Suite / Queen, rate LKR 18000.00",
                () -> {
                    rooms.updateRoom(new Room("501", type("FAMILY_SUITE"), BedType.QUEEN,
                            RoomStatus.AVAILABLE));
                    Room r = rooms.findAllRooms().stream().filter(x -> x.getRoomId().equals("501")).findFirst().orElseThrow();
                    return "Room 501 is " + r.getRoomType() + " / " + r.getBedType() + ", rate LKR " + r.getDailyRate();
                }, is("Room 501 is Family Suite / Queen, rate LKR 18000.00"));
        tc("TC-RM-09", "Normal", "Change a room's availability status", "Room 501 exists",
                "Select room 501; click Under Maintenance", "501 -> Under Maintenance", "Room 501 status is Under Maintenance",
                () -> {
                    rooms.changeStatus("501", RoomStatus.UNDER_MAINTENANCE);
                    return "Room 501 status is " + rooms.findAllRooms().stream().filter(x -> x.getRoomId().equals("501"))
                            .findFirst().orElseThrow().getStatus();
                }, is("Room 501 status is Under Maintenance"));
        tc("TC-RM-10", "Normal", "Filter rooms by type and status together", "Sample data loaded",
                "Choose filter Type=Standard and Status=Under Maintenance", "Standard + Under Maintenance", "Only room 104",
                () -> ids(rooms.filterRooms(rooms.findAllRooms(), type("STANDARD"), RoomStatus.UNDER_MAINTENANCE, null)),
                is("104"));
        tc("TC-RM-11", "Normal", "Filter rooms by bed type", "TC-RM-08 executed (501 is now Queen)",
                "Choose filter Bed=King", "King", "204, 301, 303, 401, 402",
                () -> ids(rooms.filterRooms(rooms.findAllRooms(), null, null, BedType.KING)),
                is("204, 301, 303, 401, 402"));
        tc("TC-RM-12", "Invalid", "Room with upcoming bookings cannot be removed", "Room 101 has bookings #1001 and #1007",
                "Select room 101; click Remove room; confirm", "101", "Rejected: room has 2 current or upcoming reservation(s)",
                () -> { rooms.removeRoom("101"); return "Removed"; }, rejected("has 2 current or upcoming"));
        tc("TC-RM-13", "Boundary", "Room with a stay in progress cannot be removed",
                "Room 102 has booking #1005 (" + d(-3) + " to " + d(1) + ")", "Select room 102; Remove; confirm", "102",
                "Rejected: room has 1 current or upcoming reservation(s)",
                () -> { rooms.removeRoom("102"); return "Removed"; }, rejected("has 1 current or upcoming"));
        tc("TC-RM-14", "Normal", "Room without bookings is removed safely (soft delete)", "Room 501 has no bookings",
                "Select room 501; Remove room; confirm", "501",
                "Room 501 no longer listed; record kept in database as inactive",
                () -> {
                    rooms.removeRoom("501");
                    boolean listed = rooms.findAllRooms().stream().anyMatch(x -> x.getRoomId().equals("501"));
                    boolean active = new RoomDao().findById("501").orElseThrow().isActive();
                    return "Listed: " + listed + "; database record active: " + active;
                }, is("Listed: false; database record active: false"));
        tc("TC-RM-15", "Invalid", "ID of a removed room cannot be reused", "TC-RM-14 executed", "Add room 501 again",
                "501; Suite; King; Available", "Rejected: room ID already in use (including removed rooms)",
                () -> rooms.addRoom("501", type("SUITE"), BedType.KING, RoomStatus.AVAILABLE).getRoomId(),
                rejected("including previously removed rooms"));
        tc("TC-RM-16", "Invalid", "Removing a non-existent room", "-", "Remove room 999", "999",
                "Rejected: \"Room 999 does not exist.\"", () -> { rooms.removeRoom("999"); return "Removed"; },
                rejected("Room 999 does not exist."));

        section("D. Room availability search (FR-G2, BR-03)");
        tc("TC-AV-01", "Normal", "Search Standard rooms; booked and maintenance rooms excluded",
                "#1001 books room 101 " + d(10) + "-" + d(12) + "; room 104 Under Maintenance",
                "Find & Book; Type=Standard; enter dates; Search", "Standard; " + d(10) + " to " + d(12), "102, 103",
                () -> ids(reservations.findAvailableRooms(type("STANDARD"), t(10), t(12))), is("102, 103"));
        tc("TC-AV-02", "Boundary", "Back-to-back stays are not treated as overlaps",
                "#1001 (room 101) starts " + d(10) + "; #1008 (room 103) ends " + d(8), "Search",
                "Standard; " + d(8) + " to " + d(10), "101, 102, 103 (101 and 103 are back-to-back)",
                () -> ids(reservations.findAvailableRooms(type("STANDARD"), t(8), t(10))), is("101, 102, 103"));
        tc("TC-AV-03", "Normal", "Room with status Reserved is never offered", "Room 204 status = Reserved", "Search",
                "Deluxe; " + d(30) + " to " + d(31), "201, 202, 203 (204 excluded)",
                () -> ids(reservations.findAvailableRooms(type("DELUXE"), t(30), t(31))), is("201, 202, 203"));
        tc("TC-AV-04", "Normal", "Cancelled booking does not block its dates",
                "#1006 (room 202, " + d(20) + "-" + d(24) + ") is Cancelled", "Search",
                "Deluxe; " + d(20) + " to " + d(24), "201, 202, 203 (202 included)",
                () -> ids(reservations.findAvailableRooms(type("DELUXE"), t(20), t(24))), is("201, 202, 203"));
        tc("TC-AV-05", "Normal", "Search with no room type returns all free, bookable rooms",
                "#1002 books 201 " + d(5) + "-" + d(11), "Leave Type empty; Search", "Any type; " + d(5) + " to " + d(6),
                "101, 102, 103, 202, 203, 301, 302, 303, 401, 402, 403",
                () -> ids(reservations.findAvailableRooms(null, t(5), t(6))),
                is("101, 102, 103, 202, 203, 301, 302, 303, 401, 402, 403"));
        tc("TC-AV-06", "Normal", "Family Suite search excludes the booked suite", "#1004 books 401 " + d(14) + "-" + d(19),
                "Search", "Family Suite; " + d(15) + " to " + d(16), "402, 403",
                () -> ids(reservations.findAvailableRooms(type("FAMILY_SUITE"), t(15), t(16))), is("402, 403"));
        tc("TC-AV-07", "Boundary", "Search for check-in tomorrow violates the 2-day rule", "-", "Search",
                "Standard; " + d(1) + " to " + d(3), "Rejected: bookings must be made at least 2 days in advance",
                () -> ids(reservations.findAvailableRooms(type("STANDARD"), t(1), t(3))), rejected("at least 2 days in advance"));
        tc("TC-AV-08", "Invalid", "Check-out equal to check-in", "-", "Search", "Standard; " + d(5) + " to " + d(5),
                "Rejected: check-out must be after check-in",
                () -> ids(reservations.findAvailableRooms(type("STANDARD"), t(5), t(5))), rejected("Check-out date must be after"));
        tc("TC-AV-09", "Invalid", "Check-out before check-in", "-", "Search", "Standard; " + d(6) + " to " + d(4),
                "Rejected: check-out must be after check-in",
                () -> ids(reservations.findAvailableRooms(type("STANDARD"), t(6), t(4))), rejected("Check-out date must be after"));
        tc("TC-AV-10", "Invalid", "Dates not selected", "-", "Search without dates", "Standard; (no dates)",
                "Rejected: asks for both dates",
                () -> ids(reservations.findAvailableRooms(type("STANDARD"), null, null)), rejected("Please select both"));

        section("E. Making reservations (FR-G3, BR-02 to BR-05, BR-09)");
        tc("TC-BK-01", "Boundary", "Book exactly 2 days in advance (earliest allowed)", "Guest Amaya Perera registered",
                "Search Suite; select 302; enter NIC; Book room; confirm", "302; " + d(2) + " to " + d(3) + "; 2 guests",
                "Booking confirmed",
                () -> {
                    Reservation r = reservations.book(amaya, "302", 2, t(2), t(3));
                    firstBookingId = r.getBookingId();
                    return "Booked #" + r.getBookingId() + " (room 302, " + r.getNights() + " night(s))";
                }, a -> a.startsWith("Booked #"));
        tc("TC-BK-02", "Boundary", "Book 1 day in advance", "-", "Book", "303; " + d(1) + " to " + d(3),
                "Rejected: at least 2 days in advance", () -> book("303", 1, 3, 2), rejected("at least 2 days in advance"));
        tc("TC-BK-03", "Invalid", "Book for today", "-", "Book", "303; " + d(0) + " to " + d(1),
                "Rejected: at least 2 days in advance", () -> book("303", 0, 1, 2), rejected("at least 2 days in advance"));
        tc("TC-BK-04", "Invalid", "Book with a check-in date in the past", "-", "Book (date typed manually)",
                "303; " + d(-1) + " to " + d(1), "Rejected: at least 2 days in advance",
                () -> book("303", -1, 1, 2), rejected("at least 2 days in advance"));
        tc("TC-BK-05", "Invalid", "Exactly the same dates as an existing booking", "#1002 books 201 " + d(5) + "-" + d(11),
                "Book", "201; " + d(5) + " to " + d(11), "Rejected: room already booked (#1002)",
                () -> book("201", 5, 11, 2), rejected("booking #1002"));
        tc("TC-BK-06", "Invalid", "Partial overlap at the end of an existing booking", "#1002 books 201 " + d(5) + "-" + d(11),
                "Book", "201; " + d(10) + " to " + d(13), "Rejected: room already booked (#1002)",
                () -> book("201", 10, 13, 2), rejected("booking #1002"));
        tc("TC-BK-07", "Invalid", "New stay surrounds an existing booking", "#1002 books 201 " + d(5) + "-" + d(11),
                "Book", "201; " + d(4) + " to " + d(12), "Rejected: room already booked (#1002)",
                () -> book("201", 4, 12, 2), rejected("booking #1002"));
        tc("TC-BK-08", "Boundary", "Check-in on the day the previous guest checks out", "#1002 ends " + d(11),
                "Book", "201; " + d(11) + " to " + d(13), "Booking confirmed", () -> book("201", 11, 13, 2),
                a -> a.startsWith("Booked #"));
        tc("TC-BK-09", "Invalid", "Room whose status is Reserved", "Room 204 status = Reserved", "Book",
                "204; " + d(30) + " to " + d(31), "Rejected: room is currently Reserved",
                () -> book("204", 30, 31, 2), rejected("currently Reserved"));
        tc("TC-BK-10", "Invalid", "Room under maintenance", "Room 104 status = Under Maintenance", "Book",
                "104; " + d(30) + " to " + d(31), "Rejected: room is currently Under Maintenance",
                () -> book("104", 30, 31, 1), rejected("currently Under Maintenance"));
        tc("TC-BK-11", "Boundary", "Number of guests equal to maximum occupancy", "Deluxe max occupancy = 4", "Book",
                "202; " + d(30) + " to " + d(31) + "; 4 guests", "Booking confirmed", () -> book("202", 30, 31, 4),
                a -> a.startsWith("Booked #"));
        tc("TC-BK-12", "Boundary", "Number of guests one above maximum occupancy", "Deluxe max occupancy = 4", "Book",
                "203; " + d(30) + " to " + d(31) + "; 5 guests", "Rejected: room accommodates at most 4 guests",
                () -> book("203", 30, 31, 5), rejected("at most 4 guests"));
        tc("TC-BK-13", "Invalid", "Zero guests", "-", "Book", "203; " + d(30) + " to " + d(31) + "; 0 guests",
                "Rejected: at least 1 guest", () -> book("203", 30, 31, 0), rejected("at least 1"));
        tc("TC-BK-14", "Invalid", "Guest who has not registered", "NIC NEWGUEST1 not registered", "Book",
                "203; " + d(30) + " to " + d(31) + "; guest NEWGUEST1",
                "Rejected: select a registered guest",
                () -> "Booked #" + reservations.book(new Guest(0, "NEWGUEST1", "Not Registered", "0770000000",
                        "n@example.com"), "203", 1, t(30), t(31)).getBookingId(), rejected("registered guest"));
        tc("TC-BK-15", "Normal", "Re-book the dates of a cancelled reservation", "#1006 (room 202) is Cancelled",
                "Book", "202; " + d(20) + " to " + d(24) + "; 2 guests", "Booking confirmed",
                () -> book("202", 20, 24, 2), a -> a.startsWith("Booked #"));
        tc("TC-BK-16", "Normal", "Booking is stored as Confirmed with the LKR 10,000 advance", "TC-BK-01 executed",
                "Reservations; search the new booking ID", "Booking from TC-BK-01", "Status Confirmed; advance 10000.00",
                () -> {
                    Reservation r = find(firstBookingId);
                    return "Status " + r.getStatus() + "; advance " + r.getAdvancePaid();
                }, is("Status Confirmed; advance 10000.00"));
        tc("TC-BK-17", "Invalid", "Room that does not exist", "-", "Book", "999; " + d(30) + " to " + d(31),
                "Rejected: \"Room 999 does not exist.\"", () -> book("999", 30, 31, 1), rejected("Room 999 does not exist."));
        tc("TC-BK-18", "Boundary", "Eight simultaneous bookings of the same room and dates (concurrency)",
                "Room 303 free " + d(50) + "-" + d(52), "8 threads call Book at the same instant",
                "303; " + d(50) + " to " + d(52), "Exactly 1 booking succeeds; 7 are rejected as overlapping",
                () -> {
                    ExecutorService pool = Executors.newFixedThreadPool(8);
                    CountDownLatch go = new CountDownLatch(1);
                    List<Future<Boolean>> results = new ArrayList<>();
                    for (int i = 0; i < 8; i++) {
                        results.add(pool.submit(() -> {
                            go.await();
                            try { reservations.book(amaya, "303", 2, t(50), t(52)); return true; }
                            catch (ValidationException e) { return false; }
                        }));
                    }
                    go.countDown();
                    int wins = 0;
                    for (Future<Boolean> f : results) if (f.get()) wins++;
                    pool.shutdown();
                    return wins + " succeeded, " + (8 - wins) + " rejected";
                }, is("1 succeeded, 7 rejected"));

        section("F. Invoice calculation (BR-07, BR-08, FR-I1)");
        String note = "Book via Find & Book; open invoice";
        tc("TC-IN-01", "Normal", "Standard room, 2 nights, guests within capacity, 10% tax", "Room 102 free", note,
                "102; " + d(60) + " to " + d(62) + "; 2 guests",
                "base 12000.00; extra 0.00; discount 0.00; tax 1200.00; advance 10000.00; payable 3200.00",
                () -> bookAndBill("102", 60, 62, 2),
                is("base 12000.00; extra 0.00; discount 0.00; tax 1200.00; advance 10000.00; payable 3200.00"));
        tc("TC-IN-02", "Boundary", "4 nights (one below discount threshold), guests = capacity", "Room 202 free", note,
                "202; " + d(60) + " to " + d(64) + "; 2 guests",
                "base 36000.00; extra 0.00; discount 0.00; tax 4320.00; advance 10000.00; payable 30320.00",
                () -> bookAndBill("202", 60, 64, 2),
                is("base 36000.00; extra 0.00; discount 0.00; tax 4320.00; advance 10000.00; payable 30320.00"));
        tc("TC-IN-03", "Boundary", "One guest above capacity: extra charge per guest per night", "Room 203 free", note,
                "203; " + d(60) + " to " + d(64) + "; 3 guests (capacity 2)",
                "base 36000.00; extra 6000.00; discount 0.00; tax 5040.00; advance 10000.00; payable 37040.00",
                () -> bookAndBill("203", 60, 64, 3),
                is("base 36000.00; extra 6000.00; discount 0.00; tax 5040.00; advance 10000.00; payable 37040.00"));
        tc("TC-IN-04", "Boundary", "Exactly 5 nights: 12% discount on base charge", "Room 201 free", note,
                "201; " + d(60) + " to " + d(65) + "; 2 guests",
                "base 45000.00; extra 0.00; discount 5400.00; tax 4752.00; advance 10000.00; payable 34352.00",
                () -> bookAndBill("201", 60, 65, 2),
                is("base 45000.00; extra 0.00; discount 5400.00; tax 4752.00; advance 10000.00; payable 34352.00"));
        tc("TC-IN-05", "Normal", "Discount applies to base charge only, not extra-guest charges", "Room 401 free", note,
                "401; " + d(60) + " to " + d(65) + "; 6 guests (capacity 4)",
                "base 90000.00; extra 25000.00; discount 10800.00; tax 15630.00; advance 10000.00; payable 109830.00",
                () -> bookAndBill("401", 60, 65, 6),
                is("base 90000.00; extra 25000.00; discount 10800.00; tax 15630.00; advance 10000.00; payable 109830.00"));
        tc("TC-IN-06", "Normal", "Suite tax rate 15%", "Room 301 free", note, "301; " + d(60) + " to " + d(61) + "; 3 guests",
                "base 14000.00; extra 0.00; discount 0.00; tax 2100.00; advance 10000.00; payable 6100.00",
                () -> bookAndBill("301", 60, 61, 3),
                is("base 14000.00; extra 0.00; discount 0.00; tax 2100.00; advance 10000.00; payable 6100.00"));
        tc("TC-IN-07", "Normal", "Family Suite, 7 nights: discount then 15% tax on the discounted subtotal", "Room 402 free",
                note, "402; " + d(60) + " to " + d(67) + "; 4 guests",
                "base 126000.00; extra 0.00; discount 15120.00; tax 16632.00; advance 10000.00; payable 117512.00",
                () -> bookAndBill("402", 60, 67, 4),
                is("base 126000.00; extra 0.00; discount 15120.00; tax 16632.00; advance 10000.00; payable 117512.00"));
        tc("TC-IN-08", "Boundary", "Advance larger than the bill gives a refund", "Room 103 free", note,
                "103; " + d(60) + " to " + d(61) + "; 1 guest",
                "payable -3400.00 and invoice marked 'Refund due'",
                () -> {
                    Invoice i = reservations.book(amaya, "103", 1, t(60), t(61)).getInvoice();
                    return "payable " + i.getFinalAmount() + "; refund due: " + i.isRefundDue();
                }, is("payable -3400.00; refund due: true"));
        tc("TC-IN-09", "Normal", "Worked example from the analysis (stored seed invoice #1002)", "Sample data loaded",
                "Reservations; select #1002; View invoice", "#1002: Deluxe, 6 nights, 4 guests",
                "base 54000.00; extra 18000.00; discount 6480.00; tax 7862.40; advance 10000.00; payable 63382.40",
                () -> money(find(1002).getInvoice()),
                is("base 54000.00; extra 18000.00; discount 6480.00; tax 7862.40; advance 10000.00; payable 63382.40"));
        tc("TC-IN-10", "Normal", "Every stored invoice equals a fresh recalculation", "All tests above executed",
                "Recalculate each reservation's invoice and compare with the stored one", "All reservations",
                "0 mismatches",
                () -> {
                    InvoiceCalculator calc = new InvoiceCalculator();
                    List<Reservation> all = reservations.findAll();
                    long bad = all.stream().filter(r -> !money(calc.calculate(r)).equals(money(r.getInvoice()))).count();
                    return all.size() + " invoices checked, " + bad + " mismatches";
                }, a -> a.endsWith(" 0 mismatches"));

        section("G. Reservation search (FR-G4, FR-G5, FR-G6)");
        tc("TC-SR-01", "Normal", "Search by existing booking ID", "Sample data loaded",
                "Reservations; enter ID; click Find", "1002", "#1002 Kavindi Silva, room 201",
                () -> reservations.buildSearchIndex().findByBookingId(1002)
                        .map(r -> "#" + r.getBookingId() + " " + r.getGuest().getFullName() + ", room " + r.getRoom().getRoomId())
                        .orElse("Not found"), is("#1002 Kavindi Silva, room 201"));
        tc("TC-SR-02", "Invalid", "Search by a booking ID that does not exist", "-", "Enter ID; click Find", "9999",
                "Not found (empty result)",
                () -> reservations.buildSearchIndex().findByBookingId(9999).map(r -> "#" + r.getBookingId()).orElse("Not found"),
                is("Not found"));
        tc("TC-SR-03", "Normal", "Search by partial guest name (lower case)", "Sample data loaded",
                "Enter name; click Search", "nimal", "#1001, #1006",
                () -> bookingIds(reservations.buildSearchIndex().findByGuestName("nimal")), is("#1001, #1006"));
        tc("TC-SR-04", "Normal", "Search by guest name in upper case", "-", "Enter name; click Search", "SILVA", "#1002",
                () -> bookingIds(reservations.buildSearchIndex().findByGuestName("SILVA")), is("#1002"));
        tc("TC-SR-05", "Invalid", "Guest name with no match", "-", "Enter name; click Search", "Xyz", "No results",
                () -> bookingIds(reservations.buildSearchIndex().findByGuestName("Xyz")), is("No results"));
        tc("TC-SR-06", "Normal", "View reservations by check-in date (one match)", "#1002 checks in " + d(5),
                "Choose check-in date; click View", d(5), "#1002",
                () -> bookingIds(reservations.buildSearchIndex().findByCheckInDate(t(5))), is("#1002"));
        tc("TC-SR-07", "Normal", "View by check-in date with several matches (binary search returns all)",
                "Section F created 8 bookings checking in " + d(60), "Choose date; View", d(60),
                "8 reservations, in booking-ID order",
                () -> {
                    List<Reservation> list = reservations.buildSearchIndex().findByCheckInDate(t(60));
                    boolean ordered = true;
                    for (int i = 1; i < list.size(); i++) ordered &= list.get(i - 1).getBookingId() < list.get(i).getBookingId();
                    return list.size() + " reservations, " + (ordered ? "in booking-ID order" : "NOT ordered");
                }, is("8 reservations, in booking-ID order"));
        tc("TC-SR-08", "Invalid", "Check-in date with no reservations", "-", "Choose date; View", d(99), "No results",
                () -> bookingIds(reservations.buildSearchIndex().findByCheckInDate(t(99))), is("No results"));
        tc("TC-SR-09", "Normal", "All reservations are listed in check-in order", "-", "Click Show all", "-",
                "Check-in dates are in ascending order",
                () -> {
                    List<Reservation> list = reservations.buildSearchIndex().getSortedByCheckIn();
                    boolean asc = true;
                    for (int i = 1; i < list.size(); i++) asc &= !list.get(i).getCheckIn().isBefore(list.get(i - 1).getCheckIn());
                    return list.size() + " reservations; ascending: " + asc;
                }, a -> a.endsWith("ascending: true"));

        section("H. Modifying and cancelling reservations (FR-G7, BR-06)");
        tc("TC-MD-01", "Normal", "Change the number of guests; invoice is recalculated",
                "Booking from TC-BK-01 (Suite 302, 1 night, check-in " + d(2) + ")",
                "Select booking; Modify; set guests; OK", "4 guests (capacity 3)", "4 guests; payable 8400.00",
                () -> {
                    Reservation r = find(firstBookingId);
                    Reservation m = reservations.modify(firstBookingId, r.getCheckIn(), r.getCheckOut(), 4);
                    return m.getNumberOfGuests() + " guests; payable " + m.getInvoice().getFinalAmount();
                }, is("4 guests; payable 8400.00"));
        tc("TC-MD-02", "Invalid", "Extend a stay into another guest's booking",
                "#1001 (101, " + d(10) + "-" + d(12) + "); #1007 (101) starts " + d(12),
                "Select #1001; Modify; change check-out; OK", "#1001 -> " + d(10) + " to " + d(13),
                "Rejected: room already booked (#1007)",
                () -> money(reservations.modify(1001, t(10), t(13), 2).getInvoice()), rejected("booking #1007"));
        tc("TC-MD-03", "Normal", "Move a stay so it overlaps only its own old dates", "#1001 (101, " + d(10) + "-" + d(12) + ")",
                "Select #1001; Modify; change dates; OK", "#1001 -> " + d(9) + " to " + d(11),
                "Accepted; 2 nights; payable 3200.00",
                () -> {
                    Reservation m = reservations.modify(1001, t(9), t(11), 2);
                    return "Accepted; " + m.getNights() + " nights; payable " + m.getInvoice().getFinalAmount();
                }, is("Accepted; 2 nights; payable 3200.00"));
        tc("TC-MD-04", "Invalid", "Modify a booking that checks in today (inside 24 hours)", "#1003 checks in " + d(0),
                "Select #1003; Modify", "#1003", "Rejected: not allowed within 24 hours of check-in",
                () -> money(reservations.modify(1003, t(5), t(7), 2).getInvoice()), rejected("within 24 hours"));
        tc("TC-MD-05", "Invalid", "Move a booking to a date less than 2 days away", "#1004 checks in " + d(14),
                "Select #1004; Modify; new dates; OK", "#1004 -> " + d(1) + " to " + d(3),
                "Rejected: at least 2 days in advance",
                () -> money(reservations.modify(1004, t(1), t(3), 6).getInvoice()), rejected("at least 2 days in advance"));
        tc("TC-MD-06", "Boundary", "Increase guests above maximum occupancy", "#1002 Deluxe (max 4)",
                "Select #1002; Modify; guests = 5; OK", "#1002 -> 5 guests", "Rejected: at most 4 guests",
                () -> money(reservations.modify(1002, t(5), t(11), 5).getInvoice()), rejected("at most 4 guests"));
        tc("TC-CN-01", "Normal", "Cancel an eligible booking; its room becomes available again",
                "#1004 (401, " + d(14) + "-" + d(19) + ") Confirmed", "Select #1004; Cancel reservation; Yes",
                "#1004", "Status Cancelled; Family Suite search " + d(15) + "-" + d(16) + " returns 401, 402, 403",
                () -> {
                    reservations.cancel(1004);
                    return "Status " + find(1004).getStatus() + "; available: "
                            + ids(reservations.findAvailableRooms(type("FAMILY_SUITE"), t(15), t(16)));
                }, is("Status Cancelled; available: 401, 402, 403"));
        tc("TC-CN-02", "Invalid", "Cancel a booking that checks in today (inside 24 hours)", "#1003 checks in " + d(0),
                "Select #1003; Cancel reservation", "#1003", "Rejected: not allowed within 24 hours of check-in",
                () -> { reservations.cancel(1003); return "Cancelled"; }, rejected("within 24 hours"));
        tc("TC-CN-03", "Invalid", "Cancel a stay already in progress", "#1005 checked in " + d(-3),
                "Select #1005; Cancel reservation", "#1005", "Rejected: not allowed within 24 hours of check-in",
                () -> { reservations.cancel(1005); return "Cancelled"; }, rejected("within 24 hours"));
        tc("TC-CN-04", "Invalid", "Cancel a booking that is already cancelled", "#1006 is Cancelled",
                "Select #1006; Cancel reservation", "#1006", "Rejected: already cancelled",
                () -> { reservations.cancel(1006); return "Cancelled"; }, rejected("already cancelled"));
        tc("TC-CN-05", "Invalid", "Modify a cancelled booking", "#1006 is Cancelled", "Select #1006; Modify",
                "#1006", "Rejected: already cancelled",
                () -> money(reservations.modify(1006, t(20), t(22), 2).getInvoice()), rejected("already cancelled"));
        tc("TC-CN-06", "Invalid", "Cancel a booking ID that does not exist", "-", "Cancel #9999", "9999",
                "Rejected: \"Booking #9999 was not found.\"", () -> { reservations.cancel(9999); return "Cancelled"; },
                rejected("Booking #9999 was not found."));

        // ------------------------------------------------------------ output
        List<String> doc = new ArrayList<>();
        doc.add("## Automated system test cases (service layer + MySQL)");
        doc.add("");
        doc.add("Executed: " + started.format(DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm", Locale.ENGLISH))
                + " by `documentation/test-evidence/TestCaseRunner.java` on a freshly loaded sample database. "
                + "T = execution date (" + T.format(DATE) + "). Actual results are written by the program from what each "
                + "call returned; nothing in the Actual or Status columns is typed by hand.");
        doc.add("");
        doc.add("| Section | Passed | Failed |");
        doc.add("|---|---|---|");
        sectionCounts.forEach((name, c) -> doc.add("| " + name + " | " + c[0] + " | " + c[1] + " |"));
        doc.add("| **Total** | **" + passed + "** | **" + failed + "** |");
        doc.addAll(markdown);
        Path out = Path.of("documentation/test-cases/358842-system-test-results.md");
        Files.createDirectories(out.getParent());
        Files.write(out, doc);
        System.out.println("\n" + passed + " passed, " + failed + " failed -> " + out);
    }
}
