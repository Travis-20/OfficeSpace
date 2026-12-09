package com.example.officespace;

import androidx.activity.ComponentActivity;
import androidx.activity.OnBackPressedCallback;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;

import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;

import org.json.JSONArray;
import org.json.JSONObject;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Locale;

public class MainActivity extends ComponentActivity {

    private static final int BLUE = Color.rgb(21, 86, 134);
    private static final int INK = Color.rgb(20, 39, 54);
    private static final int MUTED = Color.rgb(75, 92, 107);
    private static final int BG = Color.rgb(243, 246, 250);
    private static final int LINE = Color.rgb(204, 215, 225);
    private static final int WHITE = Color.WHITE;
    private static final int PALE = Color.rgb(230, 240, 248);
    private static final int RED = Color.rgb(155, 40, 50);
    private static final int GREEN = Color.rgb(28, 99, 68);
    private static final int AMBER = Color.rgb(123, 78, 12);

    private static final String[] ROOMS = {
            "Meeting Room 1",
            "Meeting Room 2",
            "Meeting Room 3",
            "Meeting Room 4",
            "Meeting Room 5",
            "Seminar Room 1",
            "Seminar Room 2"
    };

    private final DateTimeFormatter dateFormat =
            DateTimeFormatter.ofPattern(
                    "dd MMM yyyy", Locale.ENGLISH);

    private LinearLayout root, content;

    private DatabaseHelper databaseHelper;

    public static class SessionState extends ViewModel {

        private String role = "";
        private String username = "";
    }

    private SessionState session;

    private String screen = "login";
    private String day = LocalDate.now().toString();
    private String searchDay = day;
    private String room = "";
    private String purpose = "";

    private int start = 540;
    private int end = 600;
    private int searchStart = 540;
    private int searchEnd = 600;

    private boolean searched = true;

    private final ArrayList<Booking> bookings =
            new ArrayList<>();

    private static class Booking {

        long id;

        String room;
        String day;
        String purpose;
        String status;
        String owner;

        int start;
        int end;

        Booking(
                String r,
                String d,
                int s,
                int e,
                String p,
                String st,
                String owner) {

            room = r;
            day = d;
            start = s;
            end = e;
            purpose = p;
            status = st;
            this.owner = owner;
        }
    }

    // ==================================================
    // ACTIVITY LIFECYCLE
    // ==================================================

    private final OnBackPressedCallback backCallback =
            new OnBackPressedCallback(false) {

                @Override
                public void handleOnBackPressed() {

                    if (screen.equals("manager_create")
                            || screen.equals("manager_manage")
                            || screen.equals("manager_requests")) {

                        go("manager_dashboard");

                    } else if (screen.equals("request")
                            || screen.equals("bookings")) {

                        go("rooms");

                    } else {

                        logout();
                    }
                }
            };

    @Override
    public void onCreate(Bundle saved) {

        setTheme(
                android.R.style.Theme_Material_Light_NoActionBar);

        super.onCreate(saved);

        session = new ViewModelProvider(this)
                .get(SessionState.class);

        databaseHelper = new DatabaseHelper(this);

        getOnBackPressedDispatcher()
                .addCallback(this, backCallback);

        getWindow().setStatusBarColor(WHITE);
        getWindow().setNavigationBarColor(WHITE);

        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
                        | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        );

        if (saved != null && !session.role.isEmpty()) {

            screen = saved.getString("screen", "login");
            day = saved.getString(
                    "day", LocalDate.now().toString());

            room = saved.getString("room", "");
            purpose = saved.getString("purpose", "");

            start = saved.getInt("start", 540);
            end = saved.getInt("end", 600);

            searched = saved.getBoolean("searched", true);

            searchDay = saved.getString("searchDay", day);
            searchStart = saved.getInt("searchStart", 540);
            searchEnd = saved.getInt("searchEnd", 600);
        }

        if (!loadBookings()) {

            screen = "login";

            render();

            new AlertDialog.Builder(this)
                    .setTitle("Database error")
                    .setMessage(
                            "Unable to load local reservations.")
                    .setCancelable(false)
                    .setPositiveButton(
                            "Close", (d, w) -> finish())
                    .show();

            return;
        }

