package com.hostel.MessReduction.Controller;

import com.hostel.MessReduction.DTO.ReqDTO.ReductionFormReqDTO;
import com.hostel.MessReduction.DTO.ResDTO.ReductionFormHistoryResDTO;
import com.hostel.MessReduction.DTO.ResDTO.ReductionFormResDTO;
import com.hostel.MessReduction.DTO.ResDTO.RequestTrackingResDTO;
import com.hostel.MessReduction.Entity.StudentDetails;
import com.hostel.MessReduction.Service.ReductionFormService;
import com.hostel.MessReduction.Service.ExtraSubmissionService;
import com.hostel.MessReduction.Service.HostelPlacementService;
import com.hostel.MessReduction.security.CustomUserDetails;
import com.hostel.MessReduction.CustomException.BadRequestException;
import com.hostel.MessReduction.CustomException.UnauthorizedUserException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;

import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/student-form")
public class ReductionFormController {
    private static final Logger logger = LoggerFactory.getLogger(ReductionFormController.class);
    private final ReductionFormService reductionFormService;
    private final ExtraSubmissionService extraSubmissionService;
    private final HostelPlacementService hostelPlacementService;

    public ReductionFormController(ReductionFormService reductionFormService, ExtraSubmissionService extraSubmissionService,
                                   HostelPlacementService hostelPlacementService) {
        this.reductionFormService = reductionFormService;
        this.extraSubmissionService = extraSubmissionService;
        this.hostelPlacementService = hostelPlacementService;
    }

    /** The signed-in student's GCES Hostel account, whose year and room a request uses. */
    private String centralUserId(Authentication authentication) {
        if (authentication != null && authentication.getPrincipal() instanceof CustomUserDetails student
                && student.getCentralUserId() != null) {
            return student.getCentralUserId();
        }
        throw new UnauthorizedUserException("Please sign in again.");
    }

    private void validateStudentAccess(Long studentId, Authentication authentication) {
        if (studentId == null || authentication == null || !authentication.isAuthenticated()) {
            throw new UnauthorizedUserException("Authentication required to access student forms");
        }
        if (authentication.getPrincipal() instanceof CustomUserDetails userDetails) {
            if (!studentId.equals(userDetails.getStudentId())) {
                logger.warn("Security Alert: Student {} (ID: {}) attempted unauthorized access to studentId {}",
                        userDetails.getUsername(), userDetails.getStudentId(), studentId);
                throw new AccessDeniedException("Access denied: You are not authorized to view or modify another student's records");
            }
        }
    }

    @GetMapping("/server-time")
    public ResponseEntity<?> getServerTime() {
        java.time.ZoneId systemZone = java.time.ZoneId.of("Asia/Kolkata");
        java.time.LocalDate today = java.time.LocalDate.now(systemZone);
        java.time.LocalDateTime now = java.time.LocalDateTime.now(systemZone);
        return ResponseEntity.ok(java.util.Map.of(
            "serverDate", today.toString(),
            "serverDateTime", now.toString(),
            "timeZone", "Asia/Kolkata"
        ));
    }

