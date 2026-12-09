package com.example.officespace;

import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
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

    private String sendGetRequest(String endpoint)
            throws Exception {

        URL url = new URL(BASE_URL + endpoint);

        HttpURLConnection connection =
                (HttpURLConnection) url.openConnection();

        try {
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(15000);
            connection.setRequestProperty(
                    "Accept", "application/json");

            int responseCode = connection.getResponseCode();

            if (responseCode != HttpURLConnection.HTTP_OK) {
                throw new IOException(
                        "API error: " + responseCode);
            }

            StringBuilder response = new StringBuilder();

            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(
                            connection.getInputStream(),
                            StandardCharsets.UTF_8))) {

                String line;

                while ((line = reader.readLine()) != null) {
                    response.append(line);
                }
            }

            return response.toString();

        } finally {
            connection.disconnect();
        }
    }

    // Retrieve users from the student's API database.
    JSONArray getAllUsers() throws Exception {

        String response = sendGetRequest(
                "read_all_users/" + Uri.encode(studentId));

        JSONObject jsonObject = new JSONObject(response);

        return jsonObject.getJSONArray("users");
    }

    // Verify login credentials and return the user's role.
    public String authenticate(String username, String password)
            throws Exception {

        JSONArray users = getAllUsers();

        for (int i = 0; i < users.length(); i++) {

            JSONObject user = users.getJSONObject(i);

            String apiUsername = user.optString("username");
            String apiPassword = user.optString("password");

            if (username.equals(apiUsername)
                    && password.equals(apiPassword)) {

                String role = user.optString("usertype");

                if ("manager".equalsIgnoreCase(role)) {
                    return "manager";
                }

                if ("employee".equalsIgnoreCase(role)) {
                    return "employee";
                }

                throw new IOException("Unsupported user role");
            }
        }

        // Invalid username or password.
        return null;
    }
}