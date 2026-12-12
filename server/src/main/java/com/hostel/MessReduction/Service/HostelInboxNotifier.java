package com.hostel.MessReduction.Service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.client.RestTemplate;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

/**
 * Sends a student's Mess Reduction notices to the GCES Hostel app (its inbox and
 * phone push), where students now use Mess Reduction.
 *
 * The call is made after the database commit, off the request thread, and is
 * signed with the shared single sign-on secret:
 *   X-Gces-Signature = hex(HMAC-SHA256(secret, "MR_STUDENT_NOTICE_V1\n" + ts + "\n" + body))
 * GCESHostel finds the student by register number and ignores anyone else. A
 * notice that cannot be delivered is logged; the notice in Mess Reduction stays.
 */
@Service
public class HostelInboxNotifier {

    static final String PREFIX = "MR_STUDENT_NOTICE_V1";
    private static final Logger log = LoggerFactory.getLogger(HostelInboxNotifier.class);

    private final RestTemplate restTemplate;
    private static final ObjectMapper objectMapper = new ObjectMapper();
    private final Executor executor;
    private final String apiUrl;
    private final String secret;

    public HostelInboxNotifier(RestTemplate restTemplate,
                               @Qualifier("pushNotificationExecutor") Executor executor,
                               @Value("${app.hostel.api-url:}") String apiUrl,
                               @Value("${app.hostel.sso-secret:}") String secret) {
        this.restTemplate = restTemplate;
        this.executor = executor;
        this.apiUrl = apiUrl == null ? "" : apiUrl.trim().replaceAll("/+$", "");
        this.secret = secret == null ? "" : secret.trim();
    }

    public boolean isConfigured() {
        return !apiUrl.isEmpty() && !secret.isEmpty();
    }

    /**
     * @param kind    APPROVED, REJECTED, OFFICE_VISIT, DELETED or another Mess Reduction type
     * @param message the same text the student sees in Mess Reduction
     */
    public void sendToStudent(String registerNo, String kind, String title, String message, Long formId) {
        if (!isConfigured() || registerNo == null || registerNo.isBlank() || message == null) return;
        Map<String, Object> notice = new LinkedHashMap<>();
        notice.put("registerNo", registerNo.trim());
        notice.put("kind", kind == null ? "UPDATE" : kind);
        notice.put("title", title == null ? "Mess Reduction" : title);
        notice.put("message", message);
        notice.put("formId", formId);
        Runnable send = () -> CompletableFuture.runAsync(() -> post(notice), executor);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    send.run();
                }
            });
        } else {
            send.run();
        }
    }

    private void post(Map<String, Object> notice) {
        try {
            String body = objectMapper.writeValueAsString(notice);
            String ts = String.valueOf(Instant.now().getEpochSecond());
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.set("X-Gces-Timestamp", ts);
            headers.set("X-Gces-Signature", sign(secret, ts, body));
            restTemplate.postForEntity(apiUrl + "/api/internal/mess-reduction/student-notice", new HttpEntity<>(body, headers), String.class);
        } catch (Exception e) {
            log.warn("Mess Reduction notice for form {} could not be sent to the GCES Hostel app: {}", notice.get("formId"), e.getMessage());
        }
    }

    static String sign(String secret, String ts, String body) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        byte[] out = mac.doFinal((PREFIX + "\n" + ts + "\n" + body).getBytes(StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder(out.length * 2);
        for (byte b : out) sb.append(String.format("%02x", b & 0xff));
        return sb.toString();
    }
}
