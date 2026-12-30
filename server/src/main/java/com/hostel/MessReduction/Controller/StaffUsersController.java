package com.hostel.MessReduction.Controller;

import com.hostel.MessReduction.DTO.ReqDTO.RejectFormReqDTO;
import com.hostel.MessReduction.DTO.ReqDTO.ApprovalDateEdit;
import com.hostel.MessReduction.DTO.ReqDTO.AutoAcceptSettingsDTO;
import com.hostel.MessReduction.Entity.AutoAcceptSettings;
import com.hostel.MessReduction.DTO.ResDTO.ReductionFormResDTO;
import com.hostel.MessReduction.DTO.ResDTO.StaffDashboardCountDTO;
import com.hostel.MessReduction.DTO.ResDTO.YearWiseCountDTO;
import com.hostel.MessReduction.DTO.ReqDTO.BulkRejectReqDTO;
import com.hostel.MessReduction.DTO.ResDTO.BulkRejectSummaryDTO;
import com.hostel.MessReduction.Service.ReductionFormService;
import com.hostel.MessReduction.utils.ExcelReportHelper;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import com.hostel.MessReduction.Entity.Gender;
import org.springframework.format.annotation.DateTimeFormat;

import java.io.IOException;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/hostelStaff")
public class StaffUsersController {
    private final ReductionFormService reductionFormService;
    private final com.hostel.MessReduction.Service.LatestMessBillService latestMessBillService;

    public StaffUsersController(ReductionFormService reductionFormService,
                                com.hostel.MessReduction.Service.LatestMessBillService latestMessBillService) {
        this.reductionFormService = reductionFormService;
        this.latestMessBillService = latestMessBillService;
    }

    @GetMapping("/staff/warden")
    public ResponseEntity<List<ReductionFormResDTO>> warden(
            @RequestParam(required = false) String userName,
            @RequestParam(required = false) String gender,
            @RequestParam(required = false) Integer year,
            Authentication authentication) {
        String effectiveUserName = authentication.getName();
        return ResponseEntity.ok(reductionFormService.wardenPendingStatus(effectiveUserName, gender, year));
    }

    @GetMapping("/staff/deputyWarden")
    public ResponseEntity<List<ReductionFormResDTO>> deputyWarden(Authentication authentication) {
        String userName = authentication.getName();
        return ResponseEntity.ok(reductionFormService.deputyWardenPendingStatus(userName));
    }

    @GetMapping("/staff/deputyWarden/form/{formId}")
    public ResponseEntity<ReductionFormResDTO> getDeputyWardenFormById(
            @PathVariable Long formId,
            Authentication authentication) {
        String userName = authentication.getName();
        return ResponseEntity.ok(reductionFormService.getFormByIdForDeputyWarden(formId, userName));
    }

    @GetMapping("/staff/office")
    public ResponseEntity<List<ReductionFormResDTO>> office(
            @RequestParam(required = false) String gender,
            @RequestParam(required = false) Integer year,
            Authentication authentication) {
        String userName = authentication.getName();
        return ResponseEntity.ok(reductionFormService.officePendingStatus(userName, gender, year));
    }

    @PatchMapping("/staff/warden/{formId}")
    public ResponseEntity<String> updateWarden(@PathVariable Long formId,
                                               @RequestParam String action, @RequestBody(required = false) ApprovalDateEdit edit,
                                               Authentication authentication) {
        String userName = authentication.getName();
        if (edit == null) reductionFormService.updateWardenPendingStatus(formId, action, userName);
        else reductionFormService.updateWardenPendingStatus(formId, action, userName, edit);
        return ResponseEntity.ok("Warden status updated successfully");
    }

    @PatchMapping("/staff/deputyWarden/{formId}")
    public ResponseEntity<String> updateDeputyWarden(@PathVariable Long formId,
                                                     @RequestParam String action, @RequestBody(required = false) ApprovalDateEdit edit,
                                                     Authentication authentication) {
        String userName = authentication.getName();
        if (edit == null) reductionFormService.updateDeputyWardenPendingStatus(formId, action, userName);
        else reductionFormService.updateDeputyWardenPendingStatus(formId, action, userName, edit);
        return ResponseEntity.ok("DeputyWarden status updated successfully");
    }

    @PatchMapping("/staff/office/{formId}")
    public ResponseEntity<String> updateOffice(@PathVariable Long formId,
                                               @RequestParam String action, @RequestBody(required = false) ApprovalDateEdit edit,
                                               Authentication authentication) {
        String userName = authentication.getName();
        if (edit == null) reductionFormService.updateOfficePendingStatus(formId, action, userName);
        else reductionFormService.updateOfficePendingStatus(formId, action, userName, edit);
        return ResponseEntity.ok("Office status updated successfully");
    }

