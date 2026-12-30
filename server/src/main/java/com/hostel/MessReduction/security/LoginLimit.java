package com.hostel.MessReduction.security;

import com.hostel.MessReduction.CustomException.InvalidCredentialsException;
import com.hostel.MessReduction.CustomException.TooManyLoginAttemptsException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Slows down password guessing. Wrong passwords are counted for five minutes: per account from
 * one address, and per account from anywhere. Students behind one college address never block
 * each other, because an address alone is never counted.
 */
@Component
public class LoginLimit {

    static final long WINDOW_MS = 5 * 60 * 1000L;
    static final int PER_ADDRESS = 8;
    static final int PER_ACCOUNT = 40;
    private static final int MAX_KEYS = 20_000;

    private record Failures(int count, long until) { }

    private final Map<String, Failures> failures = new ConcurrentHashMap<>();

    /** Runs the login, unless this account has had too many wrong passwords lately. */
    public <T> T guard(HttpServletRequest request, String account, Supplier<T> login) {
        String name = String.valueOf(account).trim().toLowerCase();
        String here = name + "|" + address(request);
        long now = System.currentTimeMillis();
        long until = Math.max(blockedUntil(here, PER_ADDRESS, now), blockedUntil(name, PER_ACCOUNT, now));
        if (until > now) throw new TooManyLoginAttemptsException((until - now + 999) / 1000);
        T result;
        try {
            result = login.get();
        } catch (InvalidCredentialsException e) {
            if (failures.size() >= MAX_KEYS) failures.values().removeIf(f -> f.until() <= now);
            for (String key : List.of(here, name)) {
                failures.merge(key, new Failures(1, now + WINDOW_MS),
                        (old, first) -> old.until() <= now ? first : new Failures(old.count() + 1, old.until()));
            }
            throw e;
        }
        failures.remove(here);
        return result;
    }

    private long blockedUntil(String key, int max, long now) {
        Failures f = failures.get(key);
        return f != null && f.until() > now && f.count() >= max ? f.until() : 0;
    }

    private static String address(HttpServletRequest request) {
        String cloudflare = request.getHeader("CF-Connecting-IP");
        return cloudflare == null || cloudflare.isBlank() ? String.valueOf(request.getRemoteAddr()) : cloudflare.trim();
    }
}
