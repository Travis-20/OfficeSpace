package com.example.officespace;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.text.InputType;
import android.text.method.PasswordTransformationMethod;
import android.util.Patterns;
import android.widget.*;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.concurrent.Callable;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Predicate;

public class UserManagement {

    private final Activity activity;
    private final BooleanSupplier authorized;
    private final Predicate<String> hasBookings;
    private final ApiService api;

    private AlertDialog dialog;

    private EditText username;
    private EditText password;
    private EditText firstname;
    private EditText lastname;
    private EditText email;
    private EditText contact;

    private Button createButton;
    private Button readButton;
    private Button updateButton;
    private Button deleteButton;

    private TextView status;

    private String loadedUsername = "";

    private static final int BLUE =
            Color.rgb(21, 86, 134);

    private static final int RED =
            Color.rgb(155, 40, 50);

    private static final int GREEN =
            Color.rgb(28, 99, 68);

    public UserManagement(
            Activity activity,
            BooleanSupplier authorized,
            Predicate<String> hasBookings) {

        this.activity = activity;
        this.authorized = authorized;
        this.hasBookings = hasBookings;

        api = new ApiService(
                BuildConfig.COURSEWORK_STUDENT_ID);
    }

    // ==================================================
    // USER MANAGEMENT INTERFACE
    // ==================================================

    public void show() {

        if (!authorized.getAsBoolean()) {
            return;
        }

        ScrollView scroll = new ScrollView(activity);

        LinearLayout layout = new LinearLayout(activity);

        layout.setOrientation(LinearLayout.VERTICAL);

        layout.setPadding(dp(20), dp(12), dp(20), dp(12));

        scroll.addView(layout);

        TextView description = new TextView(activity);

        description.setText(
                "Create, view, update or delete employee accounts."
        );

        description.setTextSize(15);

        layout.addView(description);

        username = field(
                layout,
                "Username",
                InputType.TYPE_CLASS_TEXT
        );

        firstname = field(
                layout,
                "First name",
                InputType.TYPE_CLASS_TEXT
                        | InputType.TYPE_TEXT_FLAG_CAP_WORDS
        );

        lastname = field(
                layout,
                "Last name",
                InputType.TYPE_CLASS_TEXT
                        | InputType.TYPE_TEXT_FLAG_CAP_WORDS
        );

        email = field(
                layout,
                "Email",
                InputType.TYPE_CLASS_TEXT
                        | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
        );

        contact = field(
                layout,
                "Contact number",
                InputType.TYPE_CLASS_PHONE
        );

        password = field(
                layout,
                "Password",
                InputType.TYPE_CLASS_TEXT
                        | InputType.TYPE_TEXT_VARIATION_PASSWORD
        );

        password.setTransformationMethod(
                PasswordTransformationMethod.getInstance()
        );

        password.setTypeface(Typeface.DEFAULT);
        password.setSaveEnabled(false);

        TextView role = new TextView(activity);

        role.setText("Account role: Employee");
        role.setTextSize(15);
        role.setPadding(0, dp(10), 0, dp(10));

        layout.addView(role);

        TextView hint = new TextView(activity);

        hint.setText(
                "To view an existing employee, enter the username "
                        + "and select Read employee. "
                        + "Leave the password blank during an update "
                        + "to keep the existing password."
        );

        hint.setTextSize(13);

        layout.addView(hint);

        createButton = button(
                layout,
                "Create employee",
                BLUE,
                this::createEmployee
        );

        readButton = button(
                layout,
                "Read employee",
                BLUE,
                this::readEmployee
        );

        updateButton = button(
                layout,
                "Update employee",
                BLUE,
                this::updateEmployee
        );

        deleteButton = button(
                layout,
                "Delete employee",
                RED,
                this::deleteEmployee
        );

        status = new TextView(activity);

        status.setTextSize(14);
        status.setPadding(0, dp(10), 0, dp(10));

        layout.addView(status);

        dialog = new AlertDialog.Builder(activity)
                .setTitle("Manage employees")
                .setView(scroll)
                .setNegativeButton("Close", null)
                .create();

        dialog.setCanceledOnTouchOutside(false);

        dialog.show();
    }

    // ==================================================
    // CREATE EMPLOYEE - POST
    // ==================================================

