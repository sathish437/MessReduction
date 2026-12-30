package com.hostel.MessReduction.Entity;

import com.fasterxml.jackson.annotation.JsonBackReference;
import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.persistence.*;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.sql.Time;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Timer;

import com.fasterxml.jackson.annotation.JsonIgnore;
import org.hibernate.annotations.CreationTimestamp;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "mr_reduction_form", indexes = {
        @Index(name = "idx_rf_status_active", columnList = "current_status, is_active"),
        @Index(name = "idx_rf_deputy_active", columnList = "assigned_deputy_warden, is_active"),
        @Index(name = "idx_rf_deputy_status_active", columnList = "assigned_deputy_warden, current_status, is_active"),
        @Index(name = "idx_rf_year_status_active", columnList = "year, current_status, is_active"),
        @Index(name = "idx_rf_student_active", columnList = "student_id, is_active"),
        @Index(name = "idx_rf_dates", columnList = "leave_date, arrival_date"),
        @Index(name = "idx_rf_submitted_at", columnList = "submitted_at")
})
// Archived requests (more than four months after the return) are kept for billing and audit,
// and hidden from Mess Reduction as the old clean-up hid them by deleting.
@org.hibernate.annotations.SQLRestriction("archived_at IS NULL")
public class ReductionForm {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long formId;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "student_id",nullable = false)
    @JsonBackReference
    private StudentDetails studentDetails;
    @NotNull
    @Min(1)
    @Max(4)
    private Integer year;
    /** The room on the hostel record when the request was made, for example P-401. */
    @Column(length = 16,nullable = false)
    @NotNull
    private String roomNo;
    @NotNull
    @Schema(type = "string", example = "2026-04-27")
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate leaveDate;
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
    @Schema(type = "string", example = "2026-04-27")
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate presentDate;
    @NotNull
    private Long totalHolidays;
    @NotBlank
    private String reason;
    @NotNull
    @Enumerated(EnumType.STRING)
    private FormStatus currentStatus;

    @Column(length = 255, nullable = true)
    private String assignedDeputyWarden;

    @Column(length = 1000)
    private String rejectReason;

    @Schema(type = "string", example = "2026-04-27")
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate toDate;

    /**
     * The deduction (HOLIDAY_DEDUCTION_DAYS) the request was counted with; null on
     * requests saved before it was stored (see utils.ReducedDays).
     */
    @Column(name = "holiday_deduction_days")
    private Integer holidayDeductionDays;

    @Column(length = 1000)
    private String additionalRemarks;

    @Column(nullable = false, columnDefinition = "int default 0")
    private int resubmissionCount = 0;

    @Enumerated(EnumType.STRING)
    private FormStatus rejectedStage;

    @Column
    private LocalDateTime rejectedAt;

    @Enumerated(EnumType.STRING)
    private FormStatus resumeStage;

    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean deletedByStudent = false;

    @Column
    private LocalDateTime deletedAt;

    /** When the request was archived; archived requests are not shown in Mess Reduction. */
    @Column(name = "archived_at")
    private LocalDateTime archivedAt;

    @CreationTimestamp
    @Column(updatable = false)
    private LocalDateTime submittedAt;

    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean reminder30MinSent = false;

    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean reminder1HourSent = false;

    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean reminder3HourSent = false;



    // Repeating reminder/escalation tracking
    @Column
    private LocalDateTime lastReminderSentAt;

    @Column
    private LocalDateTime lastEscalationSentAt;

    @Column
    private LocalDateTime lastSummarySentAt;

    @OneToMany(mappedBy = "reductionForm", cascade = CascadeType.ALL, orphanRemoval = false)
    @JsonIgnore
    @org.hibernate.annotations.BatchSize(size = 100)
    private List<ReductionFormHistory> history = new ArrayList<>();

    private boolean isActive = true;

    // In-person verification by the hostel office before its final approval.
    // Recorded by the officer; never inferred from billing. Cleared when the
    // student resubmits a request the office rejected.

    /** The student came to the hostel office in person. */
    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean officeVisitConfirmed = false;

    /** The officer checked that earlier mess bill dues are cleared. */
    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean duesCleared = false;

    /** The officer saw the latest mess bill payment receipt. */
    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean receiptVerified = false;

    @Column(length = 60)
    private String receiptNumber;

    @Column(name = "receipt_amount_paise")
    private Long receiptAmountPaise;

    @Column(name = "receipt_bill_line_id")
    private Long receiptBillLineId;

    @Column(length = 500)
    private String verificationNote;

    /** "position (Name, staffId)" of the officer who recorded the verification. */
    @Column(length = 255)
    private String verifiedBy;

    @Column
    private LocalDateTime verifiedAt;

    public boolean isOfficeVerified() {
        return officeVisitConfirmed && duesCleared && receiptVerified
                && receiptNumber != null && !receiptNumber.isBlank()
                && receiptAmountPaise != null && receiptAmountPaise > 0
                && receiptBillLineId != null && receiptBillLineId > 0;
    }

    public void clearOfficeVerification() {
        officeVisitConfirmed = false;
        duesCleared = false;
        receiptVerified = false;
        receiptNumber = null;
        receiptAmountPaise = null;
        receiptBillLineId = null;
        verificationNote = null;
        verifiedBy = null;
        verifiedAt = null;
    }

}
