package com.hostel.MessReduction.Service;

import com.hostel.MessReduction.CustomException.InvalidCredentialsException;
import com.hostel.MessReduction.DTO.ResDTO.AuthResponseDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class HostelSsoServiceTest {

    private static final String SECRET = "test_shared_secret_at_least_32_bytes_long";

    @Mock
    private StudentAuthService studentAuthService;
    @Mock
    private StaffAuthService staffAuthService;
    @Mock
    private CentralIdentityService centralIdentityService;

    private HostelSsoService ssoService;
    private AuthResponseDTO sampleResponse;

    @BeforeEach
    void setUp() {
        ssoService = new HostelSsoService(studentAuthService, staffAuthService, centralIdentityService, SECRET, 60L, "");
        sampleResponse = new AuthResponseDTO("jwt-token-123", 1L, "Alice", "730421104001", "21CS001", false);
    }

    @Test
    void testVerifyAndExchange_Success_SingleUse() {
        String ts = String.valueOf(Instant.now().getEpochSecond());
        String nonce = "unique-nonce-1";
        String regno = "730421104001";
        String sig = HostelSsoService.computeSignature(SECRET, ts, nonce, regno);

        when(studentAuthService.loginBySsoIdentifier(regno)).thenReturn(sampleResponse);

        String code = ssoService.verifyAndCreateSsoCode(ts, nonce, regno, sig);
        assertNotNull(code);
        assertFalse(code.isBlank());

        AuthResponseDTO exchanged = ssoService.exchangeCode(code);
        assertEquals("jwt-token-123", exchanged.getToken());
        assertEquals("730421104001", exchanged.getRegisterNo());

        // Second exchange of the same code must fail
        assertThrows(InvalidCredentialsException.class, () -> ssoService.exchangeCode(code));
    }

    @Test
    void testVerify_NotConfigured() {
        HostelSsoService unconfigured = new HostelSsoService(studentAuthService, staffAuthService, centralIdentityService, "", 60L, "");
        HostelSsoService.SsoException ex = assertThrows(
                HostelSsoService.SsoException.class,
                () -> unconfigured.verifyAndCreateSsoCode("123", "n", "730421104001", "sig")
        );
        assertEquals("sso_not_configured", ex.getErrorCode());
    }

    @Test
    void testVerify_MissingOrInvalidParams() {
        HostelSsoService.SsoException missingEx = assertThrows(
                HostelSsoService.SsoException.class,
                () -> ssoService.verifyAndCreateSsoCode("", "n", "730421104001", "sig")
        );
        assertEquals("sso_invalid_request", missingEx.getErrorCode());

        HostelSsoService.SsoException badTsEx = assertThrows(
                HostelSsoService.SsoException.class,
                () -> ssoService.verifyAndCreateSsoCode("not-a-number", "n", "730421104001", "sig")
        );
        assertEquals("sso_invalid_request", badTsEx.getErrorCode());
    }

    @Test
    void testVerify_ExpiredTimestamp() {
        String expiredTs = String.valueOf(Instant.now().getEpochSecond() - 120);
        String nonce = "unique-nonce-expired";
        String regno = "730421104001";
        String sig = HostelSsoService.computeSignature(SECRET, expiredTs, nonce, regno);

        HostelSsoService.SsoException ex = assertThrows(
                HostelSsoService.SsoException.class,
                () -> ssoService.verifyAndCreateSsoCode(expiredTs, nonce, regno, sig)
        );
        assertEquals("sso_expired", ex.getErrorCode());
        verifyNoInteractions(studentAuthService);
    }

    @Test
    void testVerify_InvalidSignature() {
        String ts = String.valueOf(Instant.now().getEpochSecond());
        HostelSsoService.SsoException ex = assertThrows(
                HostelSsoService.SsoException.class,
                () -> ssoService.verifyAndCreateSsoCode(ts, "nonce-bad-sig", "730421104001", "deadbeef")
        );
        assertEquals("sso_invalid_signature", ex.getErrorCode());
        verifyNoInteractions(studentAuthService);
    }

    @Test
    void testVerify_NonceReplayRejected() {
        String ts = String.valueOf(Instant.now().getEpochSecond());
        String nonce = "replayed-nonce";
        String regno = "730421104001";
        String sig = HostelSsoService.computeSignature(SECRET, ts, nonce, regno);

        when(studentAuthService.loginBySsoIdentifier(regno)).thenReturn(sampleResponse);

        ssoService.verifyAndCreateSsoCode(ts, nonce, regno, sig);

        HostelSsoService.SsoException ex = assertThrows(
                HostelSsoService.SsoException.class,
                () -> ssoService.verifyAndCreateSsoCode(ts, nonce, regno, sig)
        );
        assertEquals("sso_replay", ex.getErrorCode());
    }

    @Test
    void testVerify_DisabledAccountMapped() {
        String ts = String.valueOf(Instant.now().getEpochSecond());
        String nonce = "nonce-disabled";
        String regno = "730421104001";
        String sig = HostelSsoService.computeSignature(SECRET, ts, nonce, regno);

        when(studentAuthService.loginBySsoIdentifier(regno))
                .thenThrow(new InvalidCredentialsException("Your hostel account is currently disabled."));

        HostelSsoService.SsoException ex = assertThrows(
                HostelSsoService.SsoException.class,
                () -> ssoService.verifyAndCreateSsoCode(ts, nonce, regno, sig)
        );
        assertEquals("sso_account_disabled", ex.getErrorCode());
    }

    @Test
    void testBuildFrontendRedirectUrl() {
        assertEquals("/sso-callback?code=abc", ssoService.buildFrontendRedirectUrl("/sso-callback?code=abc"));

        HostelSsoService withBase = new HostelSsoService(studentAuthService, staffAuthService, centralIdentityService, SECRET, 60L, "https://mess.gces.net.in/");
        assertEquals("https://mess.gces.net.in/sso-callback?code=abc",
                withBase.buildFrontendRedirectUrl("/sso-callback?code=abc"));
    }

    private static CentralIdentityService.CentralUser staffUser(boolean enabled) {
        return new CentralIdentityService.CentralUser("STF012", "A. Kumar", null, null, "$2a$hash", "NONE",
                enabled, null, null, true, false, true, null, null, null);
    }

    @Test
    void staffHandoff_validSignature_codeExchangedOnceForSession() {
        String ts = String.valueOf(Instant.now().getEpochSecond());
        String sig = HostelSsoService.computeAppSignature(SECRET, "MESS_REDUCTION", ts, "n-staff-1", "STF012");
        when(centralIdentityService.findById("STF012")).thenReturn(java.util.Optional.of(staffUser(true)));
        var session = new com.hostel.MessReduction.DTO.ResDTO.StaffLoginResDTO("jwt", "warden3",
                com.hostel.MessReduction.Entity.Role.Warden);
        when(staffAuthService.issueSession(any(), isNull(), isNull())).thenReturn(session);

        String code = ssoService.verifyStaffHandoff(ts, "n-staff-1", "STF012", sig);
        assertEquals("jwt", ssoService.exchangeStaffCode(code, null, null).getToken());
        assertThrows(InvalidCredentialsException.class, () -> ssoService.exchangeStaffCode(code, null, null));
    }

    @Test
    void staffHandoff_positionChoiceKeepsCodeUsable() {
        String ts = String.valueOf(Instant.now().getEpochSecond());
        String sig = HostelSsoService.computeAppSignature(SECRET, "MESS_REDUCTION", ts, "n-staff-2", "STF012");
        when(centralIdentityService.findById("STF012")).thenReturn(java.util.Optional.of(staffUser(true)));
        var session = new com.hostel.MessReduction.DTO.ResDTO.StaffLoginResDTO("jwt-2", "warden3",
                com.hostel.MessReduction.Entity.Role.Warden);
        doThrow(new com.hostel.MessReduction.CustomException.PositionChoiceRequiredException("choose", java.util.List.of()))
                .when(staffAuthService).issueSession(any(), isNull(), isNull());
        doReturn(session).when(staffAuthService).issueSession(any(), isNull(), eq("warden3"));

        String code = ssoService.verifyStaffHandoff(ts, "n-staff-2", "STF012", sig);
        assertThrows(com.hostel.MessReduction.CustomException.PositionChoiceRequiredException.class,
                () -> ssoService.exchangeStaffCode(code, null, null));
        assertEquals("jwt-2", ssoService.exchangeStaffCode(code, null, "warden3").getToken());
    }

    @Test
    void staffHandoff_rejectsStudentSignatureFormatWrongAudienceReplayAndDisabled() {
        String ts = String.valueOf(Instant.now().getEpochSecond());
        // v1 student signature must not be accepted as a staff handoff
        String studentSig = HostelSsoService.computeSignature(SECRET, ts, "n-3", "STF012");
        assertEquals("sso_invalid_signature", assertThrows(HostelSsoService.SsoException.class,
                () -> ssoService.verifyStaffHandoff(ts, "n-3", "STF012", studentSig)).getErrorCode());
        // a handoff signed for Outpass must not open MessReduction
        String outpassSig = HostelSsoService.computeAppSignature(SECRET, "OUTPASS", ts, "n-4", "STF012");
        assertEquals("sso_invalid_signature", assertThrows(HostelSsoService.SsoException.class,
                () -> ssoService.verifyStaffHandoff(ts, "n-4", "STF012", outpassSig)).getErrorCode());

        when(centralIdentityService.findById("STF012")).thenReturn(java.util.Optional.of(staffUser(true)));
        String sig = HostelSsoService.computeAppSignature(SECRET, "MESS_REDUCTION", ts, "n-5", "STF012");
        ssoService.verifyStaffHandoff(ts, "n-5", "STF012", sig);
        assertEquals("sso_replay", assertThrows(HostelSsoService.SsoException.class,
                () -> ssoService.verifyStaffHandoff(ts, "n-5", "STF012", sig)).getErrorCode());

        when(centralIdentityService.findById("STF012")).thenReturn(java.util.Optional.of(staffUser(false)));
        String sig6 = HostelSsoService.computeAppSignature(SECRET, "MESS_REDUCTION", ts, "n-6", "STF012");
        assertEquals("sso_account_disabled", assertThrows(HostelSsoService.SsoException.class,
                () -> ssoService.verifyStaffHandoff(ts, "n-6", "STF012", sig6)).getErrorCode());
    }

    /** Known-answer vector shared with GCESHostel (AppSsoSigner) and Outpass (hostelSso.js). */
    @Test
    void appSignature_knownAnswer() {
        assertEquals(KNOWN_ANSWER_SIG, HostelSsoService.computeAppSignature(
                "0123456789abcdef0123456789abcdef", "MESS_REDUCTION", "1700000000", "nonce-1", "STF012"));
    }

    static final String KNOWN_ANSWER_SIG = "69b3fd5ed417ea680db905ce17e657c19d55b5b889519732bfb59f3d0edac038";
}
