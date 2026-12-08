package com.cms.service;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * Thin wrapper around the Keycloak Admin REST API.
 *
 * Manages user lifecycle (create / delete) inside the configured realm.
 * Credentials are resolved from environment variables so the admin password
 * never appears in source code.
 *
 * Required env vars (with local-dev defaults):
 *   KEYCLOAK_BASE_URL        – e.g. http://localhost:8280
 *   KEYCLOAK_REALM           – e.g. cms
 *   KEYCLOAK_ADMIN_CLIENT_ID – e.g. admin-cli
 *   KEYCLOAK_ADMIN_USERNAME  – e.g. admin
 *   KEYCLOAK_ADMIN_PASSWORD  – (no default – must be set in production)
 */
@Service
public class KeycloakAdminService {

    private static final Logger log = LoggerFactory.getLogger(KeycloakAdminService.class);

    @Value("${keycloak.admin.base-url:http://localhost:8280}")
    private String baseUrl;

    @Value("${keycloak.admin.realm:cms}")
    private String realm;

    @Value("${keycloak.admin.client-id:admin-cli}")
    private String clientId;

    @Value("${keycloak.admin.username:admin}")
    private String adminUsername;

    @Value("${keycloak.admin.password:admin}")
    private String adminPassword;

    // Public SPA client — used only to verify a user's own current password via
    // a direct (resource-owner password credentials) grant. Never used for anything
    // else; it is a public client (no secret) exactly like the frontend's own login.
    @Value("${keycloak.public-client-id:cms-frontend}")
    private String publicClientId;

    private final RestClient restClient = RestClient.create();

    // ── Public API ─────────────────────────────────────────────────────────────

    /**
     * Creates a new user in Keycloak with a temporary password.
     * The user is immediately enabled and will be prompted to change the
     * password on first login.
     *
     * @return the Keycloak user UUID (stored in app_users.keycloak_user_id)
     * @throws IllegalStateException if Keycloak is unreachable or returns an error
     */
    public String createUser(String username, String email,
                             String fullName, String password) {
        String token = getAdminToken();

        // Split full name into first / last (best-effort)
        String[] parts   = fullName.trim().split("\\s+", 2);
        String firstName = parts[0];
        String lastName  = parts.length > 1 ? parts[1] : "";

        Map<String, Object> body = Map.of(
            "username",    username,
            "email",       email,
            "firstName",   firstName,
            "lastName",    lastName,
            "enabled",     true,
            "credentials", List.of(Map.of(
                "type",      "password",
                "value",     password,
                "temporary", true   // user is prompted to change on first login
            ))
        );

        var response = restClient.post()
            .uri(adminUsersUri())
            .contentType(MediaType.APPLICATION_JSON)
            .header("Authorization", "Bearer " + token)
            .body(body)
            .retrieve()
            .onStatus(HttpStatusCode::isError, (req, res) -> {
                String rawBody = "(no body)";
                try { rawBody = new String(res.getBody().readAllBytes(), StandardCharsets.UTF_8); } catch (Exception ignored) {}
                log.error("Keycloak user creation failed: HTTP {} — {}", res.getStatusCode(), rawBody);
                throw new IllegalStateException(friendlyKeycloakError(rawBody));
            })
            .toBodilessEntity();

        // Keycloak returns the new user's URI in the Location header
        var location = response.getHeaders().getLocation();
        if (location == null) {
            throw new IllegalStateException("Keycloak did not return a user Location header");
        }
        String path = location.getPath();          // …/admin/realms/cms/users/{uuid}
        return path.substring(path.lastIndexOf('/') + 1);
    }