    @GetMapping("/Student/{studentId}")
    public ResponseEntity<?> fetchStudentData(@PathVariable Long studentId, Authentication authentication) {
        logger.info("Student controller entered: GET /Student/{}", studentId);
        validateStudentAccess(studentId, authentication);
        String centralUserId = centralUserId(authentication);
        try {
            if (studentId == null || studentId <= 0) {
                return ResponseEntity.badRequest().body(java.util.Map.of("message", "Invalid student ID", "statusCode", 400));
            }
            java.util.Map<String, Object> response = reductionFormService.getStudentProfileWithForms(studentId);
            // Department, year and room come from the hostel records; the request form shows them read-only.
            java.util.Map<String, Object> hostel = hostelPlacementService.view(centralUserId);
            if (hostel.get("blockedReason") == null && hostel.get("year") instanceof Integer year) {
                // No deputy warden for this hostel and year: requests would wait with no one to review them.
                Object gender = response.get("gender");
                if (gender instanceof com.hostel.MessReduction.Entity.Gender g) {
                    hostel.put("blockedReason", reductionFormService.deputyWardenGapReason(g, year));
                }
            }
            response.put("hostel", hostel);
            logger.info("Response successfully mapped and returning 200 OK");
            return ResponseEntity.ok(response);
        } catch (com.hostel.MessReduction.CustomException.StudentNotFoundException e) {
            logger.warn("Student not found: {}", studentId);
            return ResponseEntity.status(org.springframework.http.HttpStatus.NOT_FOUND)
                    .body(java.util.Map.of("message", e.getMessage(), "statusCode", 404));
        } catch (com.hostel.MessReduction.CustomException.BadRequestException e) {
            logger.warn("Bad request fetching student data: {}", e.getMessage());
            return ResponseEntity.status(org.springframework.http.HttpStatus.BAD_REQUEST)
                    .body(java.util.Map.of("message", e.getMessage(), "statusCode", 400));
        } catch (Exception e) {
            logger.error("Internal error fetching student data for studentId: {}", studentId, e);
            return ResponseEntity.status(org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(java.util.Map.of("message", "Unable to fetch student reduction forms.", "statusCode", 500));
        }
    }

    @PostMapping("/StudentForm/{studentId}")
    public ResponseEntity<ReductionFormResDTO> studentSubmitForm(
            @Valid @RequestBody ReductionFormReqDTO dto,
            @PathVariable Long studentId,
            Authentication authentication) {
        validateStudentAccess(studentId, authentication);
        hostelPlacementService.applyTo(dto, centralUserId(authentication));
        return ResponseEntity.ok(reductionFormService.formSubmit(dto, studentId));
    }

    @GetMapping("/StudentForm/{studentId}")
    public ResponseEntity<List<ReductionFormResDTO>> getStudentForms(
            @PathVariable Long studentId,
            Authentication authentication) {
        validateStudentAccess(studentId, authentication);
        return ResponseEntity.ok(reductionFormService.formDetails(studentId));
    }

    @GetMapping("/StudentForm/{studentId}/{formId}")
    public ResponseEntity<ReductionFormResDTO> getStudentFormForEdit(
            @PathVariable Long studentId,
            @PathVariable Long formId,
            Authentication authentication) {
        validateStudentAccess(studentId, authentication);
        return ResponseEntity.ok(reductionFormService.getFormForEdit(formId, studentId));
    }

    @PostMapping("/StudentForm/{studentId}/{formId}/resubmit")
    public ResponseEntity<ReductionFormResDTO> resubmitStudentForm(
            @PathVariable Long studentId,
            @PathVariable Long formId,
            @Valid @RequestBody ReductionFormReqDTO dto,
            Authentication authentication) {
        validateStudentAccess(studentId, authentication);
        hostelPlacementService.applyTo(dto, centralUserId(authentication));
        return ResponseEntity.ok(reductionFormService.resubmitForm(formId, studentId, dto));
    }

    @GetMapping("/StudentForm/{studentId}/{formId}/history")
    public ResponseEntity<List<ReductionFormHistoryResDTO>> getStudentFormHistory(
            @PathVariable Long studentId,
            @PathVariable Long formId,
            Authentication authentication) {
        validateStudentAccess(studentId, authentication);
        return ResponseEntity.ok(reductionFormService.getFormHistory(formId, studentId));
    }

    @GetMapping("/StudentForm/{studentId}/{formId}/tracking")
    public ResponseEntity<RequestTrackingResDTO> getRequestTracking(
            @PathVariable Long studentId,
            @PathVariable Long formId,
            Authentication authentication) {
        validateStudentAccess(studentId, authentication);
        return ResponseEntity.ok(reductionFormService.getTrackingDetailsForStudent(formId, studentId));
    }

    @DeleteMapping("/StudentForm/{studentId}/{formId}")
    public ResponseEntity<java.util.Map<String, String>> deleteStudentRequest(
            @PathVariable Long studentId,
            @PathVariable Long formId,
            Authentication authentication) {
        validateStudentAccess(studentId, authentication);
        reductionFormService.deleteStudentRequest(formId, studentId);
        return ResponseEntity.ok(java.util.Map.of("message", "Request deleted successfully"));
    }

    @GetMapping("/limits/{studentId}")
    public ResponseEntity<?> getStudentLimits(@PathVariable Long studentId, Authentication authentication) {
        validateStudentAccess(studentId, authentication);
        try {
            StudentDetails student = reductionFormService.getStudentDetails(studentId);
            int count = student.getDailySubmissionCount() != null ? student.getDailySubmissionCount() : 0;
            int granted = student.getExtraSubmissionGranted() != null ? student.getExtraSubmissionGranted() : 0;
            int used = student.getExtraSubmissionUsed() != null ? student.getExtraSubmissionUsed() : 0;

            int dailyLimit = reductionFormService.getDailySubmissionLimit();
            int totalAllowed = dailyLimit + granted;
            int extraRemaining = Math.max(0, totalAllowed - count);
            boolean limitReached = count >= totalAllowed;

            return ResponseEntity.ok(java.util.Map.of(
                "dailyCount", count,
                "extraRemaining", extraRemaining,
                "extraSubmissionGranted", granted,
                "extraSubmissionUsed", used,
                "dailySubmissionLimit", dailyLimit,
                "totalAllowed", totalAllowed,
                "limitReached", limitReached
            ));
        } catch (com.hostel.MessReduction.CustomException.StudentNotFoundException e) {
            return ResponseEntity.status(org.springframework.http.HttpStatus.NOT_FOUND)
                    .body(java.util.Map.of("message", e.getMessage(), "statusCode", 404));
        } catch (Exception e) {
            return ResponseEntity.status(org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(java.util.Map.of("message", "An error occurred fetching limits", "statusCode", 500));
        }
    }
    
    @PostMapping("/extra-submission/{studentId}")
    public ResponseEntity<?> requestExtraSubmission(
            @PathVariable Long studentId,
            @RequestBody java.util.Map<String, String> payload,
            Authentication authentication) {
        validateStudentAccess(studentId, authentication);
        String reason = payload.get("reason");
        if (reason == null || reason.trim().isEmpty()) {
            return ResponseEntity.badRequest().body((java.util.Map) java.util.Map.of("message", "Reason is required", "statusCode", 400));
        }
        return ResponseEntity.ok(extraSubmissionService.requestExtraSubmission(studentId, reason));
    }

    @GetMapping("/extra-submission/{studentId}")
    public ResponseEntity<?> getExtraSubmissionRequests(@PathVariable Long studentId, Authentication authentication) {
        validateStudentAccess(studentId, authentication);
        return ResponseEntity.ok(extraSubmissionService.getRequestsByStudent(studentId));
    }
}
