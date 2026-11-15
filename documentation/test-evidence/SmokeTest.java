import com.smartstay.model.*; import com.smartstay.service.*; import com.smartstay.exception.*;
import java.time.LocalDate; import java.util.*; import java.util.concurrent.*;
public class SmokeTest {
  static int pass = 0, fail = 0;
  static void ok(String name, boolean cond, Object detail) { if (cond) pass++; else fail++; System.out.println((cond ? "PASS " : "FAIL ") + name + "  -> " + detail); }
  static String rejected(Runnable r) { try { r.run(); return null; } catch (ValidationException e) { return e.getMessage(); } }
  public static void main(String[] a) throws Exception {
    var guests = new GuestService(); var rooms = new RoomService(); var res = new ReservationService();
    LocalDate t = LocalDate.now();
    var guest = guests.register("SMOKE1234", "Smoke Tester", "0770000001", "smoke@example.com");
    ok("register guest", guest.getGuestId() > 0, "id=" + guest.getGuestId());
    String dup = rejected(() -> guests.register("smoke1234", "Other", "0770000002", "o@example.com"));
    ok("duplicate NIC rejected", dup != null, dup);
    ok("guest search 'smoke'", guests.search("smoke").size() == 1, guests.search("smoke").size());

    var deluxe = rooms.findAllRoomTypes().get(1);
    var b = res.book(guest, "203", 4, t.plusDays(30), t.plusDays(36));
    ok("book 6 nights Deluxe 4 guests", b.getInvoice().getFinalAmount().toPlainString().equals("63382.40"), "#" + b.getBookingId() + " payable " + b.getInvoice().getFinalAmount());
    String ov = rejected(() -> res.book(guest, "203", 2, t.plusDays(33), t.plusDays(38)));
    ok("overlap rejected", ov != null, ov);
    var b2 = res.book(guest, "203", 2, t.plusDays(36), t.plusDays(37));
    ok("back-to-back accepted", b2.getBookingId() > 0, "#" + b2.getBookingId());
    ok("availability excludes 203", res.findAvailableRooms(deluxe, t.plusDays(31), t.plusDays(32)).stream().noneMatch(r -> r.getRoomId().equals("203")), "");
    String adv = rejected(() -> res.book(guest, "202", 1, t.plusDays(1), t.plusDays(3)));
    ok("1-day-ahead booking rejected", adv != null, adv);
    String occ = rejected(() -> res.book(guest, "202", 5, t.plusDays(10), t.plusDays(11)));
    ok("over max occupancy rejected", occ != null, occ);
    String st = rejected(() -> res.book(guest, "204", 1, t.plusDays(10), t.plusDays(11)));
    ok("RESERVED-status room rejected", st != null, st);

    var m = res.modify(b.getBookingId(), t.plusDays(30), t.plusDays(34), 2);
    ok("modify to 4 nights 2 guests", m.getInvoice().getFinalAmount().toPlainString().equals("30320.00"), "payable " + m.getInvoice().getFinalAmount());
    var reread = res.buildSearchIndex().findByBookingId(b.getBookingId()).orElseThrow();
    ok("modify persisted (dates+invoice)", reread.getNights() == 4 && reread.getInvoice().getFinalAmount().toPlainString().equals("30320.00"), reread.getCheckOut() + " " + reread.getInvoice().getFinalAmount());
    res.cancel(b2.getBookingId());
    ok("cancel persisted", res.buildSearchIndex().findByBookingId(b2.getBookingId()).orElseThrow().getStatus() == ReservationStatus.CANCELLED, "");
    String again = rejected(() -> res.cancel(b2.getBookingId()));
    ok("cancel twice rejected", again != null, again);
    String h24 = rejected(() -> res.cancel(1003));
    ok("24h rule blocks #1003", h24 != null, h24);
    String nf = rejected(() -> res.cancel(99999));
    ok("unknown booking rejected", nf != null, nf);

    var room = rooms.addRoom("t901", rooms.findAllRoomTypes().get(2), BedType.KING, RoomStatus.AVAILABLE);
    ok("add room (id normalised)", room.getRoomId().equals("T901"), room.getRoomId());
    String dupRoom = rejected(() -> rooms.addRoom("T901", deluxe, BedType.KING, RoomStatus.AVAILABLE));
    ok("duplicate room id rejected", dupRoom != null, dupRoom);
    room.setBedType(BedType.QUEEN); rooms.updateRoom(room); rooms.changeStatus("T901", RoomStatus.UNDER_MAINTENANCE);
    var saved = rooms.findAllRooms().stream().filter(r -> r.getRoomId().equals("T901")).findFirst().orElseThrow();
    ok("update + status persisted", saved.getBedType() == BedType.QUEEN && saved.getStatus() == RoomStatus.UNDER_MAINTENANCE, saved.getBedType() + "/" + saved.getStatus());
    ok("filter maintenance rooms", rooms.filterRooms(rooms.findAllRooms(), null, RoomStatus.UNDER_MAINTENANCE, null).size() == 2, "");
    String rm = rejected(() -> rooms.removeRoom("203"));
    ok("remove room with bookings blocked", rm != null, rm);
    rooms.removeRoom("T901");
    ok("remove free room (soft delete)", rooms.findAllRooms().stream().noneMatch(r -> r.getRoomId().equals("T901")), "");

    // Concurrency: 8 threads try to book room 303 for the same dates at the same moment
    ExecutorService pool = Executors.newFixedThreadPool(8); CountDownLatch go = new CountDownLatch(1); List<Future<Boolean>> fs = new ArrayList<>();
    for (int i = 0; i < 8; i++) fs.add(pool.submit(() -> { go.await(); try { res.book(guest, "303", 2, t.plusDays(50), t.plusDays(52)); return true; } catch (ValidationException e) { return false; } }));
    go.countDown(); int wins = 0; for (var f : fs) if (f.get()) wins++; pool.shutdown();
    ok("concurrent bookings: exactly one wins", wins == 1, wins + " of 8 succeeded");
    System.out.println("\n" + pass + " passed, " + fail + " failed");
  }
}
