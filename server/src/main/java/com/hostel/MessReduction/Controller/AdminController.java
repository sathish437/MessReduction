package com.hostel.MessReduction.Controller;

import com.hostel.MessReduction.DTO.ResDTO.PaginatedResponseDTO;
import com.hostel.MessReduction.DTO.ResDTO.StudentResponseDTO;
import com.hostel.MessReduction.Entity.Gender;
import com.hostel.MessReduction.Service.AdminService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminController {

    private final AdminService adminService;
    private final com.hostel.MessReduction.Service.ExtraSubmissionService extraSubmissionService;

    @GetMapping("/students")
    public ResponseEntity<PaginatedResponseDTO<StudentResponseDTO>> getStudents(
            @RequestParam(value = "search", required = false) String search,
            @RequestParam(value = "department", required = false) String department,
            @RequestParam(value = "gender", required = false) Gender gender,
            @RequestParam(value = "year", required = false) Integer year,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "10") int size,
            @RequestParam(value = "sortBy", defaultValue = "studentId") String sortBy,
            @RequestParam(value = "sortDir", defaultValue = "desc") String sortDir
    ) {
        return ResponseEntity.ok(adminService.getStudents(search, department, gender, year, page, size, sortBy, sortDir));
    }

    @GetMapping("/students/{id}")
    public ResponseEntity<StudentResponseDTO> getStudentById(@PathVariable Long id) {
        return ResponseEntity.ok(adminService.getStudentById(id));
    }

    /*
     * Students are added, changed and removed centrally (GCES Office / GCESHostel); Mess
     * Reduction copies each student's details from there when they sign in. Deleting a
     * student here also deleted their reduction requests, which mess bills are built from,
     * so these writes are retired.
     */
    private static final String STUDENTS_MOVED =
            "Students are managed in GCES Office. Mess Reduction takes each student's details from there and keeps their requests.";

    @PostMapping("/students")
    public ResponseEntity<java.util.Map<String, Object>> createStudent(@RequestBody(required = false) Object ignored) {
        return gone(STUDENTS_MOVED);
    }

    @PutMapping("/students/{id}")
    public ResponseEntity<java.util.Map<String, Object>> updateStudent(@PathVariable Long id, @RequestBody(required = false) Object ignored) {
        return gone(STUDENTS_MOVED);
    }

    @DeleteMapping("/students/{id}")
    public ResponseEntity<java.util.Map<String, Object>> deleteStudent(@PathVariable Long id) {
        return gone(STUDENTS_MOVED);
    }

    @PostMapping("/students/bulk-delete")
    public ResponseEntity<java.util.Map<String, Object>> bulkDeleteStudents(@RequestBody(required = false) Object ignored) {
        return gone(STUDENTS_MOVED);
    }

    private static ResponseEntity<java.util.Map<String, Object>> gone(String message) {
        return ResponseEntity.status(org.springframework.http.HttpStatus.GONE).body(java.util.Map.of("message", message));
    }



    @PutMapping("/profile/password")
    public ResponseEntity<Void> updatePassword(@RequestBody java.util.Map<String, String> passwords) {
        adminService.updatePassword(passwords.get("oldPassword"), passwords.get("newPassword"));
        return ResponseEntity.ok().build();
    }

    @GetMapping("/extra-submissions")
    public ResponseEntity<List<com.hostel.MessReduction.Entity.ExtraSubmissionRequest>> getPendingExtraSubmissions() {
        return ResponseEntity.ok(extraSubmissionService.getAllPendingRequests());
    }

    /*
     * Extra requests are decided in GCES Office (Mess Reduction requests) by the person
     * holding the Mess Reduction administrator assignment, and each decision records
     * that person. The list stays readable here.
     */
    private static final String EXTRA_DECISIONS_MOVED =
            "Extra requests are approved or rejected in GCES Office, under Mess Reduction requests.";

    @PostMapping({"/extra-submissions/{id}/approve", "/extra-submissions/{id}/reject"})
    public ResponseEntity<java.util.Map<String, Object>> decideExtraSubmission(@PathVariable Long id) {
        return gone(EXTRA_DECISIONS_MOVED);
    }

    @PostMapping({"/extra-submissions/bulk-approve", "/extra-submissions/bulk-reject"})
    public ResponseEntity<java.util.Map<String, Object>> bulkDecideExtraSubmissions(@RequestBody(required = false) Object ignored) {
        return gone(EXTRA_DECISIONS_MOVED);
    }

    @GetMapping("/settings")
    public ResponseEntity<java.util.Map<String, Object>> getSystemSettings() {
        return ResponseEntity.ok(java.util.Map.of(
                "reminderDays", adminService.getReminderOffsetDays(),
                "deductionDays", adminService.getHolidayDeductionDays(),
                "dailySubmissionLimit", adminService.getDailySubmissionLimit(),
                "managedIn", "GCES Office"
        ));
    }

    @GetMapping("/settings/reminder-offset")
    public ResponseEntity<java.util.Map<String, Object>> getReminderOffset() {
        return ResponseEntity.ok(java.util.Map.of("reminderDays", adminService.getReminderOffsetDays()));
    }

    /** Settings are changed only in GCES Office (Application settings), which audits every change. */
    private static final String SETTINGS_MOVED = "Mess Reduction settings are managed in GCES Office, under Application settings.";

    @PutMapping("/settings/reminder-offset")
    public ResponseEntity<java.util.Map<String, Object>> updateReminderOffset(@RequestBody(required = false) java.util.Map<String, Integer> payload) {
        return ResponseEntity.status(org.springframework.http.HttpStatus.GONE).body(java.util.Map.of("message", SETTINGS_MOVED));
    }

    @GetMapping("/settings/holiday-deduction")
    public ResponseEntity<java.util.Map<String, Object>> getHolidayDeduction() {
        return ResponseEntity.ok(java.util.Map.of("deductionDays", adminService.getHolidayDeductionDays()));
    }

    @PutMapping("/settings/holiday-deduction")
    public ResponseEntity<java.util.Map<String, Object>> updateHolidayDeduction(@RequestBody(required = false) java.util.Map<String, Integer> payload) {
        return ResponseEntity.status(org.springframework.http.HttpStatus.GONE).body(java.util.Map.of("message", SETTINGS_MOVED));
    }

    @GetMapping("/staff-credentials")
    public ResponseEntity<List<com.hostel.MessReduction.DTO.ResDTO.StaffCredentialResponseDTO>> getStaffCredentials() {
        return ResponseEntity.ok(adminService.getStaffCredentials());
    }

    @PutMapping("/staff-credentials/{id}")
    public ResponseEntity<java.util.Map<String, Object>> updateStaffCredential(
            @PathVariable Long id,
            @Valid @RequestBody com.hostel.MessReduction.DTO.ReqDTO.UpdateStaffCredentialReqDTO dto) {
        return ResponseEntity.ok(adminService.updateStaffCredential(id, dto));
    }

    /*
     * Retired. It emptied every request, history, notification and audit table in one
     * statement (including the audit log that would have recorded it), with no
     * confirmation and nothing kept. Those requests are the source of mess bills.
     * Clearing data is a database operation done from a verified backup under the
     * backup and recovery runbook, not an application button.
     */
    @PostMapping("/truncate-transactional-data")
    public ResponseEntity<java.util.Map<String, Object>> truncateTransactionalData() {
        return gone("Clearing Mess Reduction data is not available in the application. It is done by the database administrator from a verified backup.");
    }
}