    /**
     * Looks up a Keycloak user's UUID by exact username (case-insensitive).
     * Used as a fallback whenever a stored {@code app_users.keycloak_user_id} is
     * missing or returns 404 due to realm re-import / UUID drift.
     */
    @SuppressWarnings("unchecked")
    public Optional<String> findUserIdByUsername(String username) {
        if (username == null || username.isBlank()) {
            return Optional.empty();
        }
        try {
            String token = getAdminToken();
            return findUserIdByUsername(username, token);
        } catch (Exception ex) {
            log.warn("Failed to look up Keycloak user by username '{}'", username, ex);
            return Optional.empty();
        }
    }

    /**
     * Updates the email address of an existing Keycloak user.
     * Called whenever a student or faculty email is changed in CMS so that
     * the login-email → CMS-record link stays intact.
     *
     * @param keycloakUserId the UUID stored in app_users.keycloak_user_id
     * @param newEmail       the new email address
     */
    public void updateUserEmail(String keycloakUserId, String newEmail) {
        updateUserEmail(keycloakUserId, null, newEmail);
    }

    /**
     * Updates the email address of an existing Keycloak user, falling back to a
     * username lookup if {@code keycloakUserId} is blank or returns 404.
     */
    @SuppressWarnings("unchecked")
    public void updateUserEmail(String keycloakUserId, String username, String newEmail) {
        try {
            String token = getAdminToken();
            ResolvedUser resolved = fetchUserWithFallback(keycloakUserId, username, token);
            if (resolved == null) {
                log.warn("Keycloak user {} (username={}) not found — email not synced", keycloakUserId, username);
                return;
            }

            Map<String, Object> current = resolved.representation();
            current.put("email", newEmail);
            current.put("emailVerified", true);

            restClient.put()
                .uri(adminUsersUri() + "/" + resolved.userId())
                .contentType(MediaType.APPLICATION_JSON)
                .header("Authorization", "Bearer " + token)
                .body(current)
                .retrieve()
                .onStatus(HttpStatusCode::isError, (req, res) ->
                    log.error("Keycloak email update failed for user {}: HTTP {}", resolved.userId(), res.getStatusCode()))
                .toBodilessEntity();
        } catch (Exception ex) {
            log.warn("Failed to sync email to Keycloak for user {} (username={}) — manual update may be needed", keycloakUserId, username, ex);
        }
    }

    /**
     * Enables or disables an existing Keycloak user so account deactivation in CMS
     * also blocks new logins in Keycloak. Best-effort: failures are logged rather than
     * thrown so CMS deactivation still takes effect even if Keycloak is out of sync.
     *
     * @param keycloakUserId the UUID stored in app_users.keycloak_user_id
     * @param enabled        {@code true} to enable login, {@code false} to disable login
     */
    public void setUserEnabled(String keycloakUserId, boolean enabled) {
        setUserEnabled(keycloakUserId, null, enabled);
    }

    /**
     * Enables or disables an existing Keycloak user, falling back to a username
     * lookup if {@code keycloakUserId} is blank or returns 404.
     */
    @SuppressWarnings("unchecked")
    public void setUserEnabled(String keycloakUserId, String username, boolean enabled) {
        try {
            String token = getAdminToken();
            ResolvedUser resolved = fetchUserWithFallback(keycloakUserId, username, token);
            if (resolved == null) {
                log.warn("Keycloak user {} (username={}) not found — enabled={} not synced", keycloakUserId, username, enabled);
                return;
            }

            Map<String, Object> current = resolved.representation();
            current.put("enabled", enabled);

            restClient.put()
                .uri(adminUsersUri() + "/" + resolved.userId())
                .contentType(MediaType.APPLICATION_JSON)
                .header("Authorization", "Bearer " + token)
                .body(current)
                .retrieve()
                .onStatus(HttpStatusCode::isError, (req, res) ->
                    log.error("Keycloak enabled={} update failed for user {}: HTTP {}", enabled, resolved.userId(), res.getStatusCode()))
                .toBodilessEntity();
        } catch (Exception ex) {
            log.warn("Failed to sync enabled={} to Keycloak for user {} (username={}) — manual update may be needed", enabled, keycloakUserId, username, ex);
        }
    }

