/*
 * Copyright (C) 2026 ThinkingRock contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package au.com.trgtd.tr.calendar.ical4j.impl;

import au.com.trgtd.tr.runtime.Open;
import com.eclipsesource.json.Json;
import com.eclipsesource.json.JsonObject;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.netbeans.api.keyring.Keyring;

final class GoogleAuthorization {
    private static final List<String> SCOPES = List.of(
            "https://www.googleapis.com/auth/calendar.calendarlist.readonly",
            "https://www.googleapis.com/auth/calendar.events.readonly");
    private static final String AUTH_URL = "https://accounts.google.com/o/oauth2/v2/auth";
    private static final String TOKEN_URL = "https://oauth2.googleapis.com/token";
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String KEY_PREFIX = "tr.google.calendar.refresh.";

    record Client(String id, String secret) {
    }

    static final class AuthorizationRequiredException extends IOException {
        AuthorizationRequiredException(String message) {
            super(message);
        }
    }

    @FunctionalInterface
    interface AuthorizationOperation {
        void run() throws IOException;
    }

    static Client client() throws IOException {
        String path = System.getProperty("trgtd.google.client");
        if (path == null || path.isBlank()) {
            String home = System.getProperty("netbeans.home");
            if (home == null || Path.of(home).getParent() == null) {
                throw new IOException("Google Calendar is not configured in this build.");
            }
            path = Path.of(home).getParent().resolve("etc/google-calendar-client.json").toString();
        }
        if (!Files.isRegularFile(Path.of(path))) {
            throw new IOException("Google Calendar is not configured in this build.");
        }
        try (InputStream input = Files.newInputStream(Path.of(path))) {
            JsonObject root = Json.parse(new InputStreamReader(input, StandardCharsets.UTF_8)).asObject();
            JsonObject installed = root.get("installed").asObject();
            String id = installed.getString("client_id", "");
            String secret = installed.getString("client_secret", "");
            if (id.isBlank() || secret.isBlank()) {
                throw new IOException("Invalid desktop OAuth client configuration.");
            }
            return new Client(id, secret);
        } catch (IllegalArgumentException | NullPointerException | UnsupportedOperationException ex) {
            throw new IOException("Invalid desktop OAuth client configuration.", ex);
        }
    }

    static void disconnect(Client client) throws IOException {
        Keyring.delete(KEY_PREFIX + client.id());
        char[] remaining = Keyring.read(KEY_PREFIX + client.id());
        if (remaining != null) {
            java.util.Arrays.fill(remaining, '\0');
            throw new IOException("The saved connection could not be removed from the keyring.");
        }
    }

    static void connect(Client client) throws IOException {
        connectIfNeeded(() -> accessToken(client), () -> authorize(client));
    }

    static void connectIfNeeded(AuthorizationOperation check, AuthorizationOperation authorize)
            throws IOException {
        try {
            check.run();
        } catch (AuthorizationRequiredException ex) {
            authorize.run();
        }
    }

    private static void authorize(Client client) throws IOException {
        String verifier = randomString(32);
        String state = randomString(32);
        try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))) {
            server.setSoTimeout(180000);
            String redirect = "http://127.0.0.1:" + server.getLocalPort() + "/";
            String url = AUTH_URL + "?client_id=" + encode(client.id())
                    + "&redirect_uri=" + encode(redirect)
                    + "&response_type=code&scope=" + encode(String.join(" ", SCOPES))
                    + "&access_type=offline&prompt=consent"
                    + "&state=" + encode(state)
                    + "&code_challenge=" + encode(challenge(verifier))
                    + "&code_challenge_method=S256";
            Open.open(URI.create(url).toURL());
            String code = receiveCode(server, state);
            Map<String, String> parameters = new HashMap<>();
            parameters.put("code", code);
            parameters.put("client_id", client.id());
            parameters.put("client_secret", client.secret());
            parameters.put("redirect_uri", redirect);
            parameters.put("code_verifier", verifier);
            parameters.put("grant_type", "authorization_code");
            JsonObject response = postToken(parameters);
            requireCalendarScopes(response);
            String refresh = response.getString("refresh_token", "");
            if (refresh.isEmpty()) {
                throw new IOException("Google did not provide a refresh token. Try connecting again.");
            }
            char[] chars = refresh.toCharArray();
            try {
                Keyring.save(KEY_PREFIX + client.id(), chars.clone(), "ThinkingRock Google Calendar");
                char[] saved = Keyring.read(KEY_PREFIX + client.id());
                try {
                    if (!java.util.Arrays.equals(chars, saved)) {
                        throw new IOException("The Google connection could not be saved in the keyring.");
                    }
                } finally {
                    if (saved != null) {
                        java.util.Arrays.fill(saved, '\0');
                    }
                }
            } finally {
                java.util.Arrays.fill(chars, '\0');
            }
        }
    }

    static String accessToken(Client client) throws IOException {
        char[] refresh = Keyring.read(KEY_PREFIX + client.id());
        if (refresh == null) {
            throw new AuthorizationRequiredException("Connect your Google Calendar account first.");
        }
        try {
            Map<String, String> parameters = new HashMap<>();
            parameters.put("client_id", client.id());
            parameters.put("client_secret", client.secret());
            parameters.put("refresh_token", new String(refresh));
            parameters.put("grant_type", "refresh_token");
            JsonObject response = postToken(parameters);
            requireCalendarScopes(response);
            String access = response.getString("access_token", "");
            if (access.isEmpty()) {
                throw new IOException("Google did not provide an access token.");
            }
            return access;
        } finally {
            java.util.Arrays.fill(refresh, '\0');
        }
    }

    static void requireCalendarScopes(JsonObject response) throws IOException {
        List<String> granted = java.util.Arrays.asList(response.getString("scope", "").split(" "));
        if (!granted.containsAll(SCOPES)) {
            throw new AuthorizationRequiredException(
                    "Calendar permissions are missing. Connect your Google account again and grant both permissions.");
        }
    }

    private static JsonObject postToken(Map<String, String> parameters) throws IOException {
        StringBuilder form = new StringBuilder();
        for (Map.Entry<String, String> entry : parameters.entrySet()) {
            if (form.length() > 0) {
                form.append('&');
            }
            form.append(encode(entry.getKey())).append('=').append(encode(entry.getValue()));
        }
        HttpURLConnection connection = (HttpURLConnection) URI.create(TOKEN_URL).toURL().openConnection();
        connection.setConnectTimeout(15000);
        connection.setReadTimeout(30000);
        connection.setRequestMethod("POST");
        connection.setInstanceFollowRedirects(false);
        connection.setDoOutput(true);
        connection.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8");
        try {
            try (OutputStream out = connection.getOutputStream()) {
                out.write(form.toString().getBytes(StandardCharsets.UTF_8));
            }
            int status = connection.getResponseCode();
            if (status != 200) {
                try (InputStream input = connection.getErrorStream()) {
                    throw tokenFailure(status, parameters.get("grant_type"), input);
                }
            }
            try (InputStream input = connection.getInputStream()) {
                return Json.parse(new InputStreamReader(input, StandardCharsets.UTF_8)).asObject();
            } catch (IllegalArgumentException | UnsupportedOperationException ex) {
                throw new IOException("Google returned an invalid authorization response.", ex);
            }
        } finally {
            connection.disconnect();
        }
    }

    static IOException tokenFailure(int status, String grantType, InputStream input) throws IOException {
        if (status == 400 && "refresh_token".equals(grantType) && input != null) {
            try {
                JsonObject error = Json.parse(new InputStreamReader(input, StandardCharsets.UTF_8)).asObject();
                if ("invalid_grant".equals(error.getString("error", ""))) {
                    return new AuthorizationRequiredException(
                            "Google Calendar authorization expired or was revoked. Connect your account again.");
                }
            } catch (com.eclipsesource.json.ParseException | IllegalArgumentException | UnsupportedOperationException ex) {
                throw new IOException("Google returned an invalid authorization error response (HTTP 400).", ex);
            }
        }
        return new IOException("Google authorization failed (HTTP " + status + "). Reconnect your account if access was revoked.");
    }

    static String receiveCode(ServerSocket server, String expectedState) throws IOException {
        long deadline = System.currentTimeMillis() + 180000;
        while (System.currentTimeMillis() < deadline) {
            server.setSoTimeout((int) Math.max(1, deadline - System.currentTimeMillis()));
            try (Socket socket = server.accept()) {
                socket.setSoTimeout(5000);
                BufferedReader reader = new BufferedReader(new InputStreamReader(
                        socket.getInputStream(), StandardCharsets.US_ASCII));
                String line = requestLine(reader);
                if (line == null || !line.startsWith("GET /?")) {
                    reply(socket, false);
                    continue;
                }
                int end = line.indexOf(' ');
                int last = line.indexOf(' ', end + 1);
                if (last < 0) {
                    reply(socket, false);
                    continue;
                }
                Map<String, String> query = parseQuery(line.substring(end + 3, last));
                if (!expectedState.equals(query.get("state"))) {
                    reply(socket, false);
                    continue;
                }
                if (query.containsKey("error")) {
                    reply(socket, false);
                    throw new IOException("Google authorization was declined or failed.");
                }
                String code = query.get("code");
                if (code == null || code.isBlank()) {
                    reply(socket, false);
                    throw new IOException("Google returned no authorization code.");
                }
                reply(socket, true);
                return code;
            } catch (SocketTimeoutException ex) {
                throw new IOException("Google authorization timed out.", ex);
            }
        }
        throw new IOException("Google authorization timed out.");
    }

    private static String requestLine(BufferedReader reader) throws IOException {
        StringBuilder line = new StringBuilder();
        while (line.length() < 8192) {
            int character = reader.read();
            if (character < 0 || character == '\n') {
                return line.length() == 0 ? null : line.toString().stripTrailing();
            }
            line.append((char) character);
        }
        throw new IOException("Authorization response is too large.");
    }

    private static Map<String, String> parseQuery(String query) throws IOException {
        Map<String, String> values = new HashMap<>();
        try {
            for (String part : query.split("&")) {
                int equals = part.indexOf('=');
                if (equals > 0) {
                    String name = URLDecoder.decode(part.substring(0, equals), StandardCharsets.UTF_8);
                    String value = URLDecoder.decode(part.substring(equals + 1), StandardCharsets.UTF_8);
                    if (values.putIfAbsent(name, value) != null) {
                        throw new IOException("Duplicate authorization response parameter.");
                    }
                }
            }
        } catch (IllegalArgumentException ex) {
            throw new IOException("Invalid authorization response.", ex);
        }
        return values;
    }

    private static void reply(Socket socket, boolean success) throws IOException {
        byte[] body = (success ? "Authorization received. You can close this window."
                : "Authorization failed. Return to Capturewell.").getBytes(StandardCharsets.UTF_8);
        OutputStream out = socket.getOutputStream();
        out.write(("HTTP/1.1 " + (success ? "200 OK" : "400 Bad Request")
                + "\r\nContent-Type: text/plain; charset=utf-8\r\nCache-Control: no-store\r\n"
                + "Content-Length: " + body.length + "\r\nConnection: close\r\n\r\n")
                .getBytes(StandardCharsets.US_ASCII));
        out.write(body);
        out.flush();
    }

    private static String randomString(int bytes) {
        byte[] random = new byte[bytes];
        RANDOM.nextBytes(random);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(random);
    }

    static String challenge(String verifier) {
        try {
            return Base64.getUrlEncoder().withoutPadding().encodeToString(
                    MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable.", ex);
        }
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private GoogleAuthorization() {
    }
}
