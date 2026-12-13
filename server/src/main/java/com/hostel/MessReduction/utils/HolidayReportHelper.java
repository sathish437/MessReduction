package com.hostel.MessReduction.utils;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * Month-wise split of a request's reduced days, for the office report.
 *
 * Business rules (the same as the GCES Hostel mess bill; see {@link ReducedDays}):
 * - The leaving day and the arrival day are billed, never reduced.
 * - The reduced days are the days right after the leaving day, counted forward,
 *   and never go past the last day away (the day before arrival).
 * - Each month shows the reduced days that fall in it; months with none are left out.
 * - The months add up to the reduced days (capped to the days available).
 */
public final class HolidayReportHelper {

    private static final DateTimeFormatter MONTH_FORMATTER = DateTimeFormatter.ofPattern("MMM", Locale.ENGLISH);

    private HolidayReportHelper() {
        // Prevent instantiation
    }

    /**
     * The split as a display string, e.g. "Apr: 2, May: 2".
     *
     * @param leaveDate     the leaving day (billed)
     * @param lastAwayDay   the last day that can be reduced ({@link ReducedDays#lastAwayDay})
     * @param reducedDays   the request's reduced days
     * @return the month-wise split, or an empty string when nothing is reduced
     */
    public static String calculateMonthWiseHolidays(LocalDate leaveDate, LocalDate lastAwayDay, Long reducedDays) {
        if (leaveDate == null || lastAwayDay == null || reducedDays == null || reducedDays <= 0
                || !lastAwayDay.isAfter(leaveDate)) {
            return "";
        }
        LocalDate first = leaveDate.plusDays(1);
        long available = ChronoUnit.DAYS.between(leaveDate, lastAwayDay);
        LocalDate last = first.plusDays(Math.min(reducedDays, available) - 1);

        Map<YearMonth, Long> byMonth = new LinkedHashMap<>();
        LocalDate current = first;
        while (!current.isAfter(last)) {
            YearMonth ym = YearMonth.from(current);
            LocalDate chunkEnd = ym.atEndOfMonth().isBefore(last) ? ym.atEndOfMonth() : last;
            byMonth.put(ym, ChronoUnit.DAYS.between(current, chunkEnd) + 1);
            current = chunkEnd.plusDays(1);
        }

        List<String> parts = new ArrayList<>();
        for (Map.Entry<YearMonth, Long> entry : byMonth.entrySet()) {
            parts.add(entry.getKey().format(MONTH_FORMATTER) + ": " + entry.getValue());
        }
        return String.join(", ", parts);
    }
}
