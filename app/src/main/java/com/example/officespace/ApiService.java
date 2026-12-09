package com.example.officespace;

import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.IOException;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

public class ApiService {

    private static final String BASE_URL =
            "http://10.240.72.28/comp2000/coursework/";

    private final String studentId;

    public ApiService(String studentId) {

        this.studentId = studentId;
    }

    // ==================================================
    // COMMON HTTP REQUEST METHOD
    // ==================================================

    private JSONObject sendRequest(
            String method,
            String endpoint,
            JSONObject body) throws Exception {

        URL url = new URL(BASE_URL + endpoint);

        HttpURLConnection connection =
                (HttpURLConnection) url.openConnection();

        try {

            connection.setRequestMethod(method);
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(15000);
            connection.setInstanceFollowRedirects(false);

            connection.setRequestProperty(
                    "Accept", "application/json");

            if (body != null) {

                connection.setDoOutput(true);

                connection.setRequestProperty(
                        "Content-Type",
                        "application/json; charset=UTF-8"
                );

                byte[] data = body.toString().getBytes(
                        StandardCharsets.UTF_8);

                try (OutputStream output =
                             connection.getOutputStream()) {

                    output.write(data);
                }
            }

            int responseCode =
                    connection.getResponseCode();

            if (responseCode < 200 || responseCode >= 300) {

                if (responseCode == 404) {

                    throw new IOException(
                            "Requested resource not found.");

                } else if (responseCode == 400) {

                    throw new IOException(
                            "Invalid user data.");

                } else {

                    throw new IOException(
                            "API request failed: HTTP "
                                    + responseCode);
                }
            }

            StringBuilder response = new StringBuilder();

            try (BufferedReader reader =
                         new BufferedReader(
                                 new InputStreamReader(
                                         connection.getInputStream(),
                                         StandardCharsets.UTF_8
                                 )
                         )) {

                String line;

                while ((line = reader.readLine()) != null) {

                    response.append(line);
                }
            }

            if (response.length() == 0) {

                return new JSONObject();
            }

            return new JSONObject(response.toString());

        } finally {

            connection.disconnect();
        }
    }

    // ==================================================
    // CREATE USER - POST
    // ==================================================

    public JSONObject createUser(
            String username,
            String password,
            String firstname,
            String lastname,
            String email,
            String contact,
            String usertype) throws Exception {

        JSONObject body = buildUserData(
                username,
                password,
                firstname,
                lastname,
                email,
                contact,
                usertype
        );

        return sendRequest(
                "POST",
                "create_user/" + Uri.encode(studentId),
                body
        );
    }

    // ==================================================
    // READ ALL USERS - GET
    // ==================================================

    public JSONArray getAllUsers() throws Exception {

        JSONObject response = sendRequest(
                "GET",
                "read_all_users/" + Uri.encode(studentId),
                null
        );

        return response.getJSONArray("users");
    }

    // ==================================================
    // READ SPECIFIC USER - GET
    // ==================================================

    public JSONObject getUser(
            String userId) throws Exception {

        JSONObject response = sendRequest(
                "GET",
                "read_user/"
                        + Uri.encode(studentId)
                        + "/"
                        + Uri.encode(userId),
                null
        );

        return response.getJSONObject("user");
    }

    // ==================================================
    // UPDATE USER - PUT
    // ==================================================

    public JSONObject updateUser(
            String userId,
            String username,
            String password,
            String firstname,
            String lastname,
            String email,
            String contact,
            String usertype) throws Exception {

        JSONObject body = buildUserData(
                username,
                password,
                firstname,
                lastname,
                email,
                contact,
                usertype
        );

        return sendRequest(
                "PUT",
                "update_user/"
                        + Uri.encode(studentId)
                        + "/"
                        + Uri.encode(userId),
                body
        );
    }

    // ==================================================
    // DELETE USER - DELETE
    // ==================================================

    public JSONObject deleteUser(
            String userId) throws Exception {

        return sendRequest(
                "DELETE",
                "delete_user/"
                        + Uri.encode(studentId)
                        + "/"
                        + Uri.encode(userId),
                null
        );
    }

    // ==================================================
    // BUILD USER JSON DATA
    // ==================================================

    private JSONObject buildUserData(
            String username,
            String password,
            String firstname,
            String lastname,
            String email,
            String contact,
            String usertype) throws Exception {

        if (!"manager".equalsIgnoreCase(usertype)
                && !"employee".equalsIgnoreCase(usertype)) {

            throw new IllegalArgumentException(
                    "Invalid user role.");
        }

        JSONObject body = new JSONObject();

        body.put("username", username);
        body.put("password", password);
        body.put("firstname", firstname);
        body.put("lastname", lastname);
        body.put("email", email);
        body.put("contact", contact);
        body.put("usertype", usertype);

        return body;
    }

    // ==================================================
    // USER AUTHENTICATION
    // ==================================================

    public String authenticate(
            String username,
            String password) throws Exception {

        JSONArray users = getAllUsers();

        for (int i = 0; i < users.length(); i++) {

            JSONObject user = users.getJSONObject(i);

            if (username.equals(user.optString("username"))
                    && password.equals(
                    user.optString("password"))) {

                String role = user.optString("usertype");

                if ("manager".equalsIgnoreCase(role)) {

                    return "manager";

                } else if (
                        "employee".equalsIgnoreCase(role)) {

                    return "employee";

                } else {

                    throw new IOException(
                            "Unsupported user role.");
                }
            }
        }

        return null;
    }
}