package com.hostel.MessReduction.DTO.ResDTO;

import com.hostel.MessReduction.Entity.Role;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class StaffLoginResDTO {
    private String token;
    /** Position username (work queue) the session acts in. */
    private String username;
    private Role role;
    /** The signed-in person (GCESHostel staff ID and name). */
    private String staffId;
    private String name;
    private String positionLabel;
    /** Every position this person may switch to: [{position, role, label}]. */
    private java.util.List<java.util.Map<String, String>> positions;
    /** Scope of the position: hostel (MALE/FEMALE) and year; null where the role has none. */
    private String gender;
    private Integer year;

    public StaffLoginResDTO(String token, String username, Role role) {
        this(token, username, role, null, null, null, java.util.List.of(), null, null);
    }
}
