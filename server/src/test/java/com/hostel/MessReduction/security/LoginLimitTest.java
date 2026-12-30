package com.hostel.MessReduction.security;

import com.hostel.MessReduction.CustomException.InvalidCredentialsException;
import com.hostel.MessReduction.CustomException.TooManyLoginAttemptsException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LoginLimitTest {

    private final LoginLimit limit = new LoginLimit();

    private String login(String account, String address, boolean correct) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("CF-Connecting-IP", address);
        return limit.guard(request, account, () -> {
            if (!correct) throw new InvalidCredentialsException("Invalid credentials.");
            return "ok";
        });
    }

    private void wrong(String account, String address) {
        assertThrows(InvalidCredentialsException.class, () -> login(account, address, false));
    }

    @Test
    void anAccountWaitsAfterEightWrongPasswordsAndNobodyElseDoes() {
        for (int i = 0; i < 8; i++) wrong("DW01", "wifi");
        TooManyLoginAttemptsException e = assertThrows(TooManyLoginAttemptsException.class, () -> login(" dw01 ", "wifi", true));
        assertTrue(e.getMessage().startsWith("Too many wrong passwords. Try again in 5 minutes"), e.getMessage());
        assertEquals("ok", login("WD01", "wifi", true));
        assertEquals("ok", login("DW01", "home", true));
    }

    @Test
    void aCorrectPasswordClearsTheCount() {
        for (int i = 0; i < 7; i++) wrong("830126104001", "wifi");
        assertEquals("ok", login("830126104001", "wifi", true));
        for (int i = 0; i < 7; i++) wrong("830126104001", "wifi");
        assertEquals("ok", login("830126104001", "wifi", true));
    }

    @Test
    void aWholeHostelOnOneAddressCanMistypeWithoutBlockingAnyone() {
        for (int i = 0; i < 500; i++) wrong("student" + i, "wifi");
        assertEquals("ok", login("student500", "wifi", true));
    }
}
