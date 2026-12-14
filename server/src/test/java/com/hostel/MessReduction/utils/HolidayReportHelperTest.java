package com.hostel.MessReduction.utils;

import com.hostel.MessReduction.Entity.ReductionForm;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

/** The reduced-days rule (ReducedDays) and its month-wise split (HolidayReportHelper). */
class HolidayReportHelperTest {

    private static LocalDate d(int y, int m, int day) {
        return LocalDate.of(y, m, day);
    }

    private static String split(LocalDate leave, LocalDate arrival, long reduced) {
        return HolidayReportHelper.calculateMonthWiseHolidays(leave, ReducedDays.lastAwayDay(leave, null, arrival), reduced);
    }

    @Test
    @DisplayName("Leave 28 Apr, arrive 6 May, N=3: 7 days in between, 4 reduced -> Apr: 2, May: 2")
    void leavingAndArrivalDaysAreBilled() {
        LocalDate leave = d(2027, 4, 28), arrival = d(2027, 5, 6);
        assertEquals(7, ReducedDays.daysInBetween(leave, null, arrival));
        assertEquals(4, ReducedDays.reduced(leave, null, arrival, 3));
        assertEquals("Apr: 2, May: 2", split(leave, arrival, 4));
    }

    @Test
    @DisplayName("Same month: 15 Nov to 18 Nov, N=1 -> 16, 17 in between, 1 reduced (16 Nov)")
    void sameMonth() {
        assertEquals(1, ReducedDays.reduced(d(2026, 11, 15), null, d(2026, 11, 18), 1));
        assertEquals("Nov: 1", split(d(2026, 11, 15), d(2026, 11, 18), 1));
    }

    @Test
    @DisplayName("Cross-year: 20 Dec to 10 Jan, N=3 -> 21 Dec..9 Jan is 20 days, 17 reduced -> Dec: 11, Jan: 6")
    void crossYear() {
        assertEquals(17, ReducedDays.reduced(d(2026, 12, 20), null, d(2027, 1, 10), 3));
        assertEquals("Dec: 11, Jan: 6", split(d(2026, 12, 20), d(2027, 1, 10), 17));
    }

    @Test
    @DisplayName("Three months: 15 Oct to 10 Dec, N=3 -> 55 in between, 52 reduced -> Oct: 16, Nov: 30, Dec: 6")
    void threeMonths() {
        assertEquals(52, ReducedDays.reduced(d(2026, 10, 15), null, d(2026, 12, 10), 3));
        assertEquals("Oct: 16, Nov: 30, Dec: 6", split(d(2026, 10, 15), d(2026, 12, 10), 52));
    }

    @Test
    @DisplayName("Leap year: 25 Feb to 5 Mar 2028, N=3 -> 26 Feb..4 Mar is 8 days, 5 reduced -> Feb: 4, Mar: 1")
    void leapYear() {
        assertEquals(5, ReducedDays.reduced(d(2028, 2, 25), null, d(2028, 3, 5), 3));
        assertEquals("Feb: 4, Mar: 1", split(d(2028, 2, 25), d(2028, 3, 5), 5));
    }

    @Test
    @DisplayName("Too few days in between gives nothing; N=0 reduces every day in between")
    void limits() {
        assertEquals(0, ReducedDays.reduced(d(2026, 11, 15), null, d(2026, 11, 18), 3));
        assertEquals(0, ReducedDays.reduced(d(2026, 11, 15), null, d(2026, 11, 16), 0));
        assertEquals(4, ReducedDays.reduced(d(2026, 11, 15), null, d(2026, 11, 20), 0));
        assertEquals("Nov: 4", split(d(2026, 11, 15), d(2026, 11, 20), 4));
        // Never past the last day away, even with a larger count.
        assertEquals("Nov: 4", split(d(2026, 11, 15), d(2026, 11, 20), 9));
    }

    @Test
    @DisplayName("A 'to' date before the day before arrival ends the days that can be reduced")
    void toDate() {
        LocalDate leave = d(2026, 12, 15), to = d(2026, 12, 19), arrival = d(2026, 12, 21);
        assertEquals(to, ReducedDays.lastAwayDay(leave, to, arrival));
        assertEquals(4, ReducedDays.daysInBetween(leave, to, arrival));
        // "to" on the arrival day: the arrival day is still billed.
        assertEquals(d(2027, 1, 4), ReducedDays.lastAwayDay(d(2026, 12, 28), d(2027, 1, 5), d(2027, 1, 5)));
    }

    @Test
    @DisplayName("Older requests: their deduction is worked out from the days stored the old way")
    void olderRequests() {
        ReductionForm old = new ReductionForm();
        old.setLeaveDate(d(2026, 12, 11));
        old.setToDate(d(2026, 12, 17));
        old.setArrivalDate(d(2026, 12, 18));
        old.setTotalHolidays(4L); // 11..17 both included (7) - 3
        assertEquals(3, ReducedDays.deductionOf(old));
        assertEquals(3L, ReducedDays.effective(old, null)); // 12..17 is 6, minus 3

        ReductionForm counted = new ReductionForm();
        counted.setLeaveDate(d(2027, 4, 28));
        counted.setArrivalDate(d(2027, 5, 6));
        counted.setTotalHolidays(4L);
        counted.setHolidayDeductionDays(3);
        assertEquals(4L, ReducedDays.effective(counted, 9)); // the stored deduction wins over the fallback

        ReductionForm unknown = new ReductionForm();
        unknown.setLeaveDate(d(2027, 4, 28));
        unknown.setArrivalDate(d(2027, 5, 6));
        assertEquals(5L, ReducedDays.effective(unknown, 2)); // only then the given deduction
        assertNull(ReducedDays.effective(unknown, null));
    }

    @Test
    @DisplayName("Edge cases: nulls, zero, reversed dates")
    void edgeCases() {
        assertEquals("", HolidayReportHelper.calculateMonthWiseHolidays(null, d(2026, 11, 18), 3L));
        assertEquals("", HolidayReportHelper.calculateMonthWiseHolidays(d(2026, 11, 15), null, 3L));
        assertEquals("", HolidayReportHelper.calculateMonthWiseHolidays(d(2026, 11, 15), d(2026, 11, 18), null));
        assertEquals("", HolidayReportHelper.calculateMonthWiseHolidays(d(2026, 11, 15), d(2026, 11, 18), 0L));
        assertEquals("", HolidayReportHelper.calculateMonthWiseHolidays(d(2026, 11, 15), d(2026, 11, 18), -5L));
        assertEquals("", HolidayReportHelper.calculateMonthWiseHolidays(d(2026, 11, 18), d(2026, 11, 15), 3L));
        assertEquals("", HolidayReportHelper.calculateMonthWiseHolidays(d(2026, 11, 15), d(2026, 11, 15), 1L));
    }
}
