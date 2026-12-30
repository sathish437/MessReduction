package com.hostel.MessReduction.CustomException;

/** Too many wrong passwords for one account; the person can try again after the wait. */
public class TooManyLoginAttemptsException extends RuntimeException {

    private final long waitSeconds;

    public TooManyLoginAttemptsException(long waitSeconds) {
        super("Too many wrong passwords. Try again in " + (waitSeconds + 59) / 60 + " minute" + (waitSeconds <= 60 ? "." : "s."));
        this.waitSeconds = waitSeconds;
    }

    public long getWaitSeconds() {
        return waitSeconds;
    }
}
