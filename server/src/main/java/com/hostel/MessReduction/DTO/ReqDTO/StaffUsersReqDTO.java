package com.hostel.MessReduction.DTO.ReqDTO;

import com.hostel.MessReduction.Entity.Role;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class StaffUsersReqDTO {
    /** Kind of position to sign in to (Warden, DeputyWarden, Office, ADMIN). Optional. */
    private Role role;
    /** GCESHostel staff ID (or email). */
    @NotBlank
    private String userName;
    @NotBlank
    private String password;
    private String phoneNo;
    /** Position username to act in, when the person holds several positions. Optional. */
    private String position;
}
