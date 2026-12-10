package com.hostel.MessReduction.DTO.ReqDTO;

import com.hostel.MessReduction.Entity.Role;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class StaffSsoExchangeReqDTO {
    @NotBlank(message = "SSO code is required.")
    private String code;
    /** Optional: kind of position to open. */
    private Role role;
    /** Optional: position username chosen after a CHOOSE_POSITION response. */
    private String position;
}