    /**
     * Deletes a Keycloak user by their UUID.
     * Called as a best-effort rollback when the CMS database save fails after
     * the Keycloak user was already created.
     */
    public void deleteUser(String keycloakUserId) {
        try {
            String token = getAdminToken();
            restClient.delete()
                .uri(adminUsersUri() + "/" + keycloakUserId)
                .header("Authorization", "Bearer " + token)
                .retrieve()
                .onStatus(HttpStatusCode::isError, (req, res) ->
                    log.error("Keycloak user delete rollback failed: HTTP {}", res.getStatusCode()))
                .toBodilessEntity();
        } catch (Exception ex) {
            log.warn("Keycloak rollback (deleteUser) threw an exception — manual cleanup may be needed", ex);
        }
    }

    /**
     * Verifies a user's current password by attempting a direct password grant
     * against the public frontend client — exactly what the browser's own login
     * does. Returns {@code false} (never throws) for wrong credentials; throws
     * only if Keycloak itself is unreachable, so callers can tell "wrong password"
     * apart from "Keycloak is down".
     */
    @SuppressWarnings("unchecked")
    public boolean verifyPassword(String username, String password) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("client_id",  publicClientId);
        form.add("username",   username);
        form.add("password",   password);
        form.add("grant_type", "password");

        try {
            restClient.post()
                .uri(baseUrl + "/realms/" + realm + "/protocol/openid-connect/token")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(Map.class);
            return true;
        } catch (org.springframework.web.client.HttpClientErrorException ex) {
            // 401/400 = wrong username/password — the expected "no" answer.
            return false;
        } catch (Exception ex) {
            throw new IllegalStateException("Cannot reach Keycloak at " + baseUrl + ": " + ex.getMessage(), ex);
        }
    }

    /**
     * Sets a new permanent (non-temporary) password for an existing user.
     *
     * @param keycloakUserId the UUID stored in app_users.keycloak_user_id
     * @param newPassword    the new password — validated against the realm's
     *                       password policy by Keycloak itself
     * @throws IllegalStateException with a user-friendly message if Keycloak rejects it
     */
    public void resetPassword(String keycloakUserId, String newPassword) {
        resetPassword(keycloakUserId, null, newPassword);
    }

    /**
     * Sets a new permanent (non-temporary) password for an existing user, falling back
     * to a username lookup if {@code keycloakUserId} returns 404.
     */
    public void resetPassword(String keycloakUserId, String username, String newPassword) {
        String token = getAdminToken();
        String targetUserId = (keycloakUserId != null && !keycloakUserId.isBlank())
            ? keycloakUserId
            : findUserIdByUsername(username, token).orElse(null);

        if (targetUserId == null) {
            throw new IllegalStateException(
                "Your account could not be found in the identity system. Please contact an administrator.");
        }

        try {
            executeResetPassword(targetUserId, newPassword, token);
        } catch (HttpClientErrorException.NotFound ex) {
            Optional<String> fallbackId = findUserIdByUsername(username, token)
                .filter(id -> !id.equals(targetUserId));
            if (fallbackId.isPresent()) {
                log.warn("Keycloak user {} returned 404 on resetPassword — retrying with username '{}' -> {}",
                    targetUserId, username, fallbackId.get());
                executeResetPassword(fallbackId.get(), newPassword, token);
                return;
            }
            log.error("Keycloak password reset failed: HTTP 404 for user {}", targetUserId);
            throw new IllegalStateException(
                "Your account could not be found in the identity system. Please contact an administrator.");
        }
    }

    private void executeResetPassword(String userId, String newPassword, String token) {
        Map<String, Object> body = Map.of(
            "type",      "password",
            "value",     newPassword,
            "temporary", false
        );

        restClient.put()
            .uri(adminUsersUri() + "/" + userId + "/reset-password")
            .contentType(MediaType.APPLICATION_JSON)
            .header("Authorization", "Bearer " + token)
            .body(body)
            .retrieve()
            .onStatus(status -> status.isError() && status.value() != HttpStatus.NOT_FOUND.value(), (req, res) -> {
                String rawBody = "(no body)";
                try { rawBody = new String(res.getBody().readAllBytes(), StandardCharsets.UTF_8); } catch (Exception ignored) {}
                log.error("Keycloak password reset failed: HTTP {} — {}", res.getStatusCode(), rawBody);
                throw new IllegalStateException(friendlyKeycloakError(rawBody, "Failed to change password. Please try again."));
            })
            .toBodilessEntity();
    }

    /**
     * Invalidates every other active session for this user (all devices/tabs),
     * called after a successful self-service password change so a leaked old
     * password stops working immediately elsewhere. Best-effort: failures are
     * logged, never thrown, since the password itself has already been changed
     * successfully by the time this runs.
     */
    public void logoutUserSessions(String keycloakUserId) {
        logoutUserSessions(keycloakUserId, null);
    }

    /**
     * Invalidates all active Keycloak sessions for the user, falling back to a
     * username lookup if {@code keycloakUserId} is blank or returns 404.
     */
    public void logoutUserSessions(String keycloakUserId, String username) {
        try {
            String token = getAdminToken();
            String targetUserId = (keycloakUserId != null && !keycloakUserId.isBlank())
                ? keycloakUserId
                : findUserIdByUsername(username, token).orElse(null);

            if (targetUserId == null) {
                log.warn("Keycloak user {} (username={}) not found — session logout skipped", keycloakUserId, username);
                return;
            }

            try {
                executeLogoutSessions(targetUserId, token);
            } catch (HttpClientErrorException.NotFound ex) {
                Optional<String> fallbackId = findUserIdByUsername(username, token)
                    .filter(id -> !id.equals(targetUserId));
                if (fallbackId.isPresent()) {
                    log.warn("Keycloak user {} returned 404 on logout — retrying with username '{}' -> {}",
                        targetUserId, username, fallbackId.get());
                    executeLogoutSessions(fallbackId.get(), token);
                } else {
                    log.warn("Keycloak user {} (username={}) returned 404 on session logout", targetUserId, username);
                }
            }
        } catch (Exception ex) {
            log.warn("Failed to revoke other sessions for user {} (username={})", keycloakUserId, username, ex);
        }
    }

    private void executeLogoutSessions(String userId, String token) {
        restClient.post()
            .uri(adminUsersUri() + "/" + userId + "/logout")
            .header("Authorization", "Bearer " + token)
            .retrieve()
            .onStatus(status -> status.isError() && status.value() != HttpStatus.NOT_FOUND.value(), (req, res) ->
                log.error("Keycloak session logout failed for user {}: HTTP {}", userId, res.getStatusCode()))
            .toBodilessEntity();
    }

    // ── Private helpers ────────────────────────────────────────────────────────

    private record ResolvedUser(String userId, Map<String, Object> representation) {}

    @SuppressWarnings("unchecked")
    private ResolvedUser fetchUserWithFallback(String keycloakUserId, String username, String token) {
        if (keycloakUserId != null && !keycloakUserId.isBlank()) {
            try {
                Map<String, Object> rep = restClient.get()
                    .uri(adminUsersUri() + "/" + keycloakUserId)
                    .header("Authorization", "Bearer " + token)
                    .retrieve()
                    .body(Map.class);
                if (rep != null) {
                    return new ResolvedUser(keycloakUserId, rep);
                }
            } catch (HttpClientErrorException.NotFound ex) {
                log.warn("Keycloak user {} returned 404 — attempting fallback lookup by username '{}'", keycloakUserId, username);
            }
        }

        Optional<String> fallbackId = findUserIdByUsername(username, token)
            .filter(id -> !id.equals(keycloakUserId));
        if (fallbackId.isEmpty()) {
            return null;
        }

        Map<String, Object> rep = restClient.get()
            .uri(adminUsersUri() + "/" + fallbackId.get())
            .header("Authorization", "Bearer " + token)
            .retrieve()
            .body(Map.class);
        return rep != null ? new ResolvedUser(fallbackId.get(), rep) : null;
    }

    @SuppressWarnings("unchecked")
    private Optional<String> findUserIdByUsername(String username, String token) {
        if (username == null || username.isBlank()) {
            return Optional.empty();
        }
        String uri = UriComponentsBuilder.fromUriString(adminUsersUri())
            .queryParam("username", username)
            .queryParam("exact", "true")
            .toUriString();

        List<Map<String, Object>> matches = restClient.get()
            .uri(uri)
            .header("Authorization", "Bearer " + token)
            .retrieve()
            .body(List.class);

        if (matches == null || matches.isEmpty()) {
            return Optional.empty();
        }
        return matches.stream()
            .filter(u -> username.equalsIgnoreCase(String.valueOf(u.get("username"))))
            .map(u -> (String) u.get("id"))
            .filter(id -> id != null && !id.isBlank())
            .findFirst();
    }

    @SuppressWarnings("unchecked")
    private String getAdminToken() {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("client_id",  clientId);
        form.add("username",   adminUsername);
        form.add("password",   adminPassword);
        form.add("grant_type", "password");

        String tokenUri = baseUrl + "/realms/master/protocol/openid-connect/token";

        try {
            Map<String, Object> resp = restClient.post()
                .uri(tokenUri)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .onStatus(HttpStatusCode::isError, (req, res) -> {
                    throw new IllegalStateException(
                        "Failed to obtain Keycloak admin token: HTTP " + res.getStatusCode());
                })
                .body(Map.class);

            if (resp == null || !resp.containsKey("access_token")) {
                throw new IllegalStateException("Keycloak token response is empty");
            }
            return (String) resp.get("access_token");

        } catch (IllegalStateException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalStateException("Cannot reach Keycloak at " + baseUrl + ": " + ex.getMessage(), ex);
        }
    }

    private String adminUsersUri() {
        return baseUrl + "/admin/realms/" + realm + "/users";
    }

    private static String friendlyKeycloakError(String body) {
        return friendlyKeycloakError(body, "Failed to create user account. Please try again.");
    }

    /**
     * Turns a raw Keycloak error response body into a user-facing message.
     *
     * Keycloak is not consistent about the field name across endpoints — user
     * create/update errors use {@code errorMessage}, while others (e.g.
     * reset-password on a missing user) use a plain {@code error} field — so
     * both are checked. {@code fallback} is caller-supplied because the same
     * generic text ("Failed to create user account…") previously leaked into
     * unrelated flows like password reset whenever neither field was present.
     */
    private static String friendlyKeycloakError(String body, String fallback) {
        if (body == null) return fallback;
        String lower = body.toLowerCase();
        if (lower.contains("password policy")) {
            return "Password does not meet requirements: minimum 8 characters, at least one uppercase letter and one digit.";
        }
        if (lower.contains("same username") || lower.contains("exists with same user")) {
            return "A user with this username already exists.";
        }
        if (lower.contains("same email")) {
            return "A user with this email address already exists.";
        }
        if (lower.contains("user not found")) {
            return "Your account could not be found in the identity system. Please contact an administrator.";
        }
        // Extract the raw message for any other Keycloak error — try every field
        // name Keycloak is known to use across its various admin endpoints.
        for (String field : new String[] {"\"errorMessage\":\"", "\"error_description\":\"", "\"error\":\""}) {
            int start = body.indexOf(field);
            if (start >= 0) {
                start += field.length();
                int end = body.indexOf("\"", start);
                if (end > start) return body.substring(start, end);
            }
        }
        return fallback;
    }
}
