package com.hostel.MessReduction.DTO.ResDTO;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.hostel.MessReduction.Entity.FormStatus;
import com.hostel.MessReduction.Entity.Gender;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class ReductionFormResDTO {
    @NotNull
    private Long formId;
    @NotNull
    private Long studentId;
    @NotBlank
    private String name;
    @NotNull
    @Min(1)
    @Max(4)
    private Integer year;
    @NotNull
    private String department;
    @NotNull
    private String roomNo;
    @NotBlank
    private String assignedDeputyWarden;
    /** The assigned position in words: "3rd year Deputy Warden, Boys hostel". */
    private String assignedDeputyWardenLabel;
    /** Who approved or rejected, with their role, oldest first (see ActorNames). */
    @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_EMPTY)
    private java.util.List<DecisionDTO> decisions;
    @NotNull
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate leaveDate;
    @NotNull
    private FormStatus currentStatus;
    private String rejectReason;
    @NotNull
    @Schema(type = "string", example = "10:10:10")
    @JsonFormat(pattern = "HH:mm:ss")
    private LocalTime leaveTime;
    @NotNull
    @Schema(type = "string", example = "2026-04-27")
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate arrivalDate;
    @NotNull
    @Schema(type = "string", example = "10:10:10")
    @JsonFormat(pattern = "HH:mm:ss")
    private LocalTime arrivalTime;
    @NotNull
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate presentDate;
    @NotNull
    private Long totalHolidays;
    @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_EMPTY)
    private java.util.List<String> autoApprovedBy;
    private Integer deductionDays;
    private java.util.List<String> dateChanges;
    private String monthWiseHolidays;
    @NotBlank
    private String reason;
    private String additionalRemarks;
    
    @NotNull
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate toDate;

    private int resubmissionCount;
    private boolean deletedByStudent;
    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime deletedAt;
    private String rejectedStage;
    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime rejectedAt;
    private String resumeStage;

    private String registerNo;
    private Gender gender;
    private String rollNo;
    private String phoneNo;
    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime submittedAt;
    private boolean isActive = true;

    // Office in-person verification (see ReductionForm).
    private boolean officeVisitConfirmed;
    private boolean duesCleared;
    private boolean receiptVerified;
    private boolean officeVerified;
    private String receiptNumber;
    private String verificationNote;
    private String verifiedBy;
    private LocalDateTime verifiedAt;
}
