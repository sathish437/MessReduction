package com.hostel.MessReduction.DTO.ResDTO;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.hostel.MessReduction.Entity.Role;

import java.time.LocalDateTime;

/**
 * One decision on a request. by: the person with their role ("A. Kumar, 4th year Deputy
 * Warden, Boys hostel"). auto: approved by the auto-approval that person switched on; it is
 * sent to staff only.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record DecisionDTO(
        Role stage,
        String action,
        String by,
        @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss") LocalDateTime at,
        Boolean auto,
        String reason) {
}