    /** The hostel office records the student's in-person verification (visit, dues, receipt). */
    @PutMapping("/staff/office/{formId}/verification")
    public ResponseEntity<com.hostel.MessReduction.DTO.ResDTO.ReductionFormResDTO> recordOfficeVerification(
            @PathVariable Long formId,
            @RequestBody com.hostel.MessReduction.DTO.ReqDTO.OfficeVerificationReqDTO request,
            Authentication authentication) {
        return ResponseEntity.ok(reductionFormService.recordOfficeVerification(formId, request, authentication.getName()));
    }

    /** The student's latest finalized mess bill, to compare with the receipt. Payment itself is not recorded anywhere. */
    @GetMapping("/staff/office/{formId}/latest-bill")
    public ResponseEntity<java.util.Map<String, Object>> latestBill(@PathVariable Long formId, Authentication authentication) {
        return ResponseEntity.ok(latestMessBillService.forForm(formId, authentication.getName()));
    }

    @PatchMapping("/staff/warden/{formId}/reject")
    public ResponseEntity<String> rejectWarden(@PathVariable Long formId,
                                               @Valid @RequestBody RejectFormReqDTO request,
                                               Authentication authentication) {
        String userName = authentication.getName();
        reductionFormService.rejectWardenForm(formId, request.getRejectReason(), userName);
        return ResponseEntity.status(HttpStatus.OK).body("Form rejected by warden successfully");
    }

    @PatchMapping("/staff/deputyWarden/{formId}/reject")
    public ResponseEntity<String> rejectDeputyWarden(@PathVariable Long formId,
                                                     @Valid @RequestBody RejectFormReqDTO request,
                                                     Authentication authentication) {
        String userName = authentication.getName();
        reductionFormService.rejectDeputyWardenForm(formId, request.getRejectReason(), userName);
        return ResponseEntity.status(HttpStatus.OK).body("Form rejected by deputy warden successfully");
    }

    @PatchMapping("/staff/office/{formId}/reject")
    public ResponseEntity<String> rejectOffice(@PathVariable Long formId,
                                               @Valid @RequestBody RejectFormReqDTO request,
                                               Authentication authentication) {
        String userName = authentication.getName();
        reductionFormService.rejectOfficeForm(formId, request.getRejectReason(), userName);
        return ResponseEntity.status(HttpStatus.OK).body("Form rejected by office successfully");
    }

    @GetMapping("/staff/dashboard-count")
    public ResponseEntity<StaffDashboardCountDTO> getDashboardCount(Authentication authentication) {
        String userName = authentication.getName();
        boolean isDeputy = authentication.getAuthorities().stream()
                .anyMatch(grantedAuthority -> grantedAuthority.getAuthority().equals("ROLE_DeputyWarden"));
        if (isDeputy) {
            return ResponseEntity.ok(reductionFormService.getDashboardCountForDeputy(userName));
        }
        return ResponseEntity.ok(reductionFormService.getDashboardCount());
    }

    @GetMapping("/staff/dashboard-count/warden")
    public ResponseEntity<StaffDashboardCountDTO> getWardenDashboardCount(
            @RequestParam(required = false) String userName,
            Authentication authentication) {
        String effectiveUserName = authentication.getName();
        return ResponseEntity.ok(reductionFormService.getDashboardCountForWarden(effectiveUserName));
    }

    @GetMapping("/staff/deputyWarden/year-count")
    public ResponseEntity<YearWiseCountDTO> deputyYearCount(Authentication authentication) {
        String userName = authentication.getName();
        return ResponseEntity.ok(reductionFormService.deputyWardenYearWiseCount(userName));
    }

    @GetMapping("/staff/office/year-count")
    public ResponseEntity<YearWiseCountDTO> officeYearCount() {
        return ResponseEntity.ok(reductionFormService.officeYearWiseCount());
    }

    @PatchMapping("/staff/warden/bulk")
    public ResponseEntity<String> updateWardenBulk(
                                                   @RequestBody List<Long> formIds,
                                                   @RequestParam String action,
                                                   Authentication authentication) {
        String userName = authentication.getName();
        reductionFormService.updateWardenBulkStatus(formIds, action, userName);
        return ResponseEntity.ok("Forms approved by warden successfully");
    }

