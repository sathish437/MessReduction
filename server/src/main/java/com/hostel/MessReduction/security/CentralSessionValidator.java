package com.hostel.MessReduction.security;

import com.hostel.MessReduction.Entity.StaffUsers;
import com.hostel.MessReduction.Service.CentralIdentityService;
import com.hostel.MessReduction.Service.StaffPositionService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Per-request check that a MessReduction session still matches the central
 * GCESHostel identity: the account is enabled and set up, the password has not
 * changed since sign-in, and (for staff) the person still holds the position.
 *
 * Results are cached for a short time so a disable, password change or
 * responsibility revoke in GCES Office takes effect within CACHE_MILLIS.
 */
@Component
@RequiredArgsConstructor
public class CentralSessionValidator {

    static final long CACHE_MILLIS = 30_000;

    private final CentralIdentityService centralIdentityService;

    private record Entry(boolean valid, long at) {}

    private final Map<String, Entry> cache = new ConcurrentHashMap<>();
    private volatile Entry available = null;

    /** True when the central tables are reachable (so sessions can and must be checked). */
    public boolean centralAvailable() {
        Entry e = available;
        long now = System.currentTimeMillis();
        if (e == null || now - e.at() > CACHE_MILLIS) {
            e = new Entry(centralIdentityService.isAvailable(), now);
            available = e;
        }
        return e.valid();
    }

    public boolean staffSessionValid(String actorId, String fp, StaffUsers position) {
        if (actorId == null || fp == null || position == null) return false;
        return cached("staff|" + actorId + "|" + fp + "|" + position.getUserId(), () -> {
            CentralIdentityService.CentralUser user = centralIdentityService.findById(actorId).orElse(null);
            if (user == null || !user.staff()) return false;
            if (CentralIdentityService.accountBlockReason(user) != null) return false;
            if (!CentralIdentityService.fingerprintMatches(user, fp)) return false;
            List<CentralIdentityService.Assignment> assignments = centralIdentityService.activeAssignments(actorId);
            return StaffPositionService.holds(assignments, position);
        });
    }

    public boolean studentSessionValid(String userId, String fp) {
        if (userId == null || fp == null) return false;
        return cached("student|" + userId + "|" + fp, () -> {
            CentralIdentityService.CentralUser user = centralIdentityService.findById(userId).orElse(null);
            if (user == null) return false;
            if (CentralIdentityService.accountBlockReason(user) != null) return false;
            return CentralIdentityService.fingerprintMatches(user, fp);
        });
    }

    private boolean cached(String key, java.util.function.BooleanSupplier check) {
        long now = System.currentTimeMillis();
        Entry e = cache.get(key);
        if (e != null && now - e.at() <= CACHE_MILLIS) return e.valid();
        boolean valid = check.getAsBoolean();
        if (cache.size() > 10_000) cache.clear();
        cache.put(key, new Entry(valid, now));
        return valid;
    }
}
