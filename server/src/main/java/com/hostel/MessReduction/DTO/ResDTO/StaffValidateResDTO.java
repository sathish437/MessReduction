package com.hostel.MessReduction.DTO.ResDTO;

import com.hostel.MessReduction.Entity.Role;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class StaffValidateResDTO {
    private boolean valid;
    private String username;
    private Role role;
    /** GCESHostel staff ID and name of the signed-in person. */
    private String staffId;
    private String name;
    /** The position this session works in: its label and scope (null where the role has none). */
    private String positionLabel;
    private String gender;
    private Integer year;

    public StaffValidateResDTO(boolean valid, String username, Role role, String staffId, String name) {
        this(valid, username, role, staffId, name, null, null, null);
    }
}