    @PatchMapping("/staff/deputyWarden/bulk")
    public ResponseEntity<String> updateDeputyWardenBulk(
                                                         @RequestBody List<Long> formIds,
                                                         @RequestParam String action,
                                                         Authentication authentication) {
        String userName = authentication.getName();
        reductionFormService.updateDeputyWardenPendingBulkStatus(formIds, action, userName);
        return ResponseEntity.ok("Forms approved by deputy warden successfully");
    }

    @PatchMapping("/staff/office/bulk")
    public ResponseEntity<String> updateOfficeBulk(
                                                   @RequestBody List<Long> formIds,
                                                   @RequestParam String action,
                                                   Authentication authentication) {
        String userName = authentication.getName();
        reductionFormService.updateOfficePendingBulkStatus(formIds, action, userName);
        return ResponseEntity.ok("Forms approved by office successfully");
    }

    @PatchMapping("/staff/warden/bulk-reject")
    public ResponseEntity<BulkRejectSummaryDTO> rejectWardenBulk(
                                                   @Valid @RequestBody BulkRejectReqDTO request,
                                                   Authentication authentication) {
        String userName = authentication.getName();
        BulkRejectSummaryDTO summary = reductionFormService.rejectWardenBulk(request.getFormIds(), request.getRejectReason(), userName);
        return ResponseEntity.ok(summary);
    }

    @PatchMapping("/staff/deputyWarden/bulk-reject")
    public ResponseEntity<BulkRejectSummaryDTO> rejectDeputyWardenBulk(
                                                   @Valid @RequestBody BulkRejectReqDTO request,
                                                   Authentication authentication) {
        String userName = authentication.getName();
        BulkRejectSummaryDTO summary = reductionFormService.rejectDeputyWardenBulk(request.getFormIds(), request.getRejectReason(), userName);
        return ResponseEntity.ok(summary);
    }

    @PatchMapping("/staff/office/bulk-reject")
    public ResponseEntity<BulkRejectSummaryDTO> rejectOfficeBulk(
                                                   @Valid @RequestBody BulkRejectReqDTO request,
                                                   Authentication authentication) {
        String userName = authentication.getName();
        BulkRejectSummaryDTO summary = reductionFormService.rejectOfficeBulk(request.getFormIds(), request.getRejectReason(), userName);
        return ResponseEntity.ok(summary);
    }

    @GetMapping("/staff/office/report-data")
    public ResponseEntity<List<ReductionFormResDTO>> getOfficeReportData(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Gender hostel,
            @RequestParam(required = false) List<String> departments,
            @RequestParam(required = false) List<Integer> years) {
        return ResponseEntity.ok(reductionFormService.getOfficeReportData(
                new ReductionFormService.ReportFilter(from, to, hostel, departments, years)));
    }

    @GetMapping("/staff/office/download-report")
    public ResponseEntity<byte[]> downloadOfficeReport(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Gender hostel,
            @RequestParam(required = false) List<String> departments,
            @RequestParam(required = false) List<Integer> years) throws IOException {
        List<ReductionFormResDTO> reports = reductionFormService.getOfficeReportData(
                new ReductionFormService.ReportFilter(from, to, hostel, departments, years));
        byte[] excelBytes = ExcelReportHelper.generateExcelReport(reports);
        
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=mess_reduction_report.xlsx")
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(excelBytes);
    }

    @GetMapping("/staff/auto-accept")
    public ResponseEntity<AutoAcceptSettings> getAutoAcceptSettings(Authentication authentication) {
        String username = authentication.getName();
        return ResponseEntity.ok(reductionFormService.getAutoAcceptSettings(username));
    }

    @PostMapping("/staff/auto-accept/preview")
    public ResponseEntity<?> preview(@Valid @RequestBody AutoAcceptSettingsDTO dto, Authentication auth) {
        return ResponseEntity.ok(reductionFormService.previewAutoApproval(auth.getName(), dto));
    }

    @GetMapping("/staff/auto-accept/history")
    public ResponseEntity<?> periods(Authentication auth) {
        return ResponseEntity.ok(reductionFormService.approvalPeriods(auth.getName()));
    }

    @PostMapping("/staff/auto-accept")
    public ResponseEntity<AutoAcceptSettings> saveAutoAcceptSettings(@Valid @RequestBody AutoAcceptSettingsDTO dto, Authentication authentication) {
        String username = authentication.getName();
        String roleStr = authentication.getAuthorities().stream()
                .anyMatch(grantedAuthority -> grantedAuthority.getAuthority().equals("ROLE_Warden"))
                ? "WARDEN" : "DEPUTY_WARDEN";
        return ResponseEntity.ok(reductionFormService.saveAutoAcceptSettings(username, roleStr, dto));
    }
}
