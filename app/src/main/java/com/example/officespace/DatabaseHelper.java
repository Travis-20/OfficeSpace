package com.example.officespace;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;

public class DatabaseHelper extends SQLiteOpenHelper {

    private static final String DATABASE_NAME = "officespace.db";
    private static final int DATABASE_VERSION = 1;

    public static final String TABLE_BOOKINGS = "bookings";

    public DatabaseHelper(Context context) {

        super(
                context.getApplicationContext(),
                DATABASE_NAME,
                null,
                DATABASE_VERSION
        );
    }

    // ==================================================
    // CREATE DATABASE TABLE
    // ==================================================

    @Override
    public void onCreate(SQLiteDatabase db) {

        String createTable =
                "CREATE TABLE " + TABLE_BOOKINGS + " (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                        "room TEXT NOT NULL, " +
                        "booking_date TEXT NOT NULL, " +
                        "start_time INTEGER NOT NULL, " +
                        "end_time INTEGER NOT NULL, " +
                        "purpose TEXT NOT NULL, " +
                        "status TEXT NOT NULL, " +
                        "owner TEXT NOT NULL, " +
                        "CHECK(start_time >= 0), " +
                        "CHECK(end_time <= 1440), " +
                        "CHECK(start_time < end_time), " +
                        "CHECK(status IN (" +
                        "'Pending', " +
                        "'Confirmed', " +
                        "'Cancellation pending', " +
                        "'Cancelled', " +
                        "'Rejected')))";

        db.execSQL(createTable);

        // Improve room availability queries.
        db.execSQL(
                "CREATE INDEX idx_room_availability " +
                        "ON bookings " +
                        "(room, booking_date, start_time, end_time, status)"
        );

        // Prevent overlapping confirmed reservations on insert.
        db.execSQL(
                "CREATE TRIGGER prevent_overlap_insert " +
                        "BEFORE INSERT ON bookings " +
                        "WHEN NEW.status IN " +
                        "('Confirmed', 'Cancellation pending') " +
                        "BEGIN " +
                        "SELECT RAISE(ABORT, 'Booking conflict') " +
                        "WHERE EXISTS (" +
                        "SELECT 1 FROM bookings " +
                        "WHERE room = NEW.room " +
                        "AND booking_date = NEW.booking_date " +
                        "AND status IN " +
                        "('Confirmed', 'Cancellation pending') " +
                        "AND start_time < NEW.end_time " +
                        "AND end_time > NEW.start_time" +
                        "); END"
        );

        // Prevent overlapping reservations on update.
        db.execSQL(
                "CREATE TRIGGER prevent_overlap_update " +
                        "BEFORE UPDATE ON bookings " +
                        "WHEN NEW.status IN " +
                        "('Confirmed', 'Cancellation pending') " +
                        "BEGIN " +
                        "SELECT RAISE(ABORT, 'Booking conflict') " +
                        "WHERE EXISTS (" +
                        "SELECT 1 FROM bookings " +
                        "WHERE id != OLD.id " +
                        "AND room = NEW.room " +
                        "AND booking_date = NEW.booking_date " +
                        "AND status IN " +
                        "('Confirmed', 'Cancellation pending') " +
                        "AND start_time < NEW.end_time " +
                        "AND end_time > NEW.start_time" +
                        "); END"
        );
    }

    @Override
    public void onUpgrade(
            SQLiteDatabase db,
            int oldVersion,
            int newVersion) {

        // Future database versions require explicit migrations.
        throw new IllegalStateException(
                "Database migration is not implemented."
        );
    }

    // ==================================================
    // CREATE - INSERT BOOKING
    // ==================================================

    public long insertBooking(
            String room,
            String date,
            int startTime,
            int endTime,
            String purpose,
            String status,
            String owner) {

        SQLiteDatabase db = getWritableDatabase();

        ContentValues values = new ContentValues();

        values.put("room", room);
        values.put("booking_date", date);
        values.put("start_time", startTime);
        values.put("end_time", endTime);
        values.put("purpose", purpose);
        values.put("status", status);
        values.put("owner", owner);

        return db.insertOrThrow(
                TABLE_BOOKINGS,
                null,
                values
        );
    }

    // ==================================================
    // READ - RETRIEVE ALL BOOKINGS
    // ==================================================