    private void createEmployee() {

        if (!authorized.getAsBoolean()) {
            return;
        }

        String u = value(username);
        String p = password.getText().toString();
        String f = value(firstname);
        String l = value(lastname);
        String e = value(email);
        String c = value(contact);

        if (!validateDetails(u, f, l, e, c)) {
            return;
        }

        if (!u.matches("[A-Za-z0-9_.-]+")) {

            showStatus(
                    "Use letters, numbers, underscores, dots "
                            + "or hyphens in the username.",
                    RED
            );

            return;
        }

        if (p.length() < 8) {

            showStatus(
                    "Password must contain at least 8 characters.",
                    RED
            );

            return;
        }

        if (hasBookings.test(u)) {

            showStatus(
                    "This username is associated with existing bookings.",
                    RED
            );

            return;
        }

        execute(() -> {

            JSONArray users = api.getAllUsers();

            for (int i = 0; i < users.length(); i++) {

                JSONObject user = users.getJSONObject(i);

                if (u.equalsIgnoreCase(
                        user.optString("username"))) {

                    throw new AccountException(
                            "This username already exists.");
                }
            }

            return api.createUser(
                    u, p, f, l, e, c, "employee");

        }, result -> {

            password.setText("");

            loadedUsername = "";

            showStatus(
                    "Employee created successfully.",
                    GREEN
            );
        });
    }

    // ==================================================
    // READ EMPLOYEE - GET
    // ==================================================

    private void readEmployee() {

        if (!authorized.getAsBoolean()) {
            return;
        }

        String u = value(username);

        if (u.isEmpty()) {

            showStatus("Enter the employee username.", RED);

            return;
        }

        loadedUsername = "";

        clearProfile();

        execute(() -> {

            JSONObject user = getEmployee(u);

            // Never display the returned password.
            user.remove("password");

            return user;

        }, user -> {

            firstname.setText(
                    user.optString("firstname"));

            lastname.setText(
                    user.optString("lastname"));

            email.setText(
                    user.optString("email"));

            contact.setText(
                    user.optString("contact"));

            password.setText("");

            loadedUsername = u;

            showStatus(
                    "Employee retrieved successfully.",
                    GREEN
            );
        });
    }

    // ==================================================
    // UPDATE EMPLOYEE - PUT
    // ==================================================

    private void updateEmployee() {

        if (!authorized.getAsBoolean()) {
            return;
        }

        String u = value(username);
        String p = password.getText().toString();
        String f = value(firstname);
        String l = value(lastname);
        String e = value(email);
        String c = value(contact);

        if (!u.equals(loadedUsername)
                || loadedUsername.isEmpty()) {

            showStatus(
                    "Read the employee account before updating.",
                    RED
            );

            return;
        }

        if (!validateDetails(u, f, l, e, c)) {
            return;
        }

        if (!p.isEmpty() && p.length() < 8) {

            showStatus(
                    "New password must contain at least 8 characters.",
                    RED
            );

            return;
        }

        execute(() -> {

            JSONObject existing = getEmployee(u);

            String finalPassword = p.isEmpty()
                    ? existing.getString("password")
                    : p;

            if (finalPassword.isEmpty()) {

                throw new AccountException(
                        "Please enter a new password.");
            }

            return api.updateUser(
                    u,
                    u,
                    finalPassword,
                    f,
                    l,
                    e,
                    c,
                    "employee"
            );

        }, result -> {

            password.setText("");

            showStatus(
                    "Employee updated successfully.",
                    GREEN
            );
        });
    }

    // ==================================================
    // DELETE EMPLOYEE - DELETE
    // ==================================================

    private void deleteEmployee() {

        if (!authorized.getAsBoolean()) {
            return;
        }

        String u = value(username);

        if (u.isEmpty()) {

            showStatus("Enter the employee username.", RED);

            return;
        }

        if (!u.equals(loadedUsername)) {

            showStatus(
                    "Read the employee account before deleting.",
                    RED
            );

            return;
        }

        if (hasBookings.test(u)) {

            showStatus(
                    "This employee has existing booking records "
                            + "and cannot be deleted.",
                    RED
            );

            return;
        }

        new AlertDialog.Builder(activity)

                .setTitle("Delete employee?")

                .setMessage(
                        "Permanently delete the account: "
                                + u + "?"
                )

                .setNegativeButton("Cancel", null)

                .setPositiveButton("Delete", (d, w) -> {

                    if (!authorized.getAsBoolean()
                            || hasBookings.test(u)) {

                        return;
                    }

                    execute(() -> {

                        // Confirm that the target is an employee.
                        getEmployee(u);

                        return api.deleteUser(u);

                    }, result -> {

                        username.setText("");

                        clearProfile();

                        loadedUsername = "";

                        showStatus(
                                "Employee deleted successfully.",
                                GREEN
                        );
                    });
                })

                .show();
    }

    // ==================================================
    // ACCOUNT VALIDATION
    // ==================================================

