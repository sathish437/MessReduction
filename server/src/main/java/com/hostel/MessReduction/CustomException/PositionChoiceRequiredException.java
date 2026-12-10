package com.hostel.MessReduction.CustomException;

import java.util.List;
import java.util.Map;

/** The person holds several MessReduction positions and must choose one (HTTP 409). */
public class PositionChoiceRequiredException extends RuntimeException {
    private final List<Map<String, String>> positions;

    public PositionChoiceRequiredException(String message, List<Map<String, String>> positions) {
        super(message);
        this.positions = positions;
    }

    public List<Map<String, String>> getPositions() {
        return positions;
    }
}
