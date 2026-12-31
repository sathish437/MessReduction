package com.hostel.MessReduction.Config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Widens the columns that hold a reject reason in databases made when they were 255 long.
 * Flyway does not run for Mess Reduction, so this is checked at each start-up; a column that
 * is wide enough (or has no limit) is left alone.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class TextColumnWidths implements CommandLineRunner {

    static final int WIDTH = 1000;
    private static final List<String[]> COLUMNS = List.of(
            new String[]{"mr_app_notification", "message"},
            new String[]{"mr_reduction_form", "reject_reason"},
            new String[]{"mr_reduction_form_history", "comment"});

    private final JdbcTemplate jdbc;

    @Override
    public void run(String... args) {
        for (String[] c : COLUMNS) {
            try {
                boolean narrow = jdbc.queryForList("""
                        SELECT character_maximum_length FROM information_schema.columns
                        WHERE table_schema = current_schema() AND table_name = ? AND column_name = ?""", Long.class, c[0], c[1])
                        .stream().anyMatch(n -> n != null && n < WIDTH);
                if (!narrow) continue;
                jdbc.execute("ALTER TABLE " + c[0] + " ALTER COLUMN " + c[1] + " SET DATA TYPE varchar(" + WIDTH + ")");
                log.info("{}.{} now holds {} letters", c[0], c[1], WIDTH);
            } catch (Exception e) {
                log.error("{}.{} could not be widened; long reject reasons may fail: {}", c[0], c[1], e.getMessage());
            }
        }
    }
}
