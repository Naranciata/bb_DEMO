package com.bbdemo;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/** In-memory OTA/iCal fallback for isolated unit tests; server routes use BookingRepository. */
public final class ExternalReservationService {
    private static final Object LOCK = new Object();
    private static final List<Block> BLOCKS = new ArrayList<>();
    private static final AtomicInteger NEXT_ID = new AtomicInteger(1);
    private static final ConcurrentHashMap<Integer, String> CHECKIN_STATUSES = new ConcurrentHashMap<>();

    private ExternalReservationService() { }

    public record Block(int id, int roomId, LocalDate checkIn, LocalDate checkOut, String source, String externalId) { }

    public static List<Block> blocks() {
        synchronized (LOCK) { return List.copyOf(BLOCKS); }
    }

    static Object lock() { return LOCK; }

    static void clearForTests() { synchronized (LOCK) { BLOCKS.clear(); NEXT_ID.set(1); CHECKIN_STATUSES.clear(); } }

    public static String checkinStatus(int blockId) {
        return CHECKIN_STATUSES.getOrDefault(blockId, "NOT_CHECKED_IN");
    }

    public static void updateCheckinStatus(int blockId, String status) {
        CHECKIN_STATUSES.put(blockId, CheckinService.normalizeStatus(status));
    }

    public static void forgetCheckinStatus(int blockId) { CHECKIN_STATUSES.remove(blockId); }

    static String normalizeSource(String source) {
        String normalized = source == null ? "" : source.trim().toUpperCase(Locale.ROOT);
        if ("ICAL".equals(normalized) || "AIRBNB.COM".equals(normalized)) normalized = "AIRBNB";
        if ("BOOKING.COM".equals(normalized)) normalized = "BOOKING";
        if (!List.of("BOOKING", "AIRBNB", "OUT_OF_ORDER").contains(normalized))
            throw new ValidationException("La sorgente deve essere BOOKING o AIRBNB.");
        return normalized;
    }

    static String linkedExternalReference(String bookingCode, String externalReference) {
        return "B:" + bookingCode + "|" + (externalReference == null ? "" : externalReference.trim());
    }

    static String linkedBookingCode(String externalReference) {
        if (externalReference == null || !externalReference.startsWith("B:")) return null;
        int separator = externalReference.indexOf('|');
        return separator < 0 ? externalReference.substring(2) : externalReference.substring(2, separator);
    }

    static String displayExternalReference(String externalReference) {
        if (externalReference == null || !externalReference.startsWith("B:")) return externalReference;
        int separator = externalReference.indexOf('|');
        return separator < 0 ? "" : externalReference.substring(separator + 1);
    }

    public static Block importBlock(int roomId, LocalDate checkIn, LocalDate checkOut, String source,
                                    String externalId, List<Booking> bookings) {
        if (roomId < 1 || checkIn == null || checkOut == null || !checkOut.isAfter(checkIn))
            throw new ValidationException("Camera e intervallo date non validi.");
        String normalizedSource = normalizeSource(source);
        synchronized (LOCK) {
            if (bookings != null && !bookings.isEmpty()) {
                BLOCKS.removeIf(block -> {
                    String linkedCode = linkedBookingCode(block.externalId());
                    return linkedCode != null && bookings.stream().anyMatch(booking ->
                        linkedCode.equals(booking.bookingCode()) && "CANCELLED".equalsIgnoreCase(booking.status()));
                });
            }
            boolean bookingConflict = bookings != null && bookings.stream().anyMatch(b -> b.roomId() == roomId
                && !"CANCELLED".equalsIgnoreCase(b.status())
                && overlaps(checkIn, checkOut, b.checkInDate(), b.checkOutDate()));
            boolean blockConflict = BLOCKS.stream().anyMatch(b -> b.roomId() == roomId
                && overlaps(checkIn, checkOut, b.checkIn(), b.checkOut()));
            if (bookingConflict || blockConflict)
                throw new BookingConflictException("Le date si sovrappongono a una prenotazione o a un blocco esistente.");
            Block block = new Block(NEXT_ID.getAndIncrement(), roomId, checkIn, checkOut, normalizedSource,
                externalId == null || externalId.isBlank() ? null : externalId.trim());
            BLOCKS.add(block);
            return block;
        }
    }

    public static boolean deleteBlock(int id) {
        synchronized (LOCK) { return BLOCKS.removeIf(block -> block.id() == id); }
    }

    static void deleteBlocksForBookingCode(String bookingCode) {
        if (bookingCode == null || bookingCode.isBlank()) return;
        synchronized (LOCK) {
            BLOCKS.removeIf(block -> {
                boolean linked = bookingCode.equals(linkedBookingCode(block.externalId()));
                if (linked) CHECKIN_STATUSES.remove(block.id());
                return linked;
            });
        }
    }

    public static boolean overlaps(int roomId, LocalDate checkIn, LocalDate checkOut) {
        synchronized (LOCK) {
            return BLOCKS.stream().anyMatch(b -> b.roomId() == roomId
                && overlaps(checkIn, checkOut, b.checkIn(), b.checkOut()));
        }
    }

    private static boolean overlaps(LocalDate in1, LocalDate out1, LocalDate in2, LocalDate out2) {
        return in1 != null && out1 != null && in2 != null && out2 != null
            && in1.isBefore(out2) && out1.isAfter(in2);
    }
}