    public ArrayList<BookingRecord> getAllBookings() {

        return readBookings(null, null);
    }

    // READ - RETRIEVE BOOKINGS FOR A PARTICULAR USER

    public ArrayList<BookingRecord> getUserBookings(
            String username) {

        return readBookings(
                "owner = ?",
                new String[]{username}
        );
    }

    private ArrayList<BookingRecord> readBookings(
            String selection,
            String[] selectionArgs) {

        ArrayList<BookingRecord> bookings =
                new ArrayList<>();

        SQLiteDatabase db = getReadableDatabase();

        try (Cursor cursor = db.query(
                TABLE_BOOKINGS,
                null,
                selection,
                selectionArgs,
                null,
                null,
                "booking_date ASC, start_time ASC, id ASC"
        )) {

            while (cursor.moveToNext()) {

                BookingRecord booking = new BookingRecord(
                        cursor.getLong(
                                cursor.getColumnIndexOrThrow("id")),

                        cursor.getString(
                                cursor.getColumnIndexOrThrow("room")),

                        cursor.getString(
                                cursor.getColumnIndexOrThrow("booking_date")),

                        cursor.getInt(
                                cursor.getColumnIndexOrThrow("start_time")),

                        cursor.getInt(
                                cursor.getColumnIndexOrThrow("end_time")),

                        cursor.getString(
                                cursor.getColumnIndexOrThrow("purpose")),

                        cursor.getString(
                                cursor.getColumnIndexOrThrow("status")),

                        cursor.getString(
                                cursor.getColumnIndexOrThrow("owner"))
                );

                bookings.add(booking);
            }
        }

        return bookings;
    }

    // ==================================================
    // UPDATE - CHANGE BOOKING STATUS
    // ==================================================

    public boolean updateBookingStatus(
            long id,
            String expectedStatus,
            String newStatus) {

        SQLiteDatabase db = getWritableDatabase();

        ContentValues values = new ContentValues();

        values.put("status", newStatus);

        int rowsUpdated = db.update(
                TABLE_BOOKINGS,
                values,
                "id = ? AND status = ?",
                new String[]{
                        String.valueOf(id),
                        expectedStatus
                }
        );

        return rowsUpdated == 1;
    }

    // ==================================================
    // DELETE - REMOVE INACTIVE BOOKING
    // ==================================================

    public boolean deleteBooking(long id) {

        SQLiteDatabase db = getWritableDatabase();

        int rowsDeleted = db.delete(
                TABLE_BOOKINGS,
                "id = ? AND status IN ('Cancelled', 'Rejected')",
                new String[]{String.valueOf(id)}
        );

        return rowsDeleted == 1;
    }

    // ==================================================
    // CHECK ROOM AVAILABILITY
    // ==================================================

    public boolean isRoomAvailable(
            String room,
            String date,
            int startTime,
            int endTime) {

        if (startTime < 0
                || endTime > 1440
                || startTime >= endTime) {

            return false;
        }

        SQLiteDatabase db = getReadableDatabase();

        String query =
                "SELECT COUNT(*) FROM bookings " +
                        "WHERE room = ? " +
                        "AND booking_date = ? " +
                        "AND status IN " +
                        "('Confirmed', 'Cancellation pending') " +
                        "AND start_time < ? " +
                        "AND end_time > ?";

        String[] arguments = {
                room,
                date,
                String.valueOf(endTime),
                String.valueOf(startTime)
        };

        try (Cursor cursor =
                     db.rawQuery(query, arguments)) {

            if (cursor.moveToFirst()) {

                return cursor.getInt(0) == 0;
            }
        }

        return false;
    }

    // ==================================================
    // BOOKING DATA MODEL
    // ==================================================

    public static class BookingRecord {

        public final long id;

        public final String room;
        public final String date;
        public final int startTime;
        public final int endTime;
        public final String purpose;
        public final String status;
        public final String owner;

        public BookingRecord(
                long id,
                String room,
                String date,
                int startTime,
                int endTime,
                String purpose,
                String status,
                String owner) {

            this.id = id;
            this.room = room;
            this.date = date;
            this.startTime = startTime;
            this.endTime = endTime;
            this.purpose = purpose;
            this.status = status;
            this.owner = owner;
        }
    }
}