        render();
    }

    @Override
    protected void onSaveInstanceState(Bundle b) {

        super.onSaveInstanceState(b);

        b.putString("screen", screen);
        b.putString("day", day);
        b.putString("room", room);
        b.putString("purpose", purpose);

        b.putInt("start", start);
        b.putInt("end", end);

        b.putBoolean("searched", searched);

        b.putString("searchDay", searchDay);
        b.putInt("searchStart", searchStart);
        b.putInt("searchEnd", searchEnd);
    }

    @Override
    protected void onDestroy() {

        if (databaseHelper != null) {

            databaseHelper.close();
        }

        super.onDestroy();
    }

    // ==================================================
    // SQLITE DATABASE OPERATIONS
    // ==================================================

    private boolean loadBookings() {

        try {

            ArrayList<Booking> loaded = new ArrayList<>();

            for (DatabaseHelper.BookingRecord record
                    : databaseHelper.getAllBookings()) {

                Booking booking = new Booking(
                        record.room,
                        record.date,
                        record.startTime,
                        record.endTime,
                        record.purpose,
                        record.status,
                        record.owner
                );

                booking.id = record.id;

                loaded.add(booking);
            }

            bookings.clear();
            bookings.addAll(loaded);

            return true;

        } catch (Exception e) {

            return false;
        }
    }

    // CREATE
    private boolean saveBooking(Booking b) {

        boolean allowed =
                (isManager() && "Confirmed".equals(b.status))
                        || (isEmployee()
                        && "Pending".equals(b.status)
                        && session.username.equals(b.owner));

        if (!allowed) {

            message(
                    "Access denied",
                    "You cannot create this reservation.");

            return false;
        }

        if (!available(
                b.room, b.day, b.start, b.end)) {

            message(
                    "Booking conflict",
                    "The selected room is unavailable.");

            return false;
        }

        try {

            b.id = databaseHelper.insertBooking(
                    b.room,
                    b.day,
                    b.start,
                    b.end,
                    b.purpose,
                    b.status,
                    b.owner
            );

            bookings.add(b);

            return true;

        } catch (Exception e) {

            loadBookings();

            message(
                    "Booking failed",
                    "Unable to save the booking. "
                            + "Check room availability.");

            return false;
        }
    }

    // UPDATE
    private boolean saveStatus(
            Booking b, String newStatus) {

        if (!bookings.contains(b)) {

            return false;
        }

        boolean allowed = false;

        if (isEmployee()) {

            allowed =
                    session.username.equals(b.owner)
                            && "Confirmed".equals(b.status)
                            && "Cancellation pending".equals(
                            newStatus);

        } else if (isManager()) {

            if ("Pending".equals(b.status)) {

                allowed =
                        "Confirmed".equals(newStatus)
                                || "Rejected".equals(newStatus);

            } else if ("Confirmed".equals(b.status)) {

                allowed = "Cancelled".equals(newStatus);

            } else if (
                    "Cancellation pending".equals(b.status)) {

                allowed =
                        "Confirmed".equals(newStatus)
                                || "Cancelled".equals(newStatus);
            }
        }

        if (!allowed) {

            message(
                    "Access denied",
                    "This booking status cannot be changed.");

            return false;
        }

        try {

            boolean updated =
                    databaseHelper.updateBookingStatus(
                            b.id,
                            b.status,
                            newStatus
                    );

            if (!updated) {

                loadBookings();

                render();

                message(
                        "Update failed",
                        "The booking could not be updated.");

                return false;
            }

            b.status = newStatus;

            return true;

        } catch (Exception e) {

            loadBookings();

            render();

            message(
                    "Update failed",
                    "Unable to save the change. "
                            + "Check room availability.");

            return false;
        }
    }

    // DELETE
    private void deleteBooking(Booking b) {

        if (!isManager()
                || !screen.equals("manager_manage")
                || !bookings.contains(b)
                || !("Cancelled".equals(b.status)
                || "Rejected".equals(b.status))) {

            return;
        }

        new AlertDialog.Builder(this)

                .setTitle("Delete booking record?")

                .setMessage(
                        b.room + "\n"
                                + pretty(b.day) + "\n"
                                + interval(b.start, b.end)
                                + "\n\nThis inactive booking record "
                                + "will be permanently deleted."
                )

                .setNegativeButton("Keep record", null)

                .setPositiveButton("Delete", (d, w) -> {

                    if (!isManager()
                            || !screen.equals("manager_manage")
                            || !bookings.contains(b)
                            || !("Cancelled".equals(b.status)
                            || "Rejected".equals(b.status))) {

                        return;
                    }

                    try {

                        boolean deleted =
                                databaseHelper.deleteBooking(b.id);

                        if (deleted) {

                            bookings.remove(b);

                            render();

                            message(
                                    "Record deleted",
                                    "The booking record has been "
                                            + "permanently deleted.");

                        } else {

                            message(
                                    "Delete failed",
                                    "Unable to delete this record.");
                        }

                    } catch (Exception e) {

                        message(
                                "Database error",
                                "Unable to delete the booking.");
                    }
                })

                .show();
    }

    // ==================================================
    // REUSABLE USER INTERFACE COMPONENTS
    // ==================================================

    private int dp(float n) {

        return Math.round(
                n * getResources()
                        .getDisplayMetrics().density);
    }

    private GradientDrawable shape(
            int fill, int stroke, int radius) {

        GradientDrawable g = new GradientDrawable();

        g.setColor(fill);
        g.setCornerRadius(dp(radius));

        if (stroke != 0) {

            g.setStroke(dp(1), stroke);
        }

        return g;
    }

    private LinearLayout vertical() {

        LinearLayout l = new LinearLayout(this);

        l.setOrientation(LinearLayout.VERTICAL);

        return l;
    }

    private LinearLayout horizontal() {

        LinearLayout l = new LinearLayout(this);

        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);

        return l;
    }

    private void add(
            LinearLayout p, View v, int bottom) {

        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(-1, -2);

        lp.bottomMargin = dp(bottom);

        p.addView(v, lp);
    }

    private void weighted(
            LinearLayout p, View v, int right) {

        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(0, -2, 1);

        lp.rightMargin = dp(right);

        p.addView(v, lp);
    }

    private TextView text(
            String s, int size, int color, boolean bold) {

        TextView t = new TextView(this);

        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setLineSpacing(dp(3), 1);

        if (bold) {

            t.setTypeface(
                    Typeface.DEFAULT, Typeface.BOLD);
        }

        return t;
    }

    private void heading(LinearLayout p, String s) {

        add(p, text(s, 20, INK, true), 10);
    }

    private void label(LinearLayout p, String s) {

        add(p, text(s, 14, INK, true), 5);
    }

    private Button button(
            String s, int style, Runnable action) {

        Button b = new Button(this);

        b.setText(s);
        b.setTextSize(15);
        b.setAllCaps(false);

        b.setTypeface(
                Typeface.DEFAULT, Typeface.BOLD);

        b.setMinHeight(dp(50));
        b.setMinimumHeight(dp(50));

        b.setPadding(dp(12), dp(8), dp(12), dp(8));

        b.setGravity(Gravity.CENTER);

        b.setTextColor(
                style == 0 ? WHITE
                        : style == 2 ? RED : BLUE);

        b.setBackground(
                new android.graphics.drawable.RippleDrawable(
                        ColorStateList.valueOf(0x22000000),
                        shape(
                                style == 0 ? BLUE : WHITE,
                                style == 0 ? 0
                                        : style == 2 ? RED : BLUE,
                                12
                        ),
                        null
                )
        );

        b.setOnClickListener(v -> action.run());

        return b;
    }

    private EditText field(String hint, int type) {

        EditText e = new EditText(this);

        e.setHint(hint);
        e.setHintTextColor(MUTED);
        e.setTextColor(INK);
        e.setTextSize(16);
        e.setInputType(type);

        e.setPadding(dp(14), dp(12), dp(14), dp(12));

        e.setMinHeight(dp(52));

        e.setBackground(shape(WHITE, LINE, 12));

        return e;
    }

    private LinearLayout card() {

        LinearLayout l = vertical();

        l.setPadding(dp(15), dp(14), dp(15), dp(14));

        l.setBackground(shape(WHITE, LINE, 14));

        return l;
    }

    private void note(LinearLayout p, String s) {

        TextView t = text(s, 14, INK, false);

        t.setPadding(dp(14), dp(12), dp(14), dp(12));

        t.setBackground(shape(PALE, 0, 12));

        add(p, t, 16);
    }

    private void status(LinearLayout p, String s) {

        int color =
                s.equals("Confirmed") || s.equals("Available")
                        ? GREEN
                        : s.equals("Cancelled") || s.equals("Rejected")
                        ? RED : AMBER;

        TextView t = text(s, 14, color, true);

        t.setPadding(dp(10), dp(5), dp(10), dp(5));

        t.setBackground(shape(
                color == GREEN ? 0xffe2f3ea
                        : color == RED ? 0xfffce9eb : 0xfffff0d5,
                0,
                10
        ));

        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(-2, -2);

        lp.bottomMargin = dp(8);

        p.addView(t, lp);
    }

    private void hideKeyboard() {

        View v = getCurrentFocus();

        if (v != null) {

            InputMethodManager manager =
                    (InputMethodManager)
                            getSystemService(
                                    Context.INPUT_METHOD_SERVICE);

            if (manager != null) {

                manager.hideSoftInputFromWindow(
                        v.getWindowToken(), 0);
            }

            v.clearFocus();
        }
    }

    private void watchPurpose(EditText input) {

        input.setText(purpose);

        input.addTextChangedListener(new TextWatcher() {

            @Override
            public void beforeTextChanged(
                    CharSequence s,
                    int st,
                    int count,
                    int after) {
            }

            @Override
            public void onTextChanged(
                    CharSequence s,
                    int st,
                    int before,
                    int count) {

                purpose = s.toString();
            }

            @Override
            public void afterTextChanged(Editable e) {
            }
        });
    }

    // ==================================================
    // ROLE-BASED NAVIGATION
    // ==================================================

    private boolean isManager() {

        return "manager".equals(session.role);
    }

    private boolean isEmployee() {

        return "employee".equals(session.role);
    }

    private void go(String s) {

        hideKeyboard();

        screen = s;

        render();
    }

    private void logout() {

        session.role = "";
        session.username = "";

        purpose = "";
        room = "";

        day = LocalDate.now().toString();
        searchDay = day;

        start = searchStart = 540;
        end = searchEnd = 600;

        searched = true;

        go("login");
    }

    private void message(String title, String detail) {

        new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(detail)
                .setPositiveButton("OK", null)
                .show();
    }

    private void shell(
            String title,
            String subtitle,
            boolean back,
            boolean nav) {

        root = vertical();

        root.setBackgroundColor(BG);
        root.setFocusableInTouchMode(true);

        if (Build.VERSION.SDK_INT >= 30) {

            getWindow().setDecorFitsSystemWindows(false);

            root.setOnApplyWindowInsetsListener(
                    (v, insets) -> {

                        android.graphics.Insets i =
                                insets.getInsets(
                                        WindowInsets.Type.systemBars()
                                                | WindowInsets.Type.displayCutout()
                                                | WindowInsets.Type.ime()
                                );

                        v.setPadding(
                                i.left,
                                i.top,
                                i.right,
                                i.bottom
                        );

                        return insets;
                    });
        }

        LinearLayout header = vertical();

        header.setBackgroundColor(WHITE);

        header.setPadding(dp(20), dp(8), dp(20), dp(12));

        LinearLayout top = horizontal();

        TextView brand = text(
                back ? "‹ Back" : "OfficeSpace",
                15,
                BLUE,
                true
        );

        if (back) {

            brand.setMinHeight(dp(48));
            brand.setGravity(Gravity.CENTER_VERTICAL);

            brand.setOnClickListener(v -> {

                if (isManager()) {

                    go("manager_dashboard");

                } else {

                    go("rooms");
                }
            });

            brand.setContentDescription(
                    isManager()
                            ? "Back to Manager dashboard"
                            : "Back to available rooms"
            );
        }

        weighted(top, brand, 8);

        if (!screen.equals("login") && !back) {

            Button out = button("Log out", 1, this::logout);

            top.addView(
                    out,
                    new LinearLayout.LayoutParams(-2, -2)
            );
        }

        add(header, top, 4);
        add(header, text(title, 26, INK, true), 3);
        add(header, text(subtitle, 14, MUTED, false), 0);

        root.addView(header);

        ScrollView scroll = new ScrollView(this);

        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);

        root.addView(
                scroll,
                new LinearLayout.LayoutParams(-1, 0, 1)
        );

        LinearLayout outer = vertical();

        outer.setGravity(
                Gravity.TOP | Gravity.CENTER_HORIZONTAL);

        scroll.addView(
                outer,
                new ScrollView.LayoutParams(-1, -2)
        );

        content = vertical();

        content.setPadding(
                dp(20), dp(20), dp(20), dp(24));

        outer.addView(
                content,
                new LinearLayout.LayoutParams(-1, -2)
        );

        outer.addOnLayoutChangeListener(
                (v, l, t, r, b, ol, ot, or, ob) -> {

                    int width = Math.min(r - l, dp(720));

                    if (width > 0
                            && content.getParent() == outer
                            && content.getLayoutParams().width
                            != width) {

                        content.getLayoutParams().width = width;

                        content.requestLayout();
                    }
                });

        if (nav && isEmployee()) {

            LinearLayout bottom = horizontal();

            bottom.setPadding(
                    dp(12), dp(8), dp(12), dp(8));

            bottom.setBackgroundColor(WHITE);

            weighted(
                    bottom,
                    button(
                            "Rooms",
                            screen.equals("rooms") ? 0 : 1,
                            () -> go("rooms")
                    ),
                    8
            );

            weighted(
                    bottom,
                    button(
                            "My bookings",
                            screen.equals("bookings") ? 0 : 1,
                            () -> go("bookings")
                    ),
                    0
            );

            root.addView(bottom);
        }

        setContentView(root);

        root.requestFocus();
        root.requestApplyInsets();
    }

    private void render() {

        boolean employeeScreen =
                screen.equals("rooms")
                        || screen.equals("request")
                        || screen.equals("bookings");

        boolean managerScreen =
                screen.equals("manager_dashboard")
                        || screen.equals("manager_create")
                        || screen.equals("manager_manage")
                        || screen.equals("manager_requests");

        // Prevent access to screens outside the assigned role.
        if (!screen.equals("login")
                && !(isEmployee() && employeeScreen)
                && !(isManager() && managerScreen)) {

            screen = "login";
        }

        backCallback.setEnabled(!screen.equals("login"));

        switch (screen) {

            case "rooms":
                showRooms();
                break;

            case "request":
                showRequest();
                break;

            case "bookings":
                showBookings();
                break;

            case "manager_dashboard":
                showManagerDashboard();
                break;

            case "manager_create":
                showManagerCreate();
                break;

            case "manager_manage":
                showManagerManage();
                break;

            case "manager_requests":
                showManagerRequests();
                break;

            default:
                showLogin();
        }
    }

    // ==================================================
    // LOGIN AND REST API AUTHENTICATION
    // ==================================================

    private void showLogin() {

        shell(
                "OfficeSpace",
                "Shared office space booking",
                false,
                false
        );

        ImageView emblem = new ImageView(this);

        emblem.setImageResource(R.drawable.ic_officespace);

        emblem.setScaleType(ImageView.ScaleType.FIT_CENTER);

        emblem.setContentDescription("OfficeSpace logo");

        LinearLayout.LayoutParams logoParams =
                new LinearLayout.LayoutParams(dp(88), dp(88));

        logoParams.gravity = Gravity.CENTER_HORIZONTAL;
        logoParams.bottomMargin = dp(18);

        content.addView(emblem, logoParams);

        TextView welcome = text(
                "Welcome back", 25, INK, true);

        welcome.setGravity(Gravity.CENTER);

        add(content, welcome, 5);

        TextView intro = text(
                "Sign in using your assigned account.",
                15, MUTED, false);

        intro.setGravity(Gravity.CENTER);

        add(content, intro, 24);

        label(content, "Username");

        EditText user = field(
                "Enter username",
                InputType.TYPE_CLASS_TEXT
        );

        user.setSingleLine(true);
        user.setTypeface(Typeface.DEFAULT);

        add(content, user, 16);

        label(content, "Password");

        EditText pass = field(
                "Enter password",
                InputType.TYPE_CLASS_TEXT
                        | InputType.TYPE_TEXT_VARIATION_PASSWORD
        );

        pass.setSingleLine(true);

        pass.setInputType(
                InputType.TYPE_CLASS_TEXT
                        | InputType.TYPE_TEXT_VARIATION_PASSWORD
        );

        pass.setTypeface(Typeface.DEFAULT);

        pass.setTransformationMethod(
                android.text.method.PasswordTransformationMethod.getInstance()
        );

        pass.setSaveEnabled(false);

        add(content, pass, 8);

        TextView error = text("", 14, RED, true);

        error.setAccessibilityLiveRegion(
                View.ACCESSIBILITY_LIVE_REGION_POLITE);

        add(content, error, 10);

        add(content, button("Log in", 0, () -> {

            if (!user.isEnabled()) {

                return;
            }

            String username =
                    user.getText().toString().trim();

            String password =
                    pass.getText().toString();

            if (username.isEmpty() || password.isEmpty()) {

                error.setText(
                        "Please enter username and password.");

                return;
            }

            if (BuildConfig.COURSEWORK_STUDENT_ID.isEmpty()) {

                error.setText(
                        "API student ID is not configured.");

                return;
            }

            error.setText("Signing in...");

            user.setEnabled(false);
            pass.setEnabled(false);

            // Perform API requests on a background thread.
            new Thread(() -> {

                try {

                    ApiService apiService = new ApiService(
                            BuildConfig.COURSEWORK_STUDENT_ID);

                    String role = apiService.authenticate(
                            username, password);

                    runOnUiThread(() -> {

                        if (isDestroyed()
                                || isFinishing()
                                || !user.isAttachedToWindow()) {

                            return;
                        }

                        user.setEnabled(true);
                        pass.setEnabled(true);

                        if ("employee".equals(role)
                                || "manager".equals(role)) {

                            if (!loadBookings()) {

                                error.setText(
                                        "Unable to load local bookings.");

                                return;
                            }

                            session.role = role;
                            session.username = username;

                            pass.setText("");

                            go("manager".equals(role)
                                    ? "manager_dashboard"
                                    : "rooms");

                        } else {

                            pass.setText("");

                            error.setText(
                                    "Incorrect username or password.");
                        }
                    });

                } catch (Exception e) {

                    runOnUiThread(() -> {

                        if (isDestroyed()
                                || isFinishing()
                                || !user.isAttachedToWindow()) {

                            return;
                        }

                        user.setEnabled(true);
                        pass.setEnabled(true);

                        error.setText(
                                "Login failed. Check your VPN connection and try again."
                        );
                        );
                    });
                }

            }).start();

        }), 12);

        note(
                content,
                "Sign in with your assigned Manager or Employee account."
        );
    }

    // ==================================================
    // DATE, TIME AND ROOM AVAILABILITY
    // ==================================================

    private String pretty(String d) {

        return LocalDate.parse(d).format(dateFormat);
    }

    private String clock(int t) {

        return String.format(
                Locale.ENGLISH,
                "%02d:%02d",
                t / 60,
                t % 60
        );
    }

    private String interval(int s, int e) {

        return clock(s) + "–" + clock(e);
    }

    private boolean overlaps(
            int a, int b, int c, int d) {

        return a < d && c < b;
    }

    private boolean available(
            String r,
            String date,
            int s,
            int e) {

        if (s < 0 || e > 1440 || s >= e) {

            return false;
        }

        // Bookings are loaded from the SQLite database.
        for (Booking b : bookings) {

            if (b.room.equals(r)
                    && b.day.equals(date)
                    && overlaps(s, e, b.start, b.end)
                    && ("Confirmed".equals(b.status)
                    || "Cancellation pending".equals(b.status))) {

                return false;
            }
        }

        return true;
    }

    private void pickDate() {

        LocalDate d = LocalDate.parse(day);

        new DatePickerDialog(
                this,
                (v, y, m, dd) -> {

                    day = LocalDate.of(
                            y, m + 1, dd).toString();

                    searched = false;

                    render();
                },
                d.getYear(),
                d.getMonthValue() - 1,
                d.getDayOfMonth()
        ).show();
    }

    private void pickTime(boolean first) {

        int t = first ? start : end;

        new TimePickerDialog(
                this,
                (v, h, m) -> {

                    if (first) {

                        start = h * 60 + m;

                    } else {

                        end = h * 60 + m;
                    }

                    searched = false;

                    render();
                },
                t / 60,
                t % 60,
                true
        ).show();
    }

    private void dateTimeControls() {

        label(content, "Date");

        add(
                content,
                button(pretty(day), 1, this::pickDate),
                12
        );

        LinearLayout times = horizontal();

        LinearLayout a = vertical();
        LinearLayout b = vertical();

        label(a, "Start time");

        add(
                a,
                button(clock(start), 1, () -> pickTime(true)),
                0
        );

        label(b, "End time");

        add(
                b,
                button(clock(end), 1, () -> pickTime(false)),
                0
        );

        weighted(times, a, 10);
        weighted(times, b, 0);

        add(content, times, 18);
    }

    // ==================================================
    // M01 - MANAGER DASHBOARD
    // ==================================================

    private void showManagerDashboard() {

        shell(
                "Manager dashboard",
                "Manager access",
                false,
                false
        );

        heading(content, "Welcome, " + session.username);

        add(content, button(
                "Manage bookings",
                1,
                () -> go("manager_manage")
        ), 12);

        add(content, button(
                "Employee requests",
                1,
                () -> go("manager_requests")
        ), 12);

        add(content, button(
                "Manage employees",
                1,
                () -> {

                    if (!isManager()) {
                        return;
                    }

                    new UserManagement(
                            this,

                            () -> isManager()
                                    && screen.equals("manager_dashboard"),

                            username -> {

                                for (Booking b : bookings) {

                                    if (username.equalsIgnoreCase(b.owner)) {

                                        return true;
                                    }
                                }

                                return false;
                            }

                    ).show();
                }
        ), 12);

        note(
                content,
                "View all meeting and seminar rooms. "
                        + "Select an available room to create a booking."
        );

        heading(content, "1  Choose date and time");

        dateTimeControls();

        heading(content, "2  Room status");

        if (start >= end) {

            note(
                    content,
                    "End time must be after start time.");

            return;
        }

        int availableCount = 0;

        for (String r : ROOMS) {

            if (available(r, day, start, end)) {

                availableCount++;
            }
        }

        LinearLayout summary = card();

        add(
                summary,
                text(
                        "Total rooms: " + ROOMS.length,
                        18, INK, true),
                8
        );

        add(
                summary,
                text(
                        "Available: " + availableCount,
                        16, GREEN, true),
                6
        );

        add(
                summary,
                text(
                        "Booked: "
                                + (ROOMS.length - availableCount),
                        16, AMBER, true),
                0
        );

        add(content, summary, 16);

        boolean wide =
                getResources().getConfiguration().screenWidthDp
                        >= 600;

        for (int i = 0; i < ROOMS.length;
             i += wide ? 2 : 1) {

            if (wide) {

                LinearLayout row = horizontal();

                weighted(row, managerRoomCard(ROOMS[i]), 8);

                if (i + 1 < ROOMS.length) {

                    weighted(
                            row,
                            managerRoomCard(ROOMS[i + 1]),
                            0
                    );

                } else {

                    weighted(row, new View(this), 0);
                }

                add(content, row, 10);

            } else {

                add(
                        content,
                        managerRoomCard(ROOMS[i]),
                        10
                );
            }
        }
    }

    private LinearLayout managerRoomCard(String r) {

        LinearLayout c = card();

        add(c, text(r, 18, INK, true), 6);

        boolean free = available(r, day, start, end);

        status(c, free ? "Available" : "Booked");

        add(
                c,
                text(
                        pretty(day) + " • " + interval(start, end),
                        14,
                        MUTED,
                        false
                ),
                12
        );

        if (free) {

            add(c, button("Book room", 0, () -> {

                if (!isManager()) {

                    return;
                }

                if (!available(r, day, start, end)) {

                    message(
                            "Room unavailable",
                            "Please select another room or time.");

                    return;
                }

                room = r;

                searchDay = day;
                searchStart = start;
                searchEnd = end;

                purpose = "";

                go("manager_create");

            }), 0);

        } else {

            add(
                    c,
                    text(
                            "Unavailable for the selected time.",
                            14, MUTED, false),
                    0
            );
        }

        return c;
    }

    // ==================================================
    // M02 - MANAGER CREATE BOOKING
    // ==================================================

    private void showManagerCreate() {

        if (!isManager()) {

            go("login");

            return;
        }

        shell(
                "Create booking",
                "Manager access",
                true,
                false
        );

        heading(content, "1  Review room and time");

        LinearLayout review = card();

        add(review, text(room, 20, INK, true), 8);

        boolean free = available(
                room, searchDay, searchStart, searchEnd);

        status(review, free ? "Available" : "Booked");

        add(
                review,
                text(
                        pretty(searchDay) + "\n"
                                + interval(searchStart, searchEnd),
                        16, INK, false),
                0
        );

        add(content, review, 20);

        heading(content, "2  Booking details");

        label(content, "Book for");

        ArrayList<String> recipients = new ArrayList<>();

        recipients.add(session.username);

        Spinner recipient = new Spinner(this);

        recipient.setMinimumHeight(dp(52));

        recipient.setBackground(
                shape(WHITE, LINE, 12));

        recipient.setPadding(dp(12), 0, dp(12), 0);

        recipient.setContentDescription(
                "Select booking recipient");

        ArrayAdapter<String> adapter =
                new ArrayAdapter<>(
                        this,
                        android.R.layout.simple_spinner_item,
                        recipients
                );

        adapter.setDropDownViewResource(
                android.R.layout.simple_spinner_dropdown_item);

        recipient.setAdapter(adapter);

        add(content, recipient, 8);

        TextView recipientInfo = text(
                "Loading employee accounts...",
                14, MUTED, false);

        add(content, recipientInfo, 16);

        loadBookingRecipients(adapter, recipientInfo);

        label(content, "Purpose");

        EditText reason = field(
                "e.g. Project discussion",
                InputType.TYPE_CLASS_TEXT
                        | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        );

        watchPurpose(reason);

        add(content, reason, 18);

        heading(content, "3  Confirm your booking");

        note(
                content,
                "Manager bookings are confirmed immediately "
                        + "if the room is available. "
                        + "Overlapping reservations are not permitted."
        );

        TextView error = text("", 14, RED, true);

        error.setAccessibilityLiveRegion(
                View.ACCESSIBILITY_LIVE_REGION_POLITE);

        add(content, error, 10);

        add(content, button("Confirm booking", 0, () -> {

            if (!isManager()) {

                return;
            }

            String bookingPurpose = purpose.trim();

            if (bookingPurpose.isEmpty()) {

                error.setText("Enter a meeting purpose.");

                reason.requestFocus();

                return;
            }

            Object selected = recipient.getSelectedItem();

            if (selected == null) {

                error.setText("Select a booking recipient.");

                return;
            }

            String owner = selected.toString();

            String selectedRoom = room;
            String selectedDay = searchDay;

            int selectedStart = searchStart;
            int selectedEnd = searchEnd;

            if (!available(
                    selectedRoom,
                    selectedDay,
                    selectedStart,
                    selectedEnd)) {

                error.setText(
                        "This room is no longer available.");

                return;
            }

            new AlertDialog.Builder(this)

                    .setTitle("Confirm booking?")

                    .setMessage(
                            selectedRoom + "\n"
                                    + pretty(selectedDay) + "\n"
                                    + interval(
                                    selectedStart, selectedEnd)
                                    + "\n\nBook for: " + owner
                                    + "\nPurpose: " + bookingPurpose
                    )

                    .setNegativeButton("Go back", null)

                    .setPositiveButton("Confirm", (d, w) -> {

                        if (!isManager()
                                || !screen.equals("manager_create")) {

                            return;
                        }

                        if (!saveBooking(new Booking(
                                selectedRoom,
                                selectedDay,
                                selectedStart,
                                selectedEnd,
                                bookingPurpose,
                                "Confirmed",
                                owner
                        ))) {

                            return;
                        }

                        purpose = "";

                        go("manager_dashboard");

                        message(
                                "Booking confirmed",
                                selectedRoom
                                        + " has been successfully "
                                        + "booked for " + owner + "."
                        );
                    })

                    .show();

        }), 12);

        add(
                content,
                button(
                        "Back to dashboard",
                        1,
                        () -> go("manager_dashboard")
                ),
                0
        );
    }

    private void loadBookingRecipients(
            ArrayAdapter<String> adapter,
            TextView info) {

        if (!isManager()) {

            return;
        }

        String managerUsername = session.username;

        new Thread(() -> {

            try {

                ApiService apiService = new ApiService(
                        BuildConfig.COURSEWORK_STUDENT_ID);

                JSONArray users = apiService.getAllUsers();

                ArrayList<String> employees = new ArrayList<>();

                for (int i = 0; i < users.length(); i++) {

                    JSONObject user = users.getJSONObject(i);

                    String role = user.optString("usertype");
                    String username = user.optString("username");

                    if ("employee".equalsIgnoreCase(role)
                            && !username.isEmpty()
                            && !username.equals(managerUsername)
                            && !employees.contains(username)) {

                        employees.add(username);
                    }
                }

                runOnUiThread(() -> {

                    if (isDestroyed()
                            || isFinishing()
                            || !info.isAttachedToWindow()
                            || !isManager()
                            || !screen.equals("manager_create")
                            || !managerUsername.equals(
                            session.username)) {

                        return;
                    }

                    for (String employee : employees) {

                        adapter.add(employee);
                    }

                    adapter.notifyDataSetChanged();

                    info.setText(
                            employees.isEmpty()
                                    ? "No employee accounts found. "
                                    + "You can book for yourself."
                                    : "Select yourself or an employee."
                    );
                });

            } catch (Exception e) {

                runOnUiThread(() -> {

                    if (isDestroyed()
                            || isFinishing()
                            || !info.isAttachedToWindow()
                            || !isManager()
                            || !screen.equals("manager_create")
                            || !managerUsername.equals(
                            session.username)) {

                        return;
                    }

                    info.setText(
                            "Unable to load employee accounts. "
                                    + "Check the VPN. "
                                    + "You can still book for yourself."
                    );
                });
            }

        }).start();
    }

    // ==================================================
    // M03 - MANAGER MANAGE BOOKINGS
    // ==================================================

    private void showManagerManage() {

        if (!isManager()) {

            go("login");

            return;
        }

        shell(
                "Manage bookings",
                "Manager access",
                true,
                false
        );

        heading(content, "Existing reservations");

        note(
                content,
                "View and cancel reservations. "
                        + "Inactive booking records can be deleted."
        );

        int activeCount = 0;
        int inactiveCount = 0;

        for (Booking b : bookings) {

            if ("Confirmed".equals(b.status)
                    || "Cancellation pending".equals(b.status)) {

                activeCount++;

            } else if ("Cancelled".equals(b.status)
                    || "Rejected".equals(b.status)) {

                inactiveCount++;
            }
        }

        LinearLayout summary = card();

        add(summary, text(
                "Active reservations: " + activeCount,
                16, GREEN, true), 8);

        add(summary, text(
                "Inactive records: " + inactiveCount,
                16, MUTED, true), 0);

        add(content, summary, 20);

        String[] groups = {
                "Confirmed",
                "Cancellation pending",
                "Cancelled",
                "Rejected"
        };

        for (String group : groups) {

            boolean first = true;

            for (Booking b : bookings) {

                if (!group.equals(b.status)) {

                    continue;
                }

                if (first) {

                    heading(
                            content,
                            group.equals("Confirmed")
                                    ? "Confirmed bookings"
                                    : group
                    );

                    first = false;
                }

                LinearLayout c = bookingDetailsCard(b, "Booked for");

                if ("Confirmed".equals(b.status)
                        || "Cancellation pending".equals(b.status)) {

                    add(c, button(
                            "Cancel booking",
                            2,
                            () -> cancelManagerBooking(b)
                    ), 0);

                } else {

                    add(c, button(
                            "Delete record",
                            2,
                            () -> deleteBooking(b)
                    ), 0);
                }

                add(content, c, 16);
            }
        }

        if (activeCount == 0) {

            note(content, "There are no active reservations.");
        }

        if (activeCount == 0 && inactiveCount == 0) {

            note(content, "No booking records found.");
        }

        add(content, button(
                "Back to dashboard",
                1,
                () -> go("manager_dashboard")
        ), 0);
    }

    private void cancelManagerBooking(Booking b) {

        if (!isManager()
                || !screen.equals("manager_manage")
                || !bookings.contains(b)
                || !("Confirmed".equals(b.status)
                || "Cancellation pending".equals(b.status))) {

            return;
        }

        String originalStatus = b.status;

        new AlertDialog.Builder(this)

                .setTitle("Cancel booking?")

                .setMessage(
                        b.room + "\n"
                                + pretty(b.day) + "\n"
                                + interval(b.start, b.end)
                                + "\n\nBooked for: " + b.owner
                                + "\nPurpose: " + b.purpose
                                + "\n\nCancelling this reservation "
                                + "will release the room for other users."
                )

                .setNegativeButton("Keep booking", null)

                .setPositiveButton("Cancel booking", (d, w) -> {

                    if (!isManager()
                            || !screen.equals("manager_manage")
                            || !originalStatus.equals(b.status)) {

                        return;
                    }

                    if (!saveStatus(b, "Cancelled")) {

                        return;
                    }

                    render();

                    message(
                            "Booking cancelled",
                            b.room + " has been released "
                                    + "for the selected reservation time."
                    );
                })

                .show();
    }

    // ==================================================
    // M04 - MANAGER EMPLOYEE REQUESTS
    // ==================================================

    private void showManagerRequests() {

        if (!isManager()) {

            go("login");

            return;
        }

        shell(
                "Employee requests",
                "Manager access",
                true,
                false
        );

        note(
                content,
                "Review employee booking and cancellation "
                        + "requests. Approve or reject each request."
        );

        int bookingCount = 0;
        int cancellationCount = 0;

        for (Booking b : bookings) {

            if ("Pending".equals(b.status)) {

                bookingCount++;

            } else if (
                    "Cancellation pending".equals(b.status)) {

                cancellationCount++;
            }
        }

        LinearLayout summary = card();

        add(summary, text(
                "Booking requests: " + bookingCount,
                16, BLUE, true), 8);

        add(summary, text(
                "Cancellation requests: " + cancellationCount,
                16, AMBER, true), 0);

        add(content, summary, 20);

        heading(content, "Pending booking requests");

        if (bookingCount == 0) {

            note(content, "No pending booking requests.");
        }

        for (Booking b : bookings) {

            if (!"Pending".equals(b.status)) {

                continue;
            }

            LinearLayout c =
                    bookingDetailsCard(b, "Requested by");

            if (!available(
                    b.room, b.day, b.start, b.end)) {

                add(c, text(
                        "Booking conflict: This room is currently "
                                + "unavailable for the requested time.",
                        14, RED, true), 12);
            }

            LinearLayout actions = horizontal();

            weighted(
                    actions,
                    button(
                            "Approve",
                            0,
                            () -> reviewEmployeeRequest(b, true)
                    ),
                    8
            );

            weighted(
                    actions,
                    button(
                            "Reject",
                            2,
                            () -> reviewEmployeeRequest(b, false)
                    ),
                    0
            );

            add(c, actions, 0);

            add(content, c, 16);
        }

        heading(content, "Pending cancellation requests");

        if (cancellationCount == 0) {

            note(content, "No pending cancellation requests.");
        }

        for (Booking b : bookings) {

            if (!"Cancellation pending".equals(b.status)) {

                continue;
            }

            LinearLayout c =
                    bookingDetailsCard(b, "Requested by");

            add(c, button(
                    "Approve cancellation",
                    0,
                    () -> reviewEmployeeRequest(b, true)
            ), 8);

            add(c, button(
                    "Reject cancellation",
                    2,
                    () -> reviewEmployeeRequest(b, false)
            ), 0);

            add(content, c, 16);
        }

        note(
                content,
                "Booking requests are checked for overlapping "
                        + "reservations before approval. "
                        + "Cancellation requests retain the room "
                        + "until approved."
        );

        add(content, button(
                "Back to dashboard",
                1,
                () -> go("manager_dashboard")
        ), 0);
    }

    private LinearLayout bookingDetailsCard(
            Booking b, String ownerLabel) {

        LinearLayout c = card();

        add(c, text(b.room, 20, INK, true), 8);

        status(c, b.status);

        add(c, text(
                ownerLabel + ": " + b.owner,
                15, INK, false), 6);

        add(c, text(
                "Date: " + pretty(b.day),
                15, INK, false), 6);

        add(c, text(
                "Time: " + interval(b.start, b.end),
                15, INK, false), 6);

        add(c, text(
                "Purpose: " + b.purpose,
                15, INK, false), 12);

        return c;
    }

    private void reviewEmployeeRequest(
            Booking b, boolean approve) {

        if (!isManager()
                || !screen.equals("manager_requests")
                || !bookings.contains(b)) {

            return;
        }

        boolean bookingRequest =
                "Pending".equals(b.status);

        boolean cancellationRequest =
                "Cancellation pending".equals(b.status);

        if (!bookingRequest && !cancellationRequest) {

            return;
        }

        if (approve && bookingRequest
                && !available(
                b.room, b.day, b.start, b.end)) {

            message(
                    "Booking conflict",
                    "This room is no longer available for "
                            + "the requested time. "
                            + "You cannot approve this request."
            );

            return;
        }

        String action = approve ? "Approve" : "Reject";

        String requestType = bookingRequest
                ? "booking request"
                : "cancellation request";

        String originalStatus = b.status;

        new AlertDialog.Builder(this)

                .setTitle(action + " " + requestType + "?")

                .setMessage(
                        b.room + "\n"
                                + pretty(b.day) + "\n"
                                + interval(b.start, b.end)
                                + "\n\nRequested by: " + b.owner
                                + "\nPurpose: " + b.purpose
                )

                .setNegativeButton("Go back", null)

                .setPositiveButton(action, (d, w) -> {

                    if (!isManager()
                            || !screen.equals("manager_requests")
                            || !bookings.contains(b)
                            || !originalStatus.equals(b.status)) {

                        return;
                    }

                    String newStatus;
                    String resultTitle;
                    String resultMessage;

                    if (bookingRequest) {

                        if (approve) {

                            if (!available(
                                    b.room,
                                    b.day,
                                    b.start,
                                    b.end)) {

                                message(
                                        "Booking conflict",
                                        "The requested room "
                                                + "is no longer available."
                                );

                                return;
                            }

                            newStatus = "Confirmed";

                            resultTitle = "Booking approved";

                            resultMessage =
                                    b.room + " has been confirmed for "
                                            + b.owner + ".";

                        } else {

                            newStatus = "Rejected";

                            resultTitle = "Booking rejected";

                            resultMessage =
                                    "The booking request from "
                                            + b.owner
                                            + " has been rejected.";
                        }

                    } else {

                        if (approve) {

                            newStatus = "Cancelled";

                            resultTitle = "Cancellation approved";

                            resultMessage =
                                    b.room + " has been released "
                                            + "for other users.";

                        } else {

                            newStatus = "Confirmed";

                            resultTitle = "Cancellation rejected";

                            resultMessage =
                                    "The original reservation "
                                            + "remains confirmed.";
                        }
                    }

                    if (!saveStatus(b, newStatus)) {

                        return;
                    }

                    render();

                    message(resultTitle, resultMessage);
                })

                .show();
    }

    // ==================================================
    // E01 - EMPLOYEE AVAILABLE ROOMS
    // ==================================================

    private void showRooms() {

        shell(
                "Available rooms",
                "Employee access",
                false,
                true
        );

        heading(content, "1  Choose your date and time");

        dateTimeControls();

        add(content, button("Find available rooms", 0, () -> {

            if (start >= end) {

                message(
                        "Check the time",
                        "End time must be after start time."
                );

                return;
            }

            searchDay = day;
            searchStart = start;
            searchEnd = end;

            searched = true;

            render();

        }), 24);

        heading(content, "2  Select an available room");

        if (!searched) {

            note(
                    content,
                    "Choose a valid time and select Find available rooms."
            );

            return;
        }

        ArrayList<String> found = new ArrayList<>();

        for (String r : ROOMS) {

            if (available(
                    r, searchDay, searchStart, searchEnd)) {

                found.add(r);
            }
        }

        add(
                content,
                text(
                        found.size()
                                + " rooms available for the selected time",
                        14,
                        MUTED,
                        false
                ),
                12
        );

        if (found.isEmpty()) {

            note(
                    content,
                    "No rooms are available. Try a different date or time."
            );

            return;
        }

        boolean wide =
                getResources().getConfiguration().screenWidthDp
                        >= 600;

        for (int i = 0; i < found.size();
             i += wide ? 2 : 1) {

            if (wide) {

                LinearLayout row = horizontal();

                weighted(row, roomCard(found.get(i)), 8);

                if (i + 1 < found.size()) {

                    weighted(
                            row,
                            roomCard(found.get(i + 1)),
                            0
                    );

                } else {

                    weighted(row, new View(this), 0);
                }

                add(content, row, 10);

            } else {

                add(content, roomCard(found.get(i)), 10);
            }
        }
    }

    private LinearLayout roomCard(String r) {

        LinearLayout c = card();

        add(c, text(r, 18, INK, true), 6);

        status(c, "Available");

        add(c, button("Select room", 1, () -> {

            if (!isEmployee()) {

                return;
            }

            room = r;
            purpose = "";

            go("request");

        }), 0);

        return c;
    }

    // ==================================================
    // E02 - EMPLOYEE BOOKING REQUEST
    // ==================================================

    private void showRequest() {

        shell(
                "Request a booking",
                "Employee • " + room,
                true,
                false
        );

        heading(content, "1  Review room and time");

        LinearLayout c = card();

        add(c, text(room, 20, INK, true), 8);

        status(
                c,
                available(
                        room, searchDay, searchStart, searchEnd)
                        ? "Available" : "Booked"
        );

        add(
                c,
                text(
                        pretty(searchDay) + "\n"
                                + interval(searchStart, searchEnd),
                        16, INK, false),
                12
        );

        add(
                c,
                button(
                        "Change room or time",
                        1,
                        () -> go("rooms")
                ),
                0
        );

        add(content, c, 20);

        heading(content, "2  Enter your meeting purpose");

        label(content, "Purpose");

        EditText reason = field(
                "e.g. Project meeting",
                InputType.TYPE_CLASS_TEXT
                        | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        );

        watchPurpose(reason);

        add(content, reason, 18);

        heading(content, "3  Submit your request");

        note(
                content,
                "A manager will review your request. "
                        + "The room is not confirmed until approved."
        );

        TextView error = text("", 14, RED, true);

        error.setAccessibilityLiveRegion(
                View.ACCESSIBILITY_LIVE_REGION_POLITE);

        add(content, error, 8);

        add(content, button("Submit booking request", 0, () -> {

            if (!isEmployee()) {

                return;
            }

            if (purpose.trim().isEmpty()) {

                error.setText("Enter a meeting purpose.");

                reason.requestFocus();

                return;
            }

            if (!available(
                    room, searchDay, searchStart, searchEnd)) {

                error.setText(
                        "This room is no longer available.");

                return;
            }

            for (Booking b : bookings) {

                if (session.username.equals(b.owner)
                        && b.room.equals(room)
                        && b.day.equals(searchDay)
                        && b.status.equals("Pending")
                        && overlaps(
                        b.start, b.end,
                        searchStart, searchEnd)) {

                    error.setText(
                            "You already have an overlapping "
                                    + "pending request for this room.");

                    return;
                }
            }

            if (!saveBooking(new Booking(
                    room,
                    searchDay,
                    searchStart,
                    searchEnd,
                    purpose.trim(),
                    "Pending",
                    session.username
            ))) {

                return;
            }

            purpose = "";

            go("bookings");

            message(
                    "Request submitted",
                    "Your booking request is pending manager approval. "
                            + "Track it in My bookings."
            );

        }), 12);

        add(
                content,
                button(
                        "Back to available rooms",
                        1,
                        () -> go("rooms")
                ),
                10
        );

        add(
                content,
                text(
                        "Track the request in My bookings.",
                        14, MUTED, false),
                0
        );
    }

    // ==================================================
    // E03 - EMPLOYEE MY BOOKINGS
    // ==================================================

    private void showBookings() {

        shell(
                "My bookings",
                "Your personal reservations",
                true,
                true
        );

        String[] groups = {
                "Confirmed",
                "Pending",
                "Cancellation pending",
                "Cancelled",
                "Rejected"
        };

        boolean hasOwnBookings = false;

        for (String group : groups) {

            boolean first = true;

            for (Booking b : bookings) {

                // Employees can only see their own reservations.
                if (!session.username.equals(b.owner)
                        || !b.status.equals(group)) {

                    continue;
                }

                hasOwnBookings = true;

                if (first) {

                    heading(
                            content,
                            group.equals("Confirmed")
                                    ? "Confirmed bookings"
                                    : group.equals("Pending")
                                    ? "Pending requests" : group
                    );

                    first = false;
                }

                LinearLayout c = card();

                add(c, text(b.room, 20, INK, true), 6);

                status(c, b.status);

                add(
                        c,
                        text(
                                pretty(b.day) + " • "
                                        + interval(b.start, b.end)
                                        + "\n" + b.purpose,
                                15, INK, false),
                        12
                );

                if ("Confirmed".equals(group)) {

                    add(
                            c,
                            text(
                                    "No longer need this room?",
                                    14, MUTED, false
                            ),
                            8
                    );

                    add(
                            c,
                            button(
                                    "Request cancellation",
                                    2,
                                    () -> confirmCancellation(b)
                            ),
                            8
                    );

                    add(
                            c,
                            text(
                                    "Manager approval is required.",
                                    14, MUTED, false
                            ),
                            0
                    );

                } else if ("Pending".equals(group)) {

                    add(
                            c,
                            text(
                                    "Waiting for manager approval.",
                                    14, MUTED, false
                            ),
                            0
                    );

                } else if (
                        "Cancellation pending".equals(group)) {

                    add(
                            c,
                            text(
                                    "Your booking remains reserved "
                                            + "until the manager "
                                            + "approves cancellation.",
                                    14, MUTED, false
                            ),
                            0
                    );
                }

                add(content, c, 16);
            }
        }

        if (!hasOwnBookings) {

            note(
                    content,
                    "No bookings yet. Find an available room to get started."
            );
        }

        note(
                content,
                "Cancellation requests require Manager approval."
        );
    }

    private void confirmCancellation(Booking b) {

        if (!isEmployee()
                || !screen.equals("bookings")
                || !session.username.equals(b.owner)
                || !"Confirmed".equals(b.status)) {

            return;
        }

        new AlertDialog.Builder(this)

                .setTitle("Request cancellation?")

                .setMessage(
                        b.room + "\n"
                                + pretty(b.day) + " • "
                                + interval(b.start, b.end)
                                + "\n\nYour reservation remains active "
                                + "until a manager approves the cancellation."
                )

                .setNegativeButton("Keep booking", null)

                .setPositiveButton("Send request", (d, w) -> {

                    if (!isEmployee()
                            || !screen.equals("bookings")
                            || !session.username.equals(b.owner)
                            || !"Confirmed".equals(b.status)) {

                        return;
                    }

                    if (!saveStatus(
                            b, "Cancellation pending")) {

                        return;
                    }

                    render();

                    message(
                            "Cancellation requested",
                            "Your cancellation is pending manager approval."
                    );
                })

                .show();
    }
}