    private JSONObject getEmployee(
            String userId) throws Exception {

        JSONObject user = api.getUser(userId);

        if (!userId.equals(
                user.optString("username"))
                || !"employee".equalsIgnoreCase(
                user.optString("usertype"))) {

            throw new AccountException(
                    "Only employee accounts can be managed.");
        }

        return user;
    }

    private boolean validateDetails(
            String u,
            String f,
            String l,
            String e,
            String c) {

        if (u.isEmpty()
                || f.isEmpty()
                || l.isEmpty()
                || e.isEmpty()
                || c.isEmpty()) {

            showStatus(
                    "Please complete all required fields.",
                    RED
            );

            return false;
        }

        if (!Patterns.EMAIL_ADDRESS.matcher(e).matches()) {

            showStatus("Enter a valid email address.", RED);

            return false;
        }

        return true;
    }

    // ==================================================
    // BACKGROUND THREAD PROCESSING
    // ==================================================

    private void execute(
            Callable<JSONObject> task,
            Consumer<JSONObject> success) {

        if (!authorized.getAsBoolean()
                || dialog == null
                || !dialog.isShowing()) {

            return;
        }

        setBusy(true);

        showStatus("Processing request...", BLUE);

        new Thread(() -> {

            try {

                JSONObject result = task.call();

                activity.runOnUiThread(() -> {

                    if (!canDisplayResult()) {
                        return;
                    }

                    setBusy(false);

                    success.accept(result);
                });

            } catch (Exception e) {

                String error;

                if (e instanceof AccountException) {

                    error = e.getMessage();

                } else if ("Requested resource not found."
                        .equals(e.getMessage())) {

                    error = "Employee account not found.";

                } else if ("Invalid user data."
                        .equals(e.getMessage())) {

                    error = "Invalid employee details.";

                } else {

                    error = "API request failed. Check the VPN "
                            + "and account details.";
                }

                activity.runOnUiThread(() -> {

                    if (!canDisplayResult()) {
                        return;
                    }

                    setBusy(false);

                    showStatus(error, RED);
                });
            }

        }).start();
    }

    private boolean canDisplayResult() {

        return !activity.isDestroyed()
                && !activity.isFinishing()
                && dialog != null
                && dialog.isShowing()
                && authorized.getAsBoolean();
    }

    private void setBusy(boolean busy) {

        username.setEnabled(!busy);
        password.setEnabled(!busy);
        firstname.setEnabled(!busy);
        lastname.setEnabled(!busy);
        email.setEnabled(!busy);
        contact.setEnabled(!busy);

        createButton.setEnabled(!busy);
        readButton.setEnabled(!busy);
        updateButton.setEnabled(!busy);
        deleteButton.setEnabled(!busy);

        dialog.setCancelable(!busy);

        dialog.getButton(
                AlertDialog.BUTTON_NEGATIVE
        ).setEnabled(!busy);
    }

    // ==================================================
    // REUSABLE INTERFACE COMPONENTS
    // ==================================================

    private int dp(int n) {

        return Math.round(
                n * activity.getResources()
                        .getDisplayMetrics().density);
    }

    private String value(EditText field) {

        return field.getText().toString().trim();
    }

    private void clearProfile() {

        firstname.setText("");
        lastname.setText("");
        email.setText("");
        contact.setText("");
        password.setText("");
    }

    private EditText field(
            LinearLayout layout,
            String label,
            int inputType) {

        TextView title = new TextView(activity);

        title.setText(label);
        title.setTextSize(14);
        title.setTypeface(
                Typeface.DEFAULT, Typeface.BOLD);

        title.setPadding(0, dp(10), 0, 0);

        layout.addView(title);

        EditText input = new EditText(activity);

        input.setSingleLine(true);
        input.setInputType(inputType);
        input.setTypeface(Typeface.DEFAULT);
        input.setTextSize(16);
        input.setHint("Enter " + label.toLowerCase());

        layout.addView(input);

        return input;
    }

    private Button button(
            LinearLayout layout,
            String label,
            int color,
            Runnable action) {

        Button button = new Button(activity);

        button.setText(label);
        button.setAllCaps(false);
        button.setTextColor(Color.WHITE);
        button.setBackgroundTintList(
                android.content.res.ColorStateList.valueOf(color)
        );

        button.setOnClickListener(v -> action.run());

        layout.addView(button);

        return button;
    }

    private void showStatus(
            String message,
            int color) {

        status.setText(message);
        status.setTextColor(color);
    }

    private static class AccountException extends Exception {

        AccountException(String message) {

            super(message);
        }
    }
}