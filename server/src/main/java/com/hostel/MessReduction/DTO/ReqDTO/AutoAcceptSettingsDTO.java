package com.hostel.MessReduction.DTO.ReqDTO;

import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import lombok.*;

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class AutoAcceptSettingsDTO {
    private boolean enabled;
    
    @NotNull(message = "From date is required")
    private LocalDate fromDate;
    
    @NotNull(message = "To date is required")
    private LocalDate toDate;
    
    private String department;
    
    private String year;
    
    private String reason;
    private String pendingChoice;
    private java.util.List<Long> pendingIds;
}
