package com.hostel.MessReduction.utils;

import com.hostel.MessReduction.Entity.ReductionForm;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * How many days of a leave are reduced from the mess bill (the same rule as the
 * GCES Hostel mess bill, MessBillCalculator):
 * - The leaving day and the arrival day are always billed: the student eats in
 *   the hostel on both.
 * - Only the days in between can be reduced, and the deduction N (the
 *   HOLIDAY_DEDUCTION_DAYS setting) is taken from them.
 * - Reduced days = days in between - N; they are the days right after the
 *   leaving day, so each month's bill gets the reduced days that fall in it.
 * Example: N = 3, leave 28 Apr, arrive 6 May: 29 Apr to 5 May is 7 days, 4 are
 * reduced (29, 30 Apr in April; 1, 2 May in May).
 */
public final class ReducedDays {

    private ReducedDays() {
    }

    /**
     * The last day whose mess can be reduced: the day before arrival, or the
     * request's "to" date when that is earlier.
     */
    public static LocalDate lastAwayDay(LocalDate leaveDate, LocalDate toDate, LocalDate arrivalDate) {
        LocalDate end = arrivalDate != null ? arrivalDate.minusDays(1) : toDate;
        if (toDate != null && end != null && toDate.isBefore(end)) {
            end = toDate;
        }
        return end;
    }

    /** Days strictly between the leaving day and the arrival day (capped by the "to" date). */
    public static long daysInBetween(LocalDate leaveDate, LocalDate toDate, LocalDate arrivalDate) {
        LocalDate end = lastAwayDay(leaveDate, toDate, arrivalDate);
        if (leaveDate == null || end == null || !end.isAfter(leaveDate)) {
            return 0;
        }
        return ChronoUnit.DAYS.between(leaveDate, end);
    }

    /** Reduced days for a leave with deduction N; never negative. */
    public static long reduced(LocalDate leaveDate, LocalDate toDate, LocalDate arrivalDate, int deduction) {
        return Math.max(0, daysInBetween(leaveDate, toDate, arrivalDate) - Math.max(0, deduction));
    }

    /**
     * The deduction a request was counted with. Requests store it from now on.
     * Older requests stored only their days, counted the old way (leaving day to
     * last day, both included, minus N), so N is worked out from those.
     * Null when neither is known.
     */
    public static Integer deductionOf(ReductionForm form) {
        if (form.getHolidayDeductionDays() != null) {
            return form.getHolidayDeductionDays();
        }
        Long stored = form.getTotalHolidays();
        LocalDate end = form.getToDate() != null ? form.getToDate() : form.getArrivalDate();
        if (stored == null || form.getLeaveDate() == null || end == null || end.isBefore(form.getLeaveDate())) {
            return null;
        }
        long inclusive = ChronoUnit.DAYS.between(form.getLeaveDate(), end) + 1;
        return (int) Math.max(0, inclusive - stored);
    }

    /**
     * The days the request reduces under the rule above, whatever rule it was
     * stored with. [fallbackDeduction] is used only when the request records
     * neither its deduction nor its days.
     */
    public static Long effective(ReductionForm form, Integer fallbackDeduction) {
        Integer n = deductionOf(form);
        if (n == null) {
            n = fallbackDeduction;
        }
        if (n == null || form.getLeaveDate() == null) {
            return form.getTotalHolidays();
        }
        return reduced(form.getLeaveDate(), form.getToDate(), form.getArrivalDate(), n);
    }
}
