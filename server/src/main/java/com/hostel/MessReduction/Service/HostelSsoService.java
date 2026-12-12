package com.hostel.MessReduction.Service;

import com.hostel.MessReduction.CustomException.InvalidCredentialsException;
import com.hostel.MessReduction.DTO.ResDTO.AuthResponseDTO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class HostelSsoService {

    private static final Logger logger = LoggerFactory.getLogger(HostelSsoService.class);
    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final String SSO_DOMAIN_PREFIX = "HOSTEL_STUDENT_SSO";
    private static final long CODE_TTL_SECONDS = 60L;

    /** GCESHostel -> app staff handoff (see GCESHostel AppSsoSigner). */
    private static final String APP_SSO_V2_PREFIX = "GCES_APP_SSO_V2";
    private static final String AUDIENCE = "MESS_REDUCTION";
    /** A staff code may be retried after a position choice, so it lives a little longer. */
    private static final long STAFF_CODE_TTL_SECONDS = 120L;

    private final StudentAuthService studentAuthService;
    private final StaffAuthService staffAuthService;
    private final CentralIdentityService centralIdentityService;
    private final String ssoSecret;
    private final long timestampWindowSeconds;
    private final String frontendUrl;
    private final SecureRandom secureRandom = new SecureRandom();

    private final ConcurrentHashMap<String, Instant> usedNonces = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, SsoCodeEntry> ssoCodes = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, StaffCodeEntry> staffCodes = new ConcurrentHashMap<>();

    public HostelSsoService(
            StudentAuthService studentAuthService,
            StaffAuthService staffAuthService,
            CentralIdentityService centralIdentityService,
            @Value("${app.hostel.sso-secret:}") String ssoSecret,
            @Value("${app.hostel.sso-window-seconds:60}") long timestampWindowSeconds,
            @Value("${app.frontend.url:}") String frontendUrl) {
        this.studentAuthService = studentAuthService;
        this.staffAuthService = staffAuthService;
        this.centralIdentityService = centralIdentityService;
        this.ssoSecret = ssoSecret != null ? ssoSecret.trim() : "";
        this.timestampWindowSeconds = timestampWindowSeconds > 0 ? timestampWindowSeconds : 60L;
        this.frontendUrl = frontendUrl != null ? frontendUrl.trim().replaceAll("/+$", "") : "";
    }

    public boolean isConfigured() {
        return !ssoSecret.isEmpty();
    }

    /**
     * Verifies the signed HostelApp student SSO request, authenticates the student,
     * and returns a short-lived one-time code for frontend exchange.
     */
    public String verifyAndCreateSsoCode(String ts, String nonce, String regno, String sig) {
        if (!isConfigured()) {
            logger.error("Hostel Student SSO rejected: MESSREDUCTION_SSO_SECRET is not configured.");
            throw new SsoException("sso_not_configured", "Student SSO is not configured.");
        }

        if (isBlank(ts) || isBlank(nonce) || isBlank(regno) || isBlank(sig)) {
            logger.warn("Hostel Student SSO rejected: missing required parameters.");
            throw new SsoException("sso_invalid_request", "Missing required SSO parameters.");
        }

        String trimmedTs = ts.trim();
        String trimmedNonce = nonce.trim();
        String trimmedRegno = regno.trim();
        String trimmedSig = sig.trim().toLowerCase(Locale.ROOT);

        long tsEpoch;
        try {
            tsEpoch = Long.parseLong(trimmedTs);
        } catch (NumberFormatException e) {
            logger.warn("Hostel Student SSO rejected: non-numeric timestamp '{}'.", trimmedTs);
            throw new SsoException("sso_invalid_request", "Invalid SSO timestamp.");
        }

        Instant now = Instant.now();
        if (Math.abs(now.getEpochSecond() - tsEpoch) > timestampWindowSeconds) {
            logger.warn("Hostel Student SSO rejected: expired timestamp {} (now={}).", tsEpoch, now.getEpochSecond());
            throw new SsoException("sso_expired", "SSO request has expired.");
        }

        String expectedSig = computeSignature(ssoSecret, trimmedTs, trimmedNonce, trimmedRegno);
        if (!MessageDigest.isEqual(
                expectedSig.getBytes(StandardCharsets.UTF_8),
                trimmedSig.getBytes(StandardCharsets.UTF_8))) {
            logger.warn("Hostel Student SSO rejected: signature mismatch for regno '{}'.", trimmedRegno);
            throw new SsoException("sso_invalid_signature", "Invalid SSO signature.");
        }

        if (usedNonces.size() > 1000) {
            cleanupExpiredEntries();
        }
        Instant nonceExpiry = now.plusSeconds(timestampWindowSeconds * 2);
        if (usedNonces.putIfAbsent(trimmedNonce, nonceExpiry) != null) {
            logger.warn("Hostel Student SSO rejected: replayed nonce for regno '{}'.", trimmedRegno);
            throw new SsoException("sso_replay", "SSO request has already been used.");
        }

        AuthResponseDTO authResponse;
        try {
            authResponse = studentAuthService.loginBySsoIdentifier(trimmedRegno);
        } catch (InvalidCredentialsException e) {
            String msg = e.getMessage() != null ? e.getMessage().toLowerCase(Locale.ROOT) : "";
            String errorCode = msg.contains("disabled") ? "sso_account_disabled"
                    : msg.contains("first-time setup") ? "sso_setup_required" : "sso_user_not_found";
            throw new SsoException(errorCode, e.getMessage());
        }

        String code = generateOneTimeCode();
        ssoCodes.put(code, new SsoCodeEntry(authResponse, now.plusSeconds(CODE_TTL_SECONDS)));
        return code;
    }

    /**
     * Exchanges a short-lived one-time SSO code for the student's JWT AuthResponseDTO.
     */
    public AuthResponseDTO exchangeCode(String code) {
        if (isBlank(code)) {
            throw new InvalidCredentialsException("Invalid or expired SSO code.");
        }

        SsoCodeEntry entry = ssoCodes.remove(code.trim());
        if (entry == null || Instant.now().isAfter(entry.expiresAt())) {
            throw new InvalidCredentialsException("Invalid or expired SSO code.");
        }

        return entry.authResponse();
    }

    /**
     * Verifies a signed GCESHostel staff handoff (v2: audience MESS_REDUCTION, uid = GCESHostel
     * users.id) and returns a one-time code. The session itself is issued at exchange time so the
     * person can choose a position when they hold several.
     */
    public String verifyStaffHandoff(String ts, String nonce, String uid, String sig) {
        if (!isConfigured()) {
            logger.error("Hostel staff SSO rejected: MESSREDUCTION_SSO_SECRET is not configured.");
            throw new SsoException("sso_not_configured", "Staff SSO is not configured.");
        }
        if (isBlank(ts) || isBlank(nonce) || isBlank(uid) || isBlank(sig)) {
            throw new SsoException("sso_invalid_request", "Missing required SSO parameters.");
        }
        String trimmedTs = ts.trim();
        String trimmedNonce = nonce.trim();
        String trimmedUid = uid.trim();
        long tsEpoch;
        try {
            tsEpoch = Long.parseLong(trimmedTs);
        } catch (NumberFormatException e) {
            throw new SsoException("sso_invalid_request", "Invalid SSO timestamp.");
        }
        Instant now = Instant.now();
        if (Math.abs(now.getEpochSecond() - tsEpoch) > timestampWindowSeconds) {
            throw new SsoException("sso_expired", "SSO request has expired.");
        }
        String expected = computeAppSignature(ssoSecret, AUDIENCE, trimmedTs, trimmedNonce, trimmedUid);
        if (!MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                sig.trim().toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8))) {
            logger.warn("Hostel staff SSO rejected: signature mismatch for uid '{}'.", trimmedUid);
            throw new SsoException("sso_invalid_signature", "Invalid SSO signature.");
        }
        if (usedNonces.size() > 1000) {
            cleanupExpiredEntries();
        }
        if (usedNonces.putIfAbsent("staff:" + trimmedNonce, now.plusSeconds(timestampWindowSeconds * 2)) != null) {
            throw new SsoException("sso_replay", "SSO request has already been used.");
        }
        CentralIdentityService.CentralUser user = centralIdentityService.findById(trimmedUid).orElse(null);
        if (user == null || !user.staff()) {
            throw new SsoException("sso_user_not_found", "Staff account not found.");
        }
        if (CentralIdentityService.accountBlockReason(user) != null) {
            throw new SsoException("sso_account_disabled", CentralIdentityService.accountBlockReason(user));
        }
        String code = generateOneTimeCode();
        staffCodes.put(code, new StaffCodeEntry(trimmedUid, now.plusSeconds(STAFF_CODE_TTL_SECONDS)));
        return code;
    }

    /** Audience of a student session requested by the GCESHostel server for the GCES Hostel app. */
    static final String AUDIENCE_STUDENT_APP = "MESS_REDUCTION_STUDENT_APP";

    /**
     * Issues a student session for the GCES Hostel app, requested server to server by the
     * GCESHostel server for the student signed in there (v2 signature, audience
     * MESS_REDUCTION_STUDENT_APP, uid = GCESHostel users.id). The usual student checks apply:
     * a student account, enabled and set up; every later request is checked again against
     * the central account.
     */
    public AuthResponseDTO issueStudentAppSession(String ts, String nonce, String uid, String sig) {
        if (!isConfigured()) {
            throw new SsoException("sso_not_configured", "Student SSO is not configured.");
        }
        if (isBlank(ts) || isBlank(nonce) || isBlank(uid) || isBlank(sig)) {
            throw new SsoException("sso_invalid_request", "Missing required SSO parameters.");
        }
        String trimmedTs = ts.trim();
        String trimmedNonce = nonce.trim();
        String trimmedUid = uid.trim();
        long tsEpoch;
        try {
            tsEpoch = Long.parseLong(trimmedTs);
        } catch (NumberFormatException e) {
            throw new SsoException("sso_invalid_request", "Invalid SSO timestamp.");
        }
        Instant now = Instant.now();
        if (Math.abs(now.getEpochSecond() - tsEpoch) > timestampWindowSeconds) {
            throw new SsoException("sso_expired", "SSO request has expired.");
        }
        String expected = computeAppSignature(ssoSecret, AUDIENCE_STUDENT_APP, trimmedTs, trimmedNonce, trimmedUid);
        if (!MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                sig.trim().toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8))) {
            logger.warn("Student app session rejected: signature mismatch for uid '{}'.", trimmedUid);
            throw new SsoException("sso_invalid_signature", "Invalid SSO signature.");
        }
        if (usedNonces.size() > 1000) {
            cleanupExpiredEntries();
        }
        if (usedNonces.putIfAbsent("app:" + trimmedNonce, now.plusSeconds(timestampWindowSeconds * 2)) != null) {
            throw new SsoException("sso_replay", "SSO request has already been used.");
        }
        try {
            return studentAuthService.loginBySsoIdentifier(trimmedUid);
        } catch (InvalidCredentialsException e) {
            String msg = e.getMessage() != null ? e.getMessage().toLowerCase(Locale.ROOT) : "";
            String errorCode = msg.contains("disabled") ? "sso_account_disabled"
                    : msg.contains("first-time setup") ? "sso_setup_required"
                    : msg.contains("only student") ? "sso_not_student" : "sso_user_not_found";
            throw new SsoException(errorCode, e.getMessage());
        }
    }

    /**
     * Exchanges a staff SSO code for a staff session. When the person must choose a position
     * (409 CHOOSE_POSITION) the code stays valid until it expires so the choice can be sent.
     */
    public com.hostel.MessReduction.DTO.ResDTO.StaffLoginResDTO exchangeStaffCode(
            String code, com.hostel.MessReduction.Entity.Role role, String position) {
        if (isBlank(code)) {
            throw new InvalidCredentialsException("Invalid or expired SSO code.");
        }
        String key = code.trim();
        StaffCodeEntry entry = staffCodes.get(key);
        if (entry == null || Instant.now().isAfter(entry.expiresAt())) {
            staffCodes.remove(key);
            throw new InvalidCredentialsException("Invalid or expired SSO code.");
        }
        CentralIdentityService.CentralUser user = centralIdentityService.findById(entry.userId())
                .orElseThrow(() -> new InvalidCredentialsException("Staff account not found."));
        com.hostel.MessReduction.DTO.ResDTO.StaffLoginResDTO result = staffAuthService.issueSession(user, role, position);
        if (!staffCodes.remove(key, entry)) {
            throw new InvalidCredentialsException("Invalid or expired SSO code.");
        }
        return result;
    }

    public String buildFrontendRedirectUrl(String pathWithQuery) {
        if (frontendUrl.isEmpty()) {
            return pathWithQuery;
        }
        return frontendUrl + pathWithQuery;
    }

    @Scheduled(fixedDelay = 60_000)
    public void cleanupExpiredEntries() {
        Instant now = Instant.now();
        usedNonces.entrySet().removeIf(entry -> now.isAfter(entry.getValue()));
        ssoCodes.entrySet().removeIf(entry -> now.isAfter(entry.getValue().expiresAt()));
        staffCodes.entrySet().removeIf(entry -> now.isAfter(entry.getValue().expiresAt()));
    }

    /** HMAC-SHA256 over "GCES_APP_SSO_V2\n{audience}\n{ts}\n{nonce}\n{uid}", lowercase hex. */
    static String computeAppSignature(String secret, String audience, String ts, String nonce, String uid) {
        return hmacHex(secret, APP_SSO_V2_PREFIX + "\n" + audience + "\n" + ts + "\n" + nonce + "\n" + uid);
    }

    static String computeSignature(String secret, String ts, String nonce, String regno) {
        return hmacHex(secret, SSO_DOMAIN_PREFIX + "\n" + ts + "\n" + nonce + "\n" + regno);
    }

    private static String hmacHex(String secret, String canonical) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), HMAC_ALGORITHM));
            byte[] raw = mac.doFinal(canonical.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(raw.length * 2);
            for (byte b : raw) {
                hex.append(String.format("%02x", b & 0xff));
            }
            return hex.toString();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Failed to compute HMAC-SHA256 signature", e);
        }
    }

    private String generateOneTimeCode() {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    private record SsoCodeEntry(AuthResponseDTO authResponse, Instant expiresAt) {
    }

    private record StaffCodeEntry(String userId, Instant expiresAt) {
    }

    public static class SsoException extends RuntimeException {
        private final String errorCode;

        public SsoException(String errorCode, String message) {
            super(message);
            this.errorCode = errorCode;
        }

        public String getErrorCode() {
            return errorCode;
        }
    }
}
