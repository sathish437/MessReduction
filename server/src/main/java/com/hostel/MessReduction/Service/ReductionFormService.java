package com.hostel.MessReduction.Service;

import com.hostel.MessReduction.CustomException.BadRequestException;
import com.hostel.MessReduction.CustomException.DateNotValidException;
import com.hostel.MessReduction.CustomException.InvalidActionException;
import com.hostel.MessReduction.CustomException.InvalidStatusException;
import com.hostel.MessReduction.CustomException.ReductionFormNotFoundException;
import com.hostel.MessReduction.CustomException.StatusAlreadyPendingException;
import com.hostel.MessReduction.CustomException.StudentNotFoundException;
import com.hostel.MessReduction.CustomException.TotalLeaveDateCountException;
import com.hostel.MessReduction.CustomException.UnauthorizedUserException;
import com.hostel.MessReduction.DTO.ReqDTO.ActivityLogRequest;
import com.hostel.MessReduction.DTO.ReqDTO.ReductionFormReqDTO;
import com.hostel.MessReduction.Entity.Gender;
import com.hostel.MessReduction.Entity.StaffUsers;
import com.hostel.MessReduction.Repo.StaffUsersRepo;
import com.hostel.MessReduction.DTO.ResDTO.ReductionFormHistoryResDTO;
import com.hostel.MessReduction.DTO.ResDTO.ReductionFormResDTO;
import com.hostel.MessReduction.DTO.ResDTO.RequestTrackingResDTO;
import com.hostel.MessReduction.DTO.ResDTO.StaffDashboardCountDTO;
import com.hostel.MessReduction.DTO.ResDTO.YearWiseCountDTO;
import com.hostel.MessReduction.DTO.ResDTO.BulkRejectSummaryDTO;
import com.hostel.MessReduction.Entity.FormStatus;
import com.hostel.MessReduction.Entity.ReductionForm;
import com.hostel.MessReduction.Entity.ReductionFormHistory;
import com.hostel.MessReduction.Entity.Role;
import com.hostel.MessReduction.Entity.StudentDetails;
import com.hostel.MessReduction.MappingDTO.ReductionFormMapper;
import com.hostel.MessReduction.Repo.ReductionFormHistoryRepo;
import com.hostel.MessReduction.Repo.ReductionFormRepo;
import com.hostel.MessReduction.Repo.StudentDetailsRepo;
import com.hostel.MessReduction.Service.ActivityLogService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import com.hostel.MessReduction.DTO.ReqDTO.ApprovalDateEdit;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.Objects;
import java.util.Optional;

import com.hostel.MessReduction.Entity.AutoAcceptSettings;
import com.hostel.MessReduction.Entity.AutoApprovalPeriod;
import com.hostel.MessReduction.Entity.AutoApprovalPeriod.Decision;
import com.hostel.MessReduction.utils.DateTimeUtil;
import com.hostel.MessReduction.Repo.AutoAcceptSettingsRepo;
import com.hostel.MessReduction.DTO.ReqDTO.AutoAcceptSettingsDTO;
import com.hostel.MessReduction.Entity.AuditLog;
import com.hostel.MessReduction.Repo.AuditLogRepo;
import com.hostel.MessReduction.DTO.ReqDTO.OfficeVerificationReqDTO;
import java.time.ZoneId;
import lombok.extern.slf4j.Slf4j;

@Service
@Transactional
@Slf4j
public class ReductionFormService {
    private static final String ACTION_APPROVE = "Approve";
    private static final String ACTION_REJECT = "Reject";
    /** Letters a reject reason may have; the reject box shows the same limit (RejectDialog.jsx). */
    static final int REJECT_REASON_MAX = 500;

    private final ReductionFormRepo reductionFormRepo;
    private final StudentDetailsRepo studentDetailsRepo;
    private final ReductionFormHistoryRepo reductionFormHistoryRepo;
    private final ActivityLogService activityLogService;
    private final NotificationService notificationService;
    private final StaffUsersRepo staffUsersRepo;
    private final AutoAcceptSettingsRepo autoAcceptSettingsRepo;
    private final AuditLogRepo auditLogRepo;
    private final com.hostel.MessReduction.Repo.SystemSettingsRepo systemSettingsRepo;
    private final SseNotificationService sseNotificationService;
    private final StudentSseService studentSseService;
    /** Finds or creates position queues by role and scope; null only in hand-built unit tests. */
    private final StaffPositionService staffPositionService;
    private CentralIdentityService centralIdentityService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setCentralIdentityService(CentralIdentityService centralIdentityService) {
        this.centralIdentityService = centralIdentityService;
    }

    private com.hostel.MessReduction.Repo.ExtraSubmissionRequestRepo extraRequests;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setExtraRequests(com.hostel.MessReduction.Repo.ExtraSubmissionRequestRepo extraRequests) {
        this.extraRequests = extraRequests;
    }

    private static final List<FormStatus> PENDING_STATUSES =
            List.of(FormStatus.PendingDeputyWarden, FormStatus.PendingWarden, FormStatus.PendingOffice);

    public ReductionFormService(ReductionFormRepo reductionFormRepo,
                                StudentDetailsRepo studentDetailsRepo,
                                ReductionFormHistoryRepo reductionFormHistoryRepo,
                                ActivityLogService activityLogService,
                                NotificationService notificationService,
                                StaffUsersRepo staffUsersRepo,
                                AutoAcceptSettingsRepo autoAcceptSettingsRepo,
                                AuditLogRepo auditLogRepo,
                                com.hostel.MessReduction.Repo.SystemSettingsRepo systemSettingsRepo) {
        this(reductionFormRepo, studentDetailsRepo, reductionFormHistoryRepo, activityLogService,
             notificationService, staffUsersRepo, autoAcceptSettingsRepo, auditLogRepo,
             systemSettingsRepo, null, null, null);
    }

    public ReductionFormService(ReductionFormRepo reductionFormRepo,
                                StudentDetailsRepo studentDetailsRepo,
                                ReductionFormHistoryRepo reductionFormHistoryRepo,
                                ActivityLogService activityLogService,
                                NotificationService notificationService,
                                StaffUsersRepo staffUsersRepo,
                                AutoAcceptSettingsRepo autoAcceptSettingsRepo,
                                AuditLogRepo auditLogRepo,
                                com.hostel.MessReduction.Repo.SystemSettingsRepo systemSettingsRepo,
                                SseNotificationService sseNotificationService) {
        this(reductionFormRepo, studentDetailsRepo, reductionFormHistoryRepo, activityLogService,
             notificationService, staffUsersRepo, autoAcceptSettingsRepo, auditLogRepo,
             systemSettingsRepo, sseNotificationService, null, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public ReductionFormService(ReductionFormRepo reductionFormRepo,
                                StudentDetailsRepo studentDetailsRepo,
                                ReductionFormHistoryRepo reductionFormHistoryRepo,
                                ActivityLogService activityLogService,
                                NotificationService notificationService,
                                StaffUsersRepo staffUsersRepo,
                                AutoAcceptSettingsRepo autoAcceptSettingsRepo,
                                AuditLogRepo auditLogRepo,
                                com.hostel.MessReduction.Repo.SystemSettingsRepo systemSettingsRepo,
                                @org.springframework.beans.factory.annotation.Autowired(required = false) SseNotificationService sseNotificationService,
                                @org.springframework.beans.factory.annotation.Autowired(required = false) StudentSseService studentSseService,
                                StaffPositionService staffPositionService) {
        this.reductionFormRepo = reductionFormRepo;
        this.studentDetailsRepo = studentDetailsRepo;
        this.reductionFormHistoryRepo = reductionFormHistoryRepo;
        this.activityLogService = activityLogService;
        this.notificationService = notificationService;
        this.staffUsersRepo = staffUsersRepo;
        this.autoAcceptSettingsRepo = autoAcceptSettingsRepo;
        this.auditLogRepo = auditLogRepo;
        this.systemSettingsRepo = systemSettingsRepo;
        this.sseNotificationService = sseNotificationService;
        this.studentSseService = studentSseService;
        this.staffPositionService = staffPositionService;
    }


    public StudentDetails getStudentDetails(Long id) {
        if (id == null || id <= 0) {
            throw new BadRequestException("Invalid student ID");
        }
        autoDeactivateAllExpiredForms();
        StudentDetails student = studentDetailsRepo.findById(id)
                .orElseThrow(() -> new StudentNotFoundException("Student not found"));
        if (student.resetSubmissionCountIfNewDay()) {
            studentDetailsRepo.save(student);
        }
        return student;
    }

    public StudentDetails getStudentDetailsForUpdate(Long id) {
        if (id == null || id <= 0) {
            throw new BadRequestException("Invalid student ID");
        }
        autoDeactivateAllExpiredForms();
        StudentDetails student = studentDetailsRepo.findByIdForUpdate(id)
                .orElseGet(() -> studentDetailsRepo.findById(id)
                        .orElseThrow(() -> new StudentNotFoundException("Student not found")));
        if (student.resetSubmissionCountIfNewDay()) {
            studentDetailsRepo.save(student);
        }
        return student;
    }

    @Transactional
    public java.util.Map<String, Object> getStudentProfileWithForms(Long id) {
        log.info("Student ID received: {}", id);
        if (id == null || id <= 0) {
            throw new BadRequestException("Invalid student ID");
        }
        autoDeactivateAllExpiredForms();
        StudentDetails studentDetails = getStudentDetails(id);
        log.info("Student found: {}", studentDetails.getName());

        List<ReductionForm> forms = reductionFormRepo.findByStudentDetailsStudentId(id);
        log.info("Repository query executed. Forms retrieved count: {}", forms != null ? forms.size() : 0);
        
        log.info("DTO mapping started");
        // Map to a safe structure to avoid LazyInitializationException/Infinite recursion during serialization
        java.util.Map<String, Object> response = new java.util.HashMap<>();
        response.put("studentId", studentDetails.getStudentId());
        response.put("name", studentDetails.getName());
        response.put("registerNo", studentDetails.getRegisterNo());
        response.put("rollNo", studentDetails.getRollNo());
        response.put("department", studentDetails.getDepartment());
        response.put("gender", studentDetails.getGender());
        response.put("dob", studentDetails.getDob());
        response.put("emailId", studentDetails.getEmailId());
        response.put("phoneNo", studentDetails.getPhoneNo());
        ZoneId systemZone = ZoneId.of("Asia/Kolkata");
        java.time.LocalDate todayInIst = java.time.LocalDate.now(systemZone);
        java.time.LocalDateTime nowInIst = java.time.LocalDateTime.now(systemZone);
        response.put("serverDate", todayInIst.toString());
        response.put("serverDateTime", nowInIst.toString());

        response.put("dailySubmissionCount", studentDetails.getDailySubmissionCount());
        response.put("extraSubmissionGranted", studentDetails.getExtraSubmissionGranted());
        response.put("extraSubmissionUsed", studentDetails.getExtraSubmissionUsed());
        response.put("lastSubmissionDate", studentDetails.getLastSubmissionDate());
        
        java.util.List<com.hostel.MessReduction.DTO.ResDTO.ReductionFormResDTO> formDTOs = new java.util.ArrayList<>();
        if (forms != null) {
            var names = new com.hostel.MessReduction.utils.ActorNames(staffUsersRepo);
            for (com.hostel.MessReduction.Entity.ReductionForm form : forms) {
                if (form != null && !form.isDeletedByStudent()) {
                    formDTOs.add(names.addTo(ReductionFormMapper.mapToReductionFormResDTO(form), form, false));
                }
            }
        }
        response.put("reductionForms", formDTOs);
        log.info("DTO mapping completed");
        
        return response;
    }

    public ReductionFormResDTO formSubmit(ReductionFormReqDTO dto, Long studentId) {
        StudentDetails studentDetails = getStudentDetailsForUpdate(studentId);
        requireDeputyWarden(studentDetails.getGender(), dto.getYear());
        validateNewSubmission(studentId, dto, studentDetails);

        String assignedDeputyWarden = resolveAssignedDeputyWarden(studentDetails.getGender(), dto.getYear());
        int deduction = getHolidayDeductionDays();
        ReductionForm reductionForm = ReductionFormMapper.mapToReductionForm(dto, studentDetails, com.hostel.MessReduction.utils.DateTimeUtil.nowLocalDate(), calculateTotalLeaves(dto, deduction), assignedDeputyWarden);
        reductionForm.setHolidayDeductionDays(deduction);
        reductionForm.setCurrentStatus(FormStatus.PendingDeputyWarden);
        reductionFormRepo.save(reductionForm);
        log.info("Student request created");
        saveFormHistory(reductionForm, "Student Submitted", null, FormStatus.PendingDeputyWarden, "student", "Initial submission");
        notificationService.createNotification(studentDetails.getRegisterNo(),
                "Your mess reduction request (" + reductionForm.getLeaveDate() + " to " + reductionForm.getArrivalDate()
                        + ") was sent to the deputy warden. It must be fully approved by the end of your leaving day.",
                "SUBMITTED", reductionForm.getFormId());
        
        processAutoAcceptIfApplicable(reductionForm);
        
        sendWorkflowNotifications(reductionForm);

        // Publish SSE notification to assigned Deputy Warden strictly after database commit
        if (sseNotificationService != null) {
            final Long submittedFormId = reductionForm.getFormId();
            final String studentName = studentDetails.getName();
            final String registerNo = studentDetails.getRegisterNo();
            final String dept = studentDetails.getDepartment();
            final Integer yearOfStudy = reductionForm.getYear();
            final String deputyWarden = assignedDeputyWarden;

            if (org.springframework.transaction.support.TransactionSynchronizationManager.isSynchronizationActive()) {
                org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(
                    new org.springframework.transaction.support.TransactionSynchronization() {
                        @Override
                        public void afterCommit() {
                            try {
                                sseNotificationService.sendNewApplicationNotification(
                                    submittedFormId,
                                    studentName,
                                    registerNo,
                                    dept,
                                    yearOfStudy,
                                    deputyWarden
                                );
                            } catch (Exception ex) {
                                log.error("Failed to dispatch SSE event for application {}: {}", submittedFormId, ex.getMessage());
                            }
                        }
                    }
                );
            } else {
                try {
                    sseNotificationService.sendNewApplicationNotification(
                        submittedFormId,
                        studentName,
                        registerNo,
                        dept,
                        yearOfStudy,
                        deputyWarden
                    );
                } catch (Exception ex) {
                    log.error("Failed to dispatch SSE event for application {}: {}", submittedFormId, ex.getMessage());
                }
            }
        }
        
        notifyStudentTrackingUpdate(reductionForm, "Application submitted");
        return ReductionFormMapper.mapToReductionFormResDTO(reductionForm);
    }

    private void sendWorkflowNotifications(ReductionForm form) {
        if (form.getCurrentStatus() == FormStatus.PendingDeputyWarden) {
            String deputyUsername = form.getAssignedDeputyWarden();
            if (deputyUsername != null) {
                staffUsersRepo.findByUserName(deputyUsername).ifPresent(dw -> {
                    notificationService.createNotification(dw.getUserName(), "You have a new request pending.", "NORMAL_REQUEST", form.getFormId());
                });
            }
        } else if (form.getCurrentStatus() == FormStatus.PendingWarden) {
            staffUsersRepo.findByRole(Role.Warden).forEach(warden -> {
                if (wardenCovers(warden, form.getYear())) {
                    notificationService.createNotification(warden.getUserName(), "New Mess Reduction Request Pending.", "NORMAL_REQUEST", form.getFormId());
                }
            });
        } else if (form.getCurrentStatus() == FormStatus.PendingOffice) {
            log.info("Moving request to Office");
            staffUsersRepo.findByRole(Role.Office).forEach(office -> {
                notificationService.createNotification(office.getUserName(), "New request pending for approval.", "NORMAL_REQUEST", form.getFormId());
            });
        }
    }

    public ReductionFormResDTO getFormForEdit(Long formId, Long studentId) {
        ReductionForm form = reductionFormRepo.findByFormIdAndStudentDetailsStudentId(formId, studentId)
                .or(() -> reductionFormRepo.findByFormIdAndStudentDetailsStudentIdAndIsActiveTrue(formId, studentId))
                .orElseThrow(() -> new ReductionFormNotFoundException("Form not found or not owned by the student"));

        if (form.getCurrentStatus() == FormStatus.Approved) {
            throw new InvalidStatusException("Approved requests cannot be edited");
        }
        if (form.getCurrentStatus() == FormStatus.PendingWarden || form.getCurrentStatus() == FormStatus.PendingDeputyWarden || form.getCurrentStatus() == FormStatus.PendingOffice) {
            throw new InvalidStatusException("Pending requests cannot be edited");
        }
        return new com.hostel.MessReduction.utils.ActorNames(staffUsersRepo)
                .addTo(ReductionFormMapper.mapToReductionFormResDTO(form), form, false);
    }

    public ReductionFormResDTO resubmitForm(Long formId, Long studentId, ReductionFormReqDTO dto) {
        ReductionForm form = reductionFormRepo.findByFormIdAndStudentDetailsStudentId(formId, studentId)
                .or(() -> reductionFormRepo.findByFormIdAndStudentDetailsStudentIdAndIsActiveTrue(formId, studentId))
                .orElseThrow(() -> new ReductionFormNotFoundException("Form not found or not owned by the student"));

        if (form.getCurrentStatus() == FormStatus.Approved) {
            throw new InvalidStatusException("Approved requests cannot be edited or resubmitted");
        }
        if (form.getCurrentStatus() == FormStatus.PendingWarden || form.getCurrentStatus() == FormStatus.PendingDeputyWarden || form.getCurrentStatus() == FormStatus.PendingOffice) {
            throw new InvalidStatusException("Pending requests cannot be edited or resubmitted");
        }
        if (!isRejectedStatus(form.getCurrentStatus())) {
            throw new InvalidStatusException("Only rejected requests can be edited and resubmitted");
        }

        StudentDetails studentDetails = getStudentDetailsForUpdate(studentId);
        validateResubmitPayload(dto);
        requireNoOverlapWithApproved(studentId, dto, form.getFormId());
        // Same rule as a new request: one open (pending or approved) request at a time.
        boolean otherOpen = reductionFormRepo.findByStudentDetailsStudentIdAndIsActiveTrue(studentId).stream()
                .anyMatch(f -> !f.getFormId().equals(form.getFormId()) && !isRejectedStatus(f.getCurrentStatus()));
        if (otherOpen) {
            throw new StatusAlreadyPendingException("You already have an active mess reduction request. New requests can be submitted after your arrival date and time.");
        }
        if (form.getCurrentStatus() == FormStatus.RejectedDeputyWarden) {
            requireDeputyWarden(studentDetails.getGender(), dto.getYear());
        }

        // Enforce daily submission limit on resubmission (increments lifetime count)
        checkSubmissionLimit(studentDetails);

        FormStatus previousStatus = form.getCurrentStatus();
        form.setYear(dto.getYear());
        form.setRoomNo(dto.getRoomNo());
        form.setLeaveDate(dto.getLeaveDate());
        form.setLeaveTime(dto.getLeaveTime());
        form.setToDate(dto.getToDate());
        form.setArrivalDate(dto.getArrivalDate());
        form.setArrivalTime(dto.getArrivalTime());
        form.setReason(dto.getReason());
        form.setAdditionalRemarks(dto.getAdditionalRemarks());
        form.setPresentDate(com.hostel.MessReduction.utils.DateTimeUtil.nowLocalDate());
        int deduction = getHolidayDeductionDays();
        form.setTotalHolidays(calculateTotalLeaves(dto, deduction));
        form.setHolidayDeductionDays(deduction);
        
        FormStatus newStatus = FormStatus.PendingDeputyWarden;
        String stageName = "Deputy Warden";

        if (previousStatus == FormStatus.RejectedDeputyWarden) {
            newStatus = FormStatus.PendingDeputyWarden;
            stageName = "Deputy Warden";
        } else if (previousStatus == FormStatus.RejectedWarden) {
            newStatus = FormStatus.PendingWarden;
            stageName = "Warden";
        } else if (previousStatus == FormStatus.RejectedOffice) {
            newStatus = FormStatus.PendingOffice;
            stageName = "Office";
        }
        
        form.setRejectedStage(previousStatus);
        form.setResumeStage(newStatus);
        form.setResubmissionCount(form.getResubmissionCount() + 1);
        form.setCurrentStatus(newStatus);
        form.setActive(true);
        form.setDeletedByStudent(false);
        
        if (form.getAssignedDeputyWarden() == null) {
            form.setAssignedDeputyWarden(resolveAssignedDeputyWarden(studentDetails.getGender(), form.getYear()));
        }
        form.setRejectReason(null);
        form.clearOfficeVerification();

        reductionFormRepo.save(form);
        saveFormHistory(form, "Student Resubmitted", previousStatus, newStatus, "student", "Student resubmitted request after " + stageName + " rejection");
        if (newStatus == FormStatus.PendingOffice) {
            notifyReachedOffice(form);
        }
        
        processAutoAcceptIfApplicable(form);
        
        sendWorkflowNotifications(form);

        if (sseNotificationService != null) {
            sseNotificationService.sendNewApplicationNotification(
                    form.getFormId(),
                    studentDetails.getName(),
                    studentDetails.getRegisterNo(),
                    studentDetails.getDepartment(),
                    form.getYear(),
                    form.getAssignedDeputyWarden()
            );
        }
        
        notifyStudentTrackingUpdate(form, "Application resubmitted");
        return new com.hostel.MessReduction.utils.ActorNames(staffUsersRepo)
                .addTo(ReductionFormMapper.mapToReductionFormResDTO(form), form, false);
    }

    public void deleteStudentRequest(Long formId, Long studentId) {
        ReductionForm form = reductionFormRepo.findByFormIdAndStudentDetailsStudentIdAndIsActiveTrue(formId, studentId)
                .orElseThrow(() -> new ReductionFormNotFoundException("Form not found or not owned by the student"));

        if (form.getCurrentStatus() == FormStatus.Approved) {
            throw new InvalidStatusException("Approved requests cannot be deleted.");
        }

        FormStatus currentStatus = form.getCurrentStatus();

        form.setActive(false);
        form.setDeletedByStudent(true);
        form.setDeletedAt(com.hostel.MessReduction.utils.DateTimeUtil.nowLocalDateTime());
        reductionFormRepo.save(form);
        
        StudentDetails student = form.getStudentDetails();
        // Only restore count if the deleted form was currently PENDING (if already rejected, limit was restored on rejection)
        if (!isRejectedStatus(currentStatus)) {
            restoreSubmissionCountIfSubmittedToday(student, form);
        }
        
        // Remove all activity log entries related to this request when deleted by student
        activityLogService.deleteLogsByFormId(formId);

        saveFormHistory(form, "Student Deleted Request", currentStatus, null, "student", "Request deleted by student.");
        notificationService.createNotification(student.getRegisterNo(), "Your request was successfully deleted.", "DELETED", form.getFormId());
    }

    private void restoreSubmissionCountIfSubmittedToday(StudentDetails student, ReductionForm form) {
        // Submission count is a permanent lifetime count and must NEVER decrease on deletion or rejection.
        return;
    }

    public List<ReductionFormHistoryResDTO> getFormHistory(Long formId, Long studentId) {
        reductionFormRepo.findByFormIdAndStudentDetailsStudentIdAndIsActiveTrue(formId, studentId)
                .orElseThrow(() -> new ReductionFormNotFoundException("Form not found or not owned by the student"));

        var names = new com.hostel.MessReduction.utils.ActorNames(staffUsersRepo);
        return reductionFormHistoryRepo.findByReductionFormFormIdAndIsActiveTrueOrderByEventTimestampAsc(formId).stream()
                .map(h -> mapHistoryToDTO(h, names))
                .toList();
    }

    public List<ReductionFormResDTO> formDetails(Long studentId) {
        autoDeactivateAllExpiredForms();
        List<ReductionForm> forms = reductionFormRepo.findByStudentDetailsStudentId(studentId);
        if (forms.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        var names = new com.hostel.MessReduction.utils.ActorNames(staffUsersRepo);
        return forms.stream()
                .filter(form -> !form.isDeletedByStudent())
                .map(form -> names.addTo(ReductionFormMapper.mapToReductionFormResDTO(form), form, false))
                .toList();
    }

    public List<ReductionFormResDTO> wardenPendingStatus(String userName, String gender, Integer year) {
        autoDeactivateAllExpiredForms();
        Integer wardenYear = resolveWardenYear(userName);
        // A warden assigned to one year sees only that year, whatever year the request names.
        if (wardenYear != null) {
            year = wardenYear;
        }
        List<ReductionForm> forms;

        // Apply filters based on parameters
        if (gender != null && !gender.isEmpty() && year != null) {
            // Both gender and year filters
            Gender genderEnum = Gender.valueOf(gender.toUpperCase());
            forms = reductionFormRepo.findByCurrentStatusAndYearAndStudentDetailsGenderAndIsActiveTrue(FormStatus.PendingWarden, year, genderEnum);
        } else if (gender != null && !gender.isEmpty()) {
            // Only gender filter
            Gender genderEnum = Gender.valueOf(gender.toUpperCase());
            forms = reductionFormRepo.findByCurrentStatusAndStudentDetailsGenderAndIsActiveTrue(FormStatus.PendingWarden, genderEnum);
        } else if (year != null) {
            // Only year filter
            forms = reductionFormRepo.findByCurrentStatusAndYearAndIsActiveTrue(FormStatus.PendingWarden, year);
        } else {
            // No filters - use existing logic based on warden year
            forms = (wardenYear == null)
                    ? reductionFormRepo.findByCurrentStatusAndIsActiveTrue(FormStatus.PendingWarden)
                    : reductionFormRepo.findByCurrentStatusAndYearAndIsActiveTrue(FormStatus.PendingWarden, wardenYear);
        }

        var names = new com.hostel.MessReduction.utils.ActorNames(staffUsersRepo);
        return forms.stream()
                .filter(this::canAccessApprovedForm)
                .map(f -> staffForm(f, names))
                .toList();
    }

    public List<ReductionFormResDTO> deputyWardenPendingStatus(String userName) {
        autoDeactivateAllExpiredForms();
        validateDeputyWardenUser(userName);
        List<ReductionForm> forms = reductionFormRepo.findByCurrentStatusAndAssignedDeputyWardenAndIsActiveTrue(FormStatus.PendingDeputyWarden, userName);
        var names = new com.hostel.MessReduction.utils.ActorNames(staffUsersRepo);
        return forms.stream()
                .filter(this::canAccessApprovedForm)
                .map(f -> staffForm(f, names))
                .toList();
    }

    public ReductionFormResDTO getFormByIdForDeputyWarden(Long formId, String userName) {
        autoDeactivateAllExpiredForms();
        validateDeputyWardenUser(userName);
        ReductionForm form = getFormOrThrow(formId);
        validateAssignedDeputyWarden(form, userName);
        return staffForm(form, new com.hostel.MessReduction.utils.ActorNames(staffUsersRepo));
    }

    public List<ReductionFormResDTO> officePendingStatus(String userName, String gender, Integer year) {
        autoDeactivateAllExpiredForms();
        validateOfficeUser(userName);
        List<ReductionForm> forms;

        // Apply filters based on parameters
        if (gender != null && !gender.isEmpty() && year != null) {
            // Both gender and year filters
            Gender genderEnum = Gender.valueOf(gender.toUpperCase());
            forms = reductionFormRepo.findByCurrentStatusAndYearAndStudentDetailsGenderAndIsActiveTrue(FormStatus.PendingOffice, year, genderEnum);
        } else if (gender != null && !gender.isEmpty()) {
            // Only gender filter
            Gender genderEnum = Gender.valueOf(gender.toUpperCase());
            forms = reductionFormRepo.findByCurrentStatusAndStudentDetailsGenderAndIsActiveTrue(FormStatus.PendingOffice, genderEnum);
        } else if (year != null) {
            // Only year filter
            forms = reductionFormRepo.findByCurrentStatusAndYearAndIsActiveTrue(FormStatus.PendingOffice, year);
        } else {
            // No filters - return all
            forms = reductionFormRepo.findByCurrentStatusAndIsActiveTrue(FormStatus.PendingOffice);
        }

        var names = new com.hostel.MessReduction.utils.ActorNames(staffUsersRepo);
        return forms.stream()
                .filter(this::canAccessApprovedForm)
                .map(f -> staffForm(f, names))
                .toList();
    }

    public void updateWardenPendingStatus(Long formId, String action, String userName) {
        updateWardenPendingStatus(formId, action, userName, null);
    }

    public void updateWardenPendingStatus(Long formId, String action, String userName, ApprovalDateEdit edit) {
        Integer year = resolveWardenYear(userName);
        validateApproveAction(edit == null ? action : requireEditAction(action), "Use the dedicated reject endpoint with a rejectReason to reject a form");
        ReductionForm form = getFormOrThrow(formId);
        validateCurrentStatus(form, FormStatus.PendingWarden, "Form is not in warden stage");
        validateWardenYear(form, year);
        if (edit != null) correctDates(form, edit, userName, "Warden");
        FormStatus previousStatus = form.getCurrentStatus();
        form.setCurrentStatus(FormStatus.PendingOffice);
        reductionFormRepo.save(form);
        saveFormHistory(form, "Approved by Warden", previousStatus, FormStatus.PendingOffice, userName, null);
        createActivityLog(form, Role.Warden, userName, "Approved");
        
        log.info("Warden manual approval completed");
        
        notifyReachedOffice(form);
        if (form.getStudentDetails().getPhoneNo() != null) {
            // WhatsApp message will be sent by batch scheduler
        }
        
        sendWorkflowNotifications(form);
        notifyStudentTrackingUpdate(form, "Approved by Warden");
    }




    public void updateDeputyWardenPendingStatus(Long formId, String action, String userName) {
        updateDeputyWardenPendingStatus(formId, action, userName, null);
    }

    public void updateDeputyWardenPendingStatus(Long formId, String action, String userName, ApprovalDateEdit edit) {
        validateDeputyWardenUser(userName);
        validateApproveAction(edit == null ? action : requireEditAction(action), "Use the dedicated reject endpoint with a rejectReason to reject a form");
        ReductionForm form = getFormOrThrow(formId);
        validateCurrentStatus(form, FormStatus.PendingDeputyWarden, "Form is not in deputy warden stage");
        validateAssignedDeputyWarden(form, userName);
        if (edit != null) correctDates(form, edit, userName, "Deputy Warden");
        FormStatus previousStatus = form.getCurrentStatus();
        form.setCurrentStatus(FormStatus.PendingWarden);
        reductionFormRepo.save(form);
        saveFormHistory(form, "Approved by Deputy Warden", previousStatus, FormStatus.PendingWarden, userName, null);
        createActivityLog(form, Role.DeputyWarden, userName, "Approved");
        
        log.info("Deputy Warden manual approval completed");
        
        notificationService.createNotification(form.getStudentDetails().getRegisterNo(), "Your request has been approved by Deputy Warden.", "APPROVED", form.getFormId());
        if (form.getStudentDetails().getPhoneNo() != null) {
            // WhatsApp message will be sent by batch scheduler
        }
        
        processAutoAcceptIfApplicable(form);
        
        sendWorkflowNotifications(form);
        notifyStudentTrackingUpdate(form, "Approved by Deputy Warden");
    }

    public void updateOfficePendingStatus(Long formId, String action, String userName) {
        updateOfficePendingStatus(formId, action, userName, null);
    }

    public void updateOfficePendingStatus(Long formId, String action, String userName, ApprovalDateEdit edit) {
        validateOfficeUser(userName);
        validateApproveAction(edit == null ? action : requireEditAction(action), "Use the dedicated reject endpoint with a rejectReason to reject a form");
        ReductionForm form = getFormOrThrow(formId);
        validateCurrentStatus(form, FormStatus.PendingOffice, "Form is not in office stage");
        if (!form.isOfficeVerified()) {
            throw new BadRequestException("Record the in-person verification first: the student's visit, cleared mess bill dues and the payment receipt.");
        }
        if (edit != null) correctDates(form, edit, userName, "Hostel Office");
        else requireNoApprovedOverlap(form);
        FormStatus previousStatus = form.getCurrentStatus();
        form.setCurrentStatus(FormStatus.Approved);
        reductionFormRepo.save(form);
        saveFormHistory(form, "Approved by Office", previousStatus, FormStatus.Approved, userName, null);
        createActivityLog(form, Role.Office, userName, "Approved");
        notificationService.createNotification(form.getStudentDetails().getRegisterNo(), "Your request has been approved.", "APPROVED", form.getFormId());
        if (form.getStudentDetails().getPhoneNo() != null) {
            // WhatsApp message will be sent by batch scheduler
        }
        notifyStudentTrackingUpdate(form, "Approved by Office");
    }

    public void rejectWardenForm(Long formId, String rejectReason, String userName) {
        Integer year = resolveWardenYear(userName);
        validateRejectReason(rejectReason);
        ReductionForm form = getFormOrThrow(formId);
        validateCurrentStatus(form, FormStatus.PendingWarden, "Form is not in warden stage");
        validateWardenYear(form, year);
        FormStatus previousStatus = form.getCurrentStatus();
        form.setCurrentStatus(FormStatus.RejectedWarden);
        form.setRejectedStage(FormStatus.PendingWarden);
        form.setRejectReason(rejectReason.trim());
        form.setRejectedAt(com.hostel.MessReduction.utils.DateTimeUtil.nowLocalDateTime());
        reductionFormRepo.save(form);
        restoreSubmissionCountIfSubmittedToday(form.getStudentDetails(), form);
        saveFormHistory(form, "Rejected by Warden", previousStatus, FormStatus.RejectedWarden, userName, rejectReason.trim());
        createActivityLog(form, Role.Warden, userName, "Rejected");
        notificationService.createNotification(form.getStudentDetails().getRegisterNo(), "Your request was rejected.\nReason:\n" + rejectReason.trim(), "REJECTED", form.getFormId());
        if (form.getStudentDetails().getPhoneNo() != null) {
            // WhatsApp message will be sent by batch scheduler
        }
        notifyStudentTrackingUpdate(form, "Rejected by Warden: " + rejectReason.trim());
    }

    public void rejectDeputyWardenForm(Long formId, String rejectReason, String userName) {
        validateDeputyWardenUser(userName);
        validateRejectReason(rejectReason);
        ReductionForm form = getFormOrThrow(formId);
        validateCurrentStatus(form, FormStatus.PendingDeputyWarden, "Form is not in deputy warden stage");
        validateAssignedDeputyWarden(form, userName);
        FormStatus previousStatus = form.getCurrentStatus();
        form.setCurrentStatus(FormStatus.RejectedDeputyWarden);
        form.setRejectedStage(FormStatus.PendingDeputyWarden);
        form.setRejectReason(rejectReason.trim());
        form.setRejectedAt(com.hostel.MessReduction.utils.DateTimeUtil.nowLocalDateTime());
        reductionFormRepo.save(form);
        restoreSubmissionCountIfSubmittedToday(form.getStudentDetails(), form);
        saveFormHistory(form, "Rejected by Deputy Warden", previousStatus, FormStatus.RejectedDeputyWarden, userName, rejectReason.trim());
        createActivityLog(form, Role.DeputyWarden, userName, "Rejected");
        notificationService.createNotification(form.getStudentDetails().getRegisterNo(), "Your request was rejected.\nReason:\n" + rejectReason.trim(), "REJECTED", form.getFormId());
        if (form.getStudentDetails().getPhoneNo() != null) {
            // WhatsApp message will be sent by batch scheduler
        }
        notifyStudentTrackingUpdate(form, "Rejected by Deputy Warden: " + rejectReason.trim());
    }

    public void rejectOfficeForm(Long formId, String rejectReason, String userName) {
        validateOfficeUser(userName);
        validateRejectReason(rejectReason);
        ReductionForm form = getFormOrThrow(formId);
        validateCurrentStatus(form, FormStatus.PendingOffice, "Form is not in office stage");
        FormStatus previousStatus = form.getCurrentStatus();
        form.setCurrentStatus(FormStatus.RejectedOffice);
        form.setRejectedStage(FormStatus.PendingOffice);
        form.setRejectReason(rejectReason.trim());
        form.setRejectedAt(com.hostel.MessReduction.utils.DateTimeUtil.nowLocalDateTime());
        reductionFormRepo.save(form);
        restoreSubmissionCountIfSubmittedToday(form.getStudentDetails(), form);
        saveFormHistory(form, "Rejected by Office", previousStatus, FormStatus.RejectedOffice, userName, rejectReason.trim());
        createActivityLog(form, Role.Office, userName, "Rejected");
        notificationService.createNotification(form.getStudentDetails().getRegisterNo(), "Your request was rejected.\nReason:\n" + rejectReason.trim(), "REJECTED", form.getFormId());
        if (form.getStudentDetails().getPhoneNo() != null) {
            // WhatsApp message will be sent by batch scheduler
        }
        notifyStudentTrackingUpdate(form, "Rejected by Office: " + rejectReason.trim());
    }

    private StaffDashboardCountDTO buildDashboardCountDTO(List<Object[]> statusCounts) {
        Map<FormStatus, Long> map = statusCounts.stream()
                .filter(row -> row[0] != null && row[1] != null)
                .collect(Collectors.toMap(
                        row -> (FormStatus) row[0],
                        row -> (Long) row[1],
                        (a, b) -> a
                ));
        return new StaffDashboardCountDTO(
                map.getOrDefault(FormStatus.PendingWarden, 0L),
                map.getOrDefault(FormStatus.PendingDeputyWarden, 0L),
                map.getOrDefault(FormStatus.PendingOffice, 0L),
                map.getOrDefault(FormStatus.Approved, 0L),
                map.getOrDefault(FormStatus.RejectedWarden, 0L),
                map.getOrDefault(FormStatus.RejectedDeputyWarden, 0L),
                map.getOrDefault(FormStatus.RejectedOffice, 0L)
        );
    }

    public StaffDashboardCountDTO getDashboardCount() {
        return buildDashboardCountDTO(reductionFormRepo.countGroupByStatus());
    }

    public StaffDashboardCountDTO getDashboardCountForWarden(String userName) {
        Integer year = resolveWardenYear(userName);
        if (year == null) {
            return getDashboardCount();
        }
        return buildDashboardCountDTO(reductionFormRepo.countGroupByStatusAndYear(year));
    }

    public StaffDashboardCountDTO getDashboardCountForDeputy(String userName) {
        validateDeputyWardenUser(userName);
        return buildDashboardCountDTO(reductionFormRepo.countGroupByStatusAndDeputy(userName));
    }

    public YearWiseCountDTO deputyWardenYearWiseCount(String userName) {
        validateDeputyWardenUser(userName);
        int assignedYear = resolveDeputyWardenYear(userName);
        return new YearWiseCountDTO(
                assignedYear == 1 ? reductionFormRepo.countByAssignedDeputyWardenAndIsActiveTrue(userName) : 0L,
                assignedYear == 2 ? reductionFormRepo.countByAssignedDeputyWardenAndIsActiveTrue(userName) : 0L,
                assignedYear == 3 ? reductionFormRepo.countByAssignedDeputyWardenAndIsActiveTrue(userName) : 0L,
                assignedYear == 4 ? reductionFormRepo.countByAssignedDeputyWardenAndIsActiveTrue(userName) : 0L
        );
    }

    public YearWiseCountDTO officeYearWiseCount() {
        return new YearWiseCountDTO(
                reductionFormRepo.countByCurrentStatusAndYearAndIsActiveTrue(FormStatus.PendingOffice, 1),
                reductionFormRepo.countByCurrentStatusAndYearAndIsActiveTrue(FormStatus.PendingOffice, 2),
                reductionFormRepo.countByCurrentStatusAndYearAndIsActiveTrue(FormStatus.PendingOffice, 3),
                reductionFormRepo.countByCurrentStatusAndYearAndIsActiveTrue(FormStatus.PendingOffice, 4)
        );
    }

    public void updateWardenBulkStatus(List<Long> formIds, String action, String userName) {
        long start = System.nanoTime();
        validateBulkRequest(formIds);
        validateApproveAction(action, "Bulk rejection is not supported. Use the individual reject endpoint with a rejectReason.");
        Integer year = resolveWardenYear(userName);

        List<Long> distinctIds = formIds.stream().filter(Objects::nonNull).distinct().toList();
        if (distinctIds.isEmpty()) {
            throw new BadRequestException("Form ID list cannot be empty");
        }

        // Single eager fetch with studentDetails (Zero N+1)
        long fetchStart = System.nanoTime();
        List<ReductionForm> forms = reductionFormRepo.findByFormIdIn(distinctIds);
        long fetchDurationMs = (System.nanoTime() - fetchStart) / 1_000_000;
        if (forms.isEmpty()) {
            throw new ReductionFormNotFoundException("No forms found for the provided IDs");
        }
        if (forms.size() != distinctIds.size()) {
            throw new ReductionFormNotFoundException("Some form IDs were not found for the provided IDs");
        }

        List<Long> validFormIds = new ArrayList<>();
        List<ReductionFormHistory> histories = new ArrayList<>();
        List<ActivityLogRequest> activityLogs = new ArrayList<>();
        List<NotificationService.BatchNotificationItem> notificationItems = new ArrayList<>();
        LocalDateTime now = com.hostel.MessReduction.utils.DateTimeUtil.nowLocalDateTime();
        List<StaffUsers> officeUsers = staffUsersRepo.findByRole(Role.Office);

        for (ReductionForm form : forms) {
            if (!form.isActive() || form.getCurrentStatus() != FormStatus.PendingWarden) {
                continue;
            }
            if (year != null && !Objects.equals(form.getYear(), year)) {
                continue;
            }
            FormStatus previousStatus = form.getCurrentStatus();
            validFormIds.add(form.getFormId());

            ReductionFormHistory history = new ReductionFormHistory();
            history.setReductionForm(form);
            history.setFromStatus(previousStatus);
            history.setToStatus(FormStatus.PendingOffice);
            history.setEventType("Approved by Warden (Bulk)");
            history.setPerformedBy(auditName(userName));
            history.setEventTimestamp(now);
            histories.add(history);

            ActivityLogRequest activityLogRequest = new ActivityLogRequest();
            activityLogRequest.setFormId(form.getFormId());
            StudentDetails studentDetails = form.getStudentDetails();
            if (studentDetails != null) {
                activityLogRequest.setStudentId(studentDetails.getStudentId());
                activityLogRequest.setStudentName(studentDetails.getName());
                activityLogRequest.setDepartment(studentDetails.getDepartment());
                notificationItems.add(new NotificationService.BatchNotificationItem(
                    studentDetails.getRegisterNo(), OFFICE_VISIT_MESSAGE, OFFICE_VISIT_TYPE, form.getFormId(), "STUDENT"
                ));
            }
            activityLogRequest.setStaffRole(Role.Warden);
            activityLogRequest.setStaffName(userName);
            activityLogRequest.setAction("Approved");
            activityLogRequest.setArrivalDate(form.getArrivalDate());
            activityLogRequest.setYear(form.getYear());
            activityLogs.add(activityLogRequest);

            for (StaffUsers office : officeUsers) {
                notificationItems.add(new NotificationService.BatchNotificationItem(
                    office.getUserName(), "New request pending for approval.", "NORMAL_REQUEST", form.getFormId(), "Office"
                ));
            }
        }

        if (!validFormIds.isEmpty()) {
            // Database-level conditional set-based BULK UPDATE
            long updateStart = System.nanoTime();
            int updatedRows = (year != null)
                ? reductionFormRepo.bulkUpdateWardenStatusWithYear(validFormIds, FormStatus.PendingWarden, FormStatus.PendingOffice, year)
                : reductionFormRepo.bulkUpdateWardenStatusAllYears(validFormIds, FormStatus.PendingWarden, FormStatus.PendingOffice);
            long updateDurationMs = (System.nanoTime() - updateStart) / 1_000_000;
            if (updatedRows < validFormIds.size()) {
                log.warn("Warden Bulk Approval concurrency discrepancy: expected {} updates but only {} rows updated. Some forms may have been concurrently processed.",
                        validFormIds.size(), updatedRows);
            }

            // Batch persistence for histories, activity logs, and in-app notifications (utilizing JDBC batching)
            long batchInsertStart = System.nanoTime();
            reductionFormHistoryRepo.saveAll(histories);
            activityLogService.createLogs(activityLogs);
            notificationService.createNotificationsBatch(notificationItems);
            long batchInsertDurationMs = (System.nanoTime() - batchInsertStart) / 1_000_000;

            long totalDurationMs = (System.nanoTime() - start) / 1_000_000;
            log.info("Warden Bulk Approval Performance [Total: {} ms]: fetch={} ms, bulkUpdate={} ms ({} rows), batchInserts={} ms ({} histories, {} logs, {} notifications)",
                    totalDurationMs, fetchDurationMs, updateDurationMs, updatedRows, batchInsertDurationMs, histories.size(), activityLogs.size(), notificationItems.size());
            forms.stream().filter(f -> validFormIds.contains(f.getFormId())).forEach(f -> notifyStudentTrackingUpdate(f, "Approved by Warden"));
        }
    }

    public void updateDeputyWardenPendingBulkStatus(List<Long> formIds, String action, String userName) {
        long start = System.nanoTime();
        validateBulkRequest(formIds);
        validateDeputyWardenUser(userName);
        validateApproveAction(action, "Bulk rejection is not supported. Use the individual reject endpoint with a rejectReason.");

        List<Long> distinctIds = formIds.stream().filter(Objects::nonNull).distinct().toList();
        if (distinctIds.isEmpty()) {
            throw new BadRequestException("Form ID list cannot be empty");
        }

        // Single eager fetch with studentDetails (Zero N+1)
        long fetchStart = System.nanoTime();
        List<ReductionForm> forms = reductionFormRepo.findByFormIdIn(distinctIds);
        long fetchDurationMs = (System.nanoTime() - fetchStart) / 1_000_000;
        if (forms.isEmpty()) {
            throw new ReductionFormNotFoundException("No forms found for the provided IDs");
        }
        if (forms.size() != distinctIds.size()) {
            throw new ReductionFormNotFoundException("Some form IDs were not found for the provided IDs");
        }

        List<Long> validFormIds = new ArrayList<>();
        List<ReductionFormHistory> histories = new ArrayList<>();
        List<ActivityLogRequest> activityLogs = new ArrayList<>();
        List<NotificationService.BatchNotificationItem> notificationItems = new ArrayList<>();
        LocalDateTime now = com.hostel.MessReduction.utils.DateTimeUtil.nowLocalDateTime();
        List<StaffUsers> wardens = staffUsersRepo.findByRole(Role.Warden);

        for (ReductionForm form : forms) {
            if (!form.isActive() || form.getCurrentStatus() != FormStatus.PendingDeputyWarden) {
                continue;
            }
            if (!Objects.equals(form.getAssignedDeputyWarden(), userName)) {
                continue;
            }
            FormStatus previousStatus = form.getCurrentStatus();
            validFormIds.add(form.getFormId());

            ReductionFormHistory history = new ReductionFormHistory();
            history.setReductionForm(form);
            history.setFromStatus(previousStatus);
            history.setToStatus(FormStatus.PendingWarden);
            history.setEventType("Approved by Deputy Warden (Bulk)");
            history.setPerformedBy(auditName(userName));
            history.setEventTimestamp(now);
            histories.add(history);

            ActivityLogRequest activityLogRequest = new ActivityLogRequest();
            activityLogRequest.setFormId(form.getFormId());
            StudentDetails studentDetails = form.getStudentDetails();
            if (studentDetails != null) {
                activityLogRequest.setStudentId(studentDetails.getStudentId());
                activityLogRequest.setStudentName(studentDetails.getName());
                activityLogRequest.setDepartment(studentDetails.getDepartment());
                notificationItems.add(new NotificationService.BatchNotificationItem(
                    studentDetails.getRegisterNo(), "Your request has been approved by Deputy Warden.", "APPROVED", form.getFormId(), "STUDENT"
                ));
            }
            activityLogRequest.setStaffRole(Role.DeputyWarden);
            activityLogRequest.setStaffName(userName);
            activityLogRequest.setAction("Approved");
            activityLogRequest.setArrivalDate(form.getArrivalDate());
            activityLogRequest.setYear(form.getYear());
            activityLogs.add(activityLogRequest);

            for (StaffUsers warden : wardens) {
                if (wardenCovers(warden, form.getYear())) {
                    notificationItems.add(new NotificationService.BatchNotificationItem(
                        warden.getUserName(), "New Mess Reduction Request Pending.", "NORMAL_REQUEST", form.getFormId(), "Warden"
                    ));
                }
            }
        }

        if (!validFormIds.isEmpty()) {
            // Database-level conditional set-based BULK UPDATE
            long updateStart = System.nanoTime();
            int updatedRows = reductionFormRepo.bulkUpdateDeputyWardenStatus(validFormIds, FormStatus.PendingDeputyWarden, FormStatus.PendingWarden, userName);
            long updateDurationMs = (System.nanoTime() - updateStart) / 1_000_000;
            if (updatedRows < validFormIds.size()) {
                log.warn("Deputy Warden Bulk Approval concurrency discrepancy: expected {} updates but only {} rows updated. Some forms may have been concurrently processed.",
                        validFormIds.size(), updatedRows);
            }

            long batchInsertStart = System.nanoTime();
            reductionFormHistoryRepo.saveAll(histories);
            activityLogService.createLogs(activityLogs);
            notificationService.createNotificationsBatch(notificationItems);
            long batchInsertDurationMs = (System.nanoTime() - batchInsertStart) / 1_000_000;

            long totalDurationMs = (System.nanoTime() - start) / 1_000_000;
            log.info("Deputy Warden Bulk Approval Performance [Total: {} ms]: fetch={} ms, bulkUpdate={} ms ({} rows), batchInserts={} ms ({} histories, {} logs, {} notifications)",
                    totalDurationMs, fetchDurationMs, updateDurationMs, updatedRows, batchInsertDurationMs, histories.size(), activityLogs.size(), notificationItems.size());
            forms.stream().filter(f -> validFormIds.contains(f.getFormId())).forEach(f -> notifyStudentTrackingUpdate(f, "Approved by Deputy Warden"));
        }
    }

    public void updateOfficePendingBulkStatus(List<Long> formIds, String action, String userName) {
        long start = System.nanoTime();
        validateBulkRequest(formIds);
        validateOfficeUser(userName);
        validateApproveAction(action, "Bulk rejection is not supported. Use the individual reject endpoint with a rejectReason.");

        List<Long> distinctIds = formIds.stream().filter(Objects::nonNull).distinct().toList();
        if (distinctIds.isEmpty()) {
            throw new BadRequestException("Form ID list cannot be empty");
        }

        // Single eager fetch with studentDetails (Zero N+1)
        long fetchStart = System.nanoTime();
        List<ReductionForm> forms = reductionFormRepo.findByFormIdIn(distinctIds);
        long fetchDurationMs = (System.nanoTime() - fetchStart) / 1_000_000;
        if (forms.isEmpty()) {
            throw new ReductionFormNotFoundException("No forms found for the provided IDs");
        }
        if (forms.size() != distinctIds.size()) {
            throw new ReductionFormNotFoundException("Some form IDs were not found for the provided IDs");
        }
        // Nothing is approved while any selected request lacks the in-person verification,
        // so the office never approves a part of its selection without noticing.
        List<Long> unverified = forms.stream()
                .filter(f -> f.isActive() && f.getCurrentStatus() == FormStatus.PendingOffice && !f.isOfficeVerified())
                .map(ReductionForm::getFormId).sorted().toList();
        if (!unverified.isEmpty()) {
            throw new BadRequestException("Record the in-person verification before approving request"
                    + (unverified.size() == 1 ? " #" : "s #")
                    + unverified.stream().map(String::valueOf).collect(Collectors.joining(", #")) + ".");
        }
        // Nor while any selected request overlaps an approved one of the same student, or
        // another selected request of that student: a stay away is approved once.
        List<ReductionForm> approving = forms.stream()
                .filter(f -> f.isActive() && f.getCurrentStatus() == FormStatus.PendingOffice).toList();
        for (ReductionForm f : approving) {
            requireNoApprovedOverlap(f);
            for (ReductionForm g : approving) {
                if (g.getFormId() <= f.getFormId() || !sameStudent(f, g)) continue;
                if (overlaps(f, g)) {
                    throw new BadRequestException("Requests #" + f.getFormId() + " and #" + g.getFormId()
                            + " of the same student overlap. Approve only one of them.");
                }
            }
        }

        List<Long> validFormIds = new ArrayList<>();
        List<ReductionFormHistory> histories = new ArrayList<>();
        List<ActivityLogRequest> activityLogs = new ArrayList<>();
        List<NotificationService.BatchNotificationItem> notificationItems = new ArrayList<>();
        LocalDateTime now = com.hostel.MessReduction.utils.DateTimeUtil.nowLocalDateTime();

        for (ReductionForm form : forms) {
            if (!form.isActive() || form.getCurrentStatus() != FormStatus.PendingOffice) {
                continue;
            }
            FormStatus previousStatus = form.getCurrentStatus();
            validFormIds.add(form.getFormId());

            ReductionFormHistory history = new ReductionFormHistory();
            history.setReductionForm(form);
            history.setFromStatus(previousStatus);
            history.setToStatus(FormStatus.Approved);
            history.setEventType("Approved by Office (Bulk)");
            history.setPerformedBy(auditName(userName));
            history.setEventTimestamp(now);
            histories.add(history);

            ActivityLogRequest activityLogRequest = new ActivityLogRequest();
            activityLogRequest.setFormId(form.getFormId());
            StudentDetails studentDetails = form.getStudentDetails();
            if (studentDetails != null) {
                activityLogRequest.setStudentId(studentDetails.getStudentId());
                activityLogRequest.setStudentName(studentDetails.getName());
                activityLogRequest.setDepartment(studentDetails.getDepartment());
                notificationItems.add(new NotificationService.BatchNotificationItem(
                    studentDetails.getRegisterNo(), "Your request has been approved.", "APPROVED", form.getFormId(), "STUDENT"
                ));
            }
            activityLogRequest.setStaffRole(Role.Office);
            activityLogRequest.setStaffName(userName);
            activityLogRequest.setAction("Approved");
            activityLogRequest.setArrivalDate(form.getArrivalDate());
            activityLogRequest.setYear(form.getYear());
            activityLogs.add(activityLogRequest);
        }

        if (!validFormIds.isEmpty()) {
            // Database-level conditional set-based BULK UPDATE
            long updateStart = System.nanoTime();
            int updatedRows = reductionFormRepo.bulkUpdateOfficeStatus(validFormIds, FormStatus.PendingOffice, FormStatus.Approved);
            long updateDurationMs = (System.nanoTime() - updateStart) / 1_000_000;
            if (updatedRows < validFormIds.size()) {
                log.warn("Office Bulk Approval concurrency discrepancy: expected {} updates but only {} rows updated. Some forms may have been concurrently processed.",
                        validFormIds.size(), updatedRows);
            }

            long batchInsertStart = System.nanoTime();
            reductionFormHistoryRepo.saveAll(histories);
            activityLogService.createLogs(activityLogs);
            notificationService.createNotificationsBatch(notificationItems);
            long batchInsertDurationMs = (System.nanoTime() - batchInsertStart) / 1_000_000;

            long totalDurationMs = (System.nanoTime() - start) / 1_000_000;
            log.info("Office Bulk Approval Performance [Total: {} ms]: fetch={} ms, bulkUpdate={} ms ({} rows), batchInserts={} ms ({} histories, {} logs, {} notifications)",
                    totalDurationMs, fetchDurationMs, updateDurationMs, updatedRows, batchInsertDurationMs, histories.size(), activityLogs.size(), notificationItems.size());
            forms.stream().filter(f -> validFormIds.contains(f.getFormId())).forEach(f -> notifyStudentTrackingUpdate(f, "Approved by Office"));
        }
    }

    public BulkRejectSummaryDTO rejectWardenBulk(List<Long> formIds, String rejectReason, String userName) {
        long start = System.nanoTime();
        validateBulkRequest(formIds);
        validateRejectReason(rejectReason);
        Integer year = resolveWardenYear(userName);

        List<Long> distinctIds = formIds.stream().filter(Objects::nonNull).distinct().toList();
        long fetchStart = System.nanoTime();
        List<ReductionForm> forms = reductionFormRepo.findByFormIdIn(distinctIds);
        long fetchDurationMs = (System.nanoTime() - fetchStart) / 1_000_000;
        Map<Long, ReductionForm> formMap = forms.stream().collect(Collectors.toMap(ReductionForm::getFormId, f -> f, (a, b) -> a));

        int selected = formIds.size();
        int rejected = 0;
        int failed = 0;

        List<Long> rejectedFormIds = new ArrayList<>();
        List<ReductionFormHistory> histories = new ArrayList<>();
        List<ActivityLogRequest> activityLogs = new ArrayList<>();
        List<NotificationService.BatchNotificationItem> notificationItems = new ArrayList<>();
        LocalDateTime now = com.hostel.MessReduction.utils.DateTimeUtil.nowLocalDateTime();
        String trimmedReason = rejectReason.trim();

        for (Long formId : formIds) {
            if (formId == null) {
                failed++;
                continue;
            }
            ReductionForm form = formMap.get(formId);
            if (form == null || !form.isActive() || form.getCurrentStatus() != FormStatus.PendingWarden) {
                failed++;
                continue;
            }
            if (year != null && !Objects.equals(form.getYear(), year)) {
                failed++;
                continue;
            }

            FormStatus previousStatus = form.getCurrentStatus();
            rejectedFormIds.add(form.getFormId());
            restoreSubmissionCountIfSubmittedToday(form.getStudentDetails(), form);

            ReductionFormHistory history = new ReductionFormHistory();
            history.setReductionForm(form);
            history.setFromStatus(previousStatus);
            history.setToStatus(FormStatus.RejectedWarden);
            history.setEventType("Rejected by Warden (Bulk)");
            history.setPerformedBy(auditName(userName));
            history.setComment(trimmedReason);
            history.setEventTimestamp(now);
            histories.add(history);

            ActivityLogRequest activityLogRequest = new ActivityLogRequest();
            activityLogRequest.setFormId(form.getFormId());
            StudentDetails studentDetails = form.getStudentDetails();
            if (studentDetails != null) {
                activityLogRequest.setStudentId(studentDetails.getStudentId());
                activityLogRequest.setStudentName(studentDetails.getName());
                activityLogRequest.setDepartment(studentDetails.getDepartment());
                notificationItems.add(new NotificationService.BatchNotificationItem(
                    studentDetails.getRegisterNo(), "Your request was rejected.\nReason:\n" + trimmedReason, "REJECTED", form.getFormId(), "STUDENT"
                ));
            }
            activityLogRequest.setStaffRole(Role.Warden);
            activityLogRequest.setStaffName(userName);
            activityLogRequest.setAction("Rejected");
            activityLogRequest.setArrivalDate(form.getArrivalDate());
            activityLogRequest.setYear(form.getYear());
            activityLogs.add(activityLogRequest);

            rejected++;
        }

        if (!rejectedFormIds.isEmpty()) {
            // Database-level conditional set-based BULK REJECT
            long updateStart = System.nanoTime();
            int updatedRows = (year != null)
                ? reductionFormRepo.bulkRejectWardenStatusWithYear(rejectedFormIds, FormStatus.PendingWarden, FormStatus.RejectedWarden, trimmedReason, year)
                : reductionFormRepo.bulkRejectWardenStatusAllYears(rejectedFormIds, FormStatus.PendingWarden, FormStatus.RejectedWarden, trimmedReason);
            long updateDurationMs = (System.nanoTime() - updateStart) / 1_000_000;

            long batchInsertStart = System.nanoTime();
            reductionFormHistoryRepo.saveAll(histories);
            activityLogService.createLogs(activityLogs);
            notificationService.createNotificationsBatch(notificationItems);
            long batchInsertDurationMs = (System.nanoTime() - batchInsertStart) / 1_000_000;

            long totalDurationMs = (System.nanoTime() - start) / 1_000_000;
            log.info("Warden Bulk Reject Performance [Total: {} ms]: fetch={} ms, bulkReject={} ms ({} rows), batchInserts={} ms ({} histories, {} logs, {} notifications), selected={}, rejected={}, failed={}",
                    totalDurationMs, fetchDurationMs, updateDurationMs, updatedRows, batchInsertDurationMs, histories.size(), activityLogs.size(), notificationItems.size(), selected, rejected, failed);
            forms.stream().filter(f -> rejectedFormIds.contains(f.getFormId())).forEach(f -> notifyStudentTrackingUpdate(f, "Rejected by Warden: " + trimmedReason));
        }

        return new BulkRejectSummaryDTO(selected, rejected, failed);
    }

    public BulkRejectSummaryDTO rejectDeputyWardenBulk(List<Long> formIds, String rejectReason, String userName) {
        long start = System.nanoTime();
        validateBulkRequest(formIds);
        validateRejectReason(rejectReason);
        validateDeputyWardenUser(userName);

        List<Long> distinctIds = formIds.stream().filter(Objects::nonNull).distinct().toList();
        long fetchStart = System.nanoTime();
        List<ReductionForm> forms = reductionFormRepo.findByFormIdIn(distinctIds);
        long fetchDurationMs = (System.nanoTime() - fetchStart) / 1_000_000;
        Map<Long, ReductionForm> formMap = forms.stream().collect(Collectors.toMap(ReductionForm::getFormId, f -> f, (a, b) -> a));

        int selected = formIds.size();
        int rejected = 0;
        int failed = 0;

        List<Long> rejectedFormIds = new ArrayList<>();
        List<ReductionFormHistory> histories = new ArrayList<>();
        List<ActivityLogRequest> activityLogs = new ArrayList<>();
        List<NotificationService.BatchNotificationItem> notificationItems = new ArrayList<>();
        LocalDateTime now = com.hostel.MessReduction.utils.DateTimeUtil.nowLocalDateTime();
        String trimmedReason = rejectReason.trim();

        for (Long formId : formIds) {
            if (formId == null) {
                failed++;
                continue;
            }
            ReductionForm form = formMap.get(formId);
            if (form == null || !form.isActive() || form.getCurrentStatus() != FormStatus.PendingDeputyWarden) {
                failed++;
                continue;
            }
            if (!Objects.equals(form.getAssignedDeputyWarden(), userName)) {
                failed++;
                continue;
            }

            FormStatus previousStatus = form.getCurrentStatus();
            rejectedFormIds.add(form.getFormId());
            restoreSubmissionCountIfSubmittedToday(form.getStudentDetails(), form);

            ReductionFormHistory history = new ReductionFormHistory();
            history.setReductionForm(form);
            history.setFromStatus(previousStatus);
            history.setToStatus(FormStatus.RejectedDeputyWarden);
            history.setEventType("Rejected by Deputy Warden (Bulk)");
            history.setPerformedBy(auditName(userName));
            history.setComment(trimmedReason);
            history.setEventTimestamp(now);
            histories.add(history);

            ActivityLogRequest activityLogRequest = new ActivityLogRequest();
            activityLogRequest.setFormId(form.getFormId());
            StudentDetails studentDetails = form.getStudentDetails();
            if (studentDetails != null) {
                activityLogRequest.setStudentId(studentDetails.getStudentId());
                activityLogRequest.setStudentName(studentDetails.getName());
                activityLogRequest.setDepartment(studentDetails.getDepartment());
                notificationItems.add(new NotificationService.BatchNotificationItem(
                    studentDetails.getRegisterNo(), "Your request was rejected.\nReason:\n" + trimmedReason, "REJECTED", form.getFormId(), "STUDENT"
                ));
            }
            activityLogRequest.setStaffRole(Role.DeputyWarden);
            activityLogRequest.setStaffName(userName);
            activityLogRequest.setAction("Rejected");
            activityLogRequest.setArrivalDate(form.getArrivalDate());
            activityLogRequest.setYear(form.getYear());
            activityLogs.add(activityLogRequest);

            rejected++;
        }

        if (!rejectedFormIds.isEmpty()) {
            // Database-level conditional set-based BULK REJECT
            long updateStart = System.nanoTime();
            int updatedRows = reductionFormRepo.bulkRejectDeputyWardenStatus(rejectedFormIds, FormStatus.PendingDeputyWarden, FormStatus.RejectedDeputyWarden, trimmedReason, userName);
            long updateDurationMs = (System.nanoTime() - updateStart) / 1_000_000;

            long batchInsertStart = System.nanoTime();
            reductionFormHistoryRepo.saveAll(histories);
            activityLogService.createLogs(activityLogs);
            notificationService.createNotificationsBatch(notificationItems);
            long batchInsertDurationMs = (System.nanoTime() - batchInsertStart) / 1_000_000;

            long totalDurationMs = (System.nanoTime() - start) / 1_000_000;
            log.info("Deputy Warden Bulk Reject Performance [Total: {} ms]: fetch={} ms, bulkReject={} ms ({} rows), batchInserts={} ms ({} histories, {} logs, {} notifications), selected={}, rejected={}, failed={}",
                    totalDurationMs, fetchDurationMs, updateDurationMs, updatedRows, batchInsertDurationMs, histories.size(), activityLogs.size(), notificationItems.size(), selected, rejected, failed);
            forms.stream().filter(f -> rejectedFormIds.contains(f.getFormId())).forEach(f -> notifyStudentTrackingUpdate(f, "Rejected by Deputy Warden: " + trimmedReason));
        }

        return new BulkRejectSummaryDTO(selected, rejected, failed);
    }

    public BulkRejectSummaryDTO rejectOfficeBulk(List<Long> formIds, String rejectReason, String userName) {
        long start = System.nanoTime();
        validateBulkRequest(formIds);
        validateRejectReason(rejectReason);
        validateOfficeUser(userName);

        List<Long> distinctIds = formIds.stream().filter(Objects::nonNull).distinct().toList();
        long fetchStart = System.nanoTime();
        List<ReductionForm> forms = reductionFormRepo.findByFormIdIn(distinctIds);
        long fetchDurationMs = (System.nanoTime() - fetchStart) / 1_000_000;
        Map<Long, ReductionForm> formMap = forms.stream().collect(Collectors.toMap(ReductionForm::getFormId, f -> f, (a, b) -> a));

        int selected = formIds.size();
        int rejected = 0;
        int failed = 0;

        List<Long> rejectedFormIds = new ArrayList<>();
        List<ReductionFormHistory> histories = new ArrayList<>();
        List<ActivityLogRequest> activityLogs = new ArrayList<>();
        List<NotificationService.BatchNotificationItem> notificationItems = new ArrayList<>();
        LocalDateTime now = com.hostel.MessReduction.utils.DateTimeUtil.nowLocalDateTime();
        String trimmedReason = rejectReason.trim();

        for (Long formId : formIds) {
            if (formId == null) {
                failed++;
                continue;
            }
            ReductionForm form = formMap.get(formId);
            if (form == null || !form.isActive() || form.getCurrentStatus() != FormStatus.PendingOffice) {
                failed++;
                continue;
            }

            FormStatus previousStatus = form.getCurrentStatus();
            rejectedFormIds.add(form.getFormId());
            restoreSubmissionCountIfSubmittedToday(form.getStudentDetails(), form);

            ReductionFormHistory history = new ReductionFormHistory();
            history.setReductionForm(form);
            history.setFromStatus(previousStatus);
            history.setToStatus(FormStatus.RejectedOffice);
            history.setEventType("Rejected by Office (Bulk)");
            history.setPerformedBy(auditName(userName));
            history.setComment(trimmedReason);
            history.setEventTimestamp(now);
            histories.add(history);

            ActivityLogRequest activityLogRequest = new ActivityLogRequest();
            activityLogRequest.setFormId(form.getFormId());
            StudentDetails studentDetails = form.getStudentDetails();
            if (studentDetails != null) {
                activityLogRequest.setStudentId(studentDetails.getStudentId());
                activityLogRequest.setStudentName(studentDetails.getName());
                activityLogRequest.setDepartment(studentDetails.getDepartment());
                notificationItems.add(new NotificationService.BatchNotificationItem(
                    studentDetails.getRegisterNo(), "Your request was rejected.\nReason:\n" + trimmedReason, "REJECTED", form.getFormId(), "STUDENT"
                ));
            }
            activityLogRequest.setStaffRole(Role.Office);
            activityLogRequest.setStaffName(userName);
            activityLogRequest.setAction("Rejected");
            activityLogRequest.setArrivalDate(form.getArrivalDate());
            activityLogRequest.setYear(form.getYear());
            activityLogs.add(activityLogRequest);

            rejected++;
        }

        if (!rejectedFormIds.isEmpty()) {
            // Database-level conditional set-based BULK REJECT
            long updateStart = System.nanoTime();
            int updatedRows = reductionFormRepo.bulkRejectOfficeStatus(rejectedFormIds, FormStatus.PendingOffice, FormStatus.RejectedOffice, trimmedReason);
            long updateDurationMs = (System.nanoTime() - updateStart) / 1_000_000;

            long batchInsertStart = System.nanoTime();
            reductionFormHistoryRepo.saveAll(histories);
            activityLogService.createLogs(activityLogs);
            notificationService.createNotificationsBatch(notificationItems);
            long batchInsertDurationMs = (System.nanoTime() - batchInsertStart) / 1_000_000;

            long totalDurationMs = (System.nanoTime() - start) / 1_000_000;
            log.info("Office Bulk Reject Performance [Total: {} ms]: fetch={} ms, bulkReject={} ms ({} rows), batchInserts={} ms ({} histories, {} logs, {} notifications), selected={}, rejected={}, failed={}",
                    totalDurationMs, fetchDurationMs, updateDurationMs, updatedRows, batchInsertDurationMs, histories.size(), activityLogs.size(), notificationItems.size(), selected, rejected, failed);
            forms.stream().filter(f -> rejectedFormIds.contains(f.getFormId())).forEach(f -> notifyStudentTrackingUpdate(f, "Rejected by Office: " + trimmedReason));
        }

        return new BulkRejectSummaryDTO(selected, rejected, failed);
    }

    /**
     * The position plus the signed-in person acting in it, e.g. "deputyWarden3 (A. Kumar, STF012)",
     * so history records who acted even though several people may share a position over time.
     */
    private String auditName(String positionUsername) {
        org.springframework.security.core.Authentication auth =
                org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof com.hostel.MessReduction.security.StaffUserDetails sud
                && positionUsername != null && positionUsername.equals(sud.getUsername())) {
            return sud.getAuditName();
        }
        return positionUsername;
    }

    private void saveFormHistory(ReductionForm form, String eventType, FormStatus fromStatus, FormStatus toStatus, String performedBy, String comment) {
        ReductionFormHistory history = new ReductionFormHistory();
        history.setReductionForm(form);
        history.setFromStatus(fromStatus);
        history.setToStatus(toStatus);
        history.setEventType(eventType);
        history.setPerformedBy(auditName(performedBy));
        history.setComment(comment);
        history.setEventTimestamp(com.hostel.MessReduction.utils.DateTimeUtil.nowLocalDateTime());
        reductionFormHistoryRepo.save(history);
    }

    private void createActivityLog(ReductionForm form, Role staffRole, String staffName, String action) {
        ActivityLogRequest activityLogRequest = new ActivityLogRequest();
        activityLogRequest.setFormId(form.getFormId());
        StudentDetails studentDetails = form.getStudentDetails();
        if (studentDetails != null) {
            activityLogRequest.setStudentId(studentDetails.getStudentId());
            activityLogRequest.setStudentName(studentDetails.getName());
            activityLogRequest.setDepartment(studentDetails.getDepartment());
        }
        activityLogRequest.setStaffRole(staffRole);
        activityLogRequest.setStaffName(staffName);
        activityLogRequest.setAction(action);
        activityLogRequest.setArrivalDate(form.getArrivalDate());
        activityLogRequest.setYear(form.getYear());
        activityLogService.createLog(activityLogRequest);
    }

    private ReductionFormHistoryResDTO mapHistoryToDTO(ReductionFormHistory history, com.hostel.MessReduction.utils.ActorNames names) {
        boolean auto = "AUTO_ACCEPT".equals(history.getEventType());
        String stage = history.getFromStatus() == FormStatus.PendingDeputyWarden ? "Deputy Warden" : "Warden";
        return new ReductionFormHistoryResDTO(
                history.getId(),
                history.getReductionForm() != null ? history.getReductionForm().getFormId() : null,
                history.getFromStatus(),
                history.getToStatus(),
                auto ? "Approved by " + stage : history.getEventType(),
                auto ? names.decidedBy(history, history.getReductionForm()) : names.text(history.getPerformedBy()),
                auto ? null : history.getComment(),
                history.getEventTimestamp()
        );
    }

    public void autoDeactivateAllExpiredForms() {
        LocalDateTime now = com.hostel.MessReduction.utils.DateTimeUtil.nowLocalDateTime();
        reductionFormRepo.deactivateExpiredForms(now.toLocalDate(), now.toLocalTime());
        reductionFormRepo.deactivateExpiredFormHistories();
    }

    private void checkSubmissionLimit(StudentDetails student) {
        boolean reset = student.resetSubmissionCountIfNewDay();

        int totalCount = student.getDailySubmissionCount() != null ? student.getDailySubmissionCount() : 0;
        int granted = student.getExtraSubmissionGranted() != null ? student.getExtraSubmissionGranted() : 0;
        int dailyLimit = getDailySubmissionLimit();
        int maxAllowed = dailyLimit + granted;

        if (totalCount >= maxAllowed) {
            if (reset) {
                studentDetailsRepo.save(student);
            }
            throw new BadRequestException("You have reached the maximum limit of " + dailyLimit + " mess reduction requests.\n\nIf you need one more today, ask for an extra submission. The hostel office decides it.");
        }

        student.setDailySubmissionCount(totalCount + 1);
        student.setLastSubmissionDate(com.hostel.MessReduction.utils.DateTimeUtil.nowLocalDate());
        studentDetailsRepo.save(student);
    }

    private void validateNewSubmission(Long studentId, ReductionFormReqDTO dto, StudentDetails student) {

        autoDeactivateAllExpiredForms();

        // 1. Validate payload first before modifying submission limit
        validateResubmitPayload(dto);
        requireNoOverlapWithApproved(studentId, dto, null);

        // 2. Check if there is any active form for this student that is NOT rejected
        List<ReductionForm> activeForms = reductionFormRepo.findByStudentDetailsStudentIdAndIsActiveTrue(studentId);
        boolean hasPendingOrApproved = activeForms.stream()
                .anyMatch(form -> !isRejectedStatus(form.getCurrentStatus()));

        if (hasPendingOrApproved) {
            throw new StatusAlreadyPendingException("You already have an active mess reduction request. New requests can be submitted after your arrival date and time.");
        }

        // 3. Check and increment submission limit on locked student row
        checkSubmissionLimit(student);
    }


    public void expireReductionForms() {
        autoDeactivateAllExpiredForms();
    }

    /**
     * Requests whose return day is more than four months ago are archived, not deleted: Mess
     * Reduction no longer shows them, but they stay in the database with their history, so a
     * reopened old mess bill still finds its approved reductions.
     */
    @Transactional
    public void cleanUpExpiredRequests() {
        LocalDate thresholdDate = com.hostel.MessReduction.utils.DateTimeUtil.nowLocalDate().minusMonths(4);
        int archived = reductionFormRepo.archiveArrivedBefore(thresholdDate,
                com.hostel.MessReduction.utils.DateTimeUtil.nowLocalDateTime());
        if (archived > 0) {
            log.info("{} mess reduction request(s) archived (returned before {})", archived, thresholdDate);
        }
    }

    /** What the office report lists. A null or empty value means no limit; dates are leaving days. */
    public record ReportFilter(LocalDate from, LocalDate to, Gender hostel, List<String> departments, List<Integer> years) {
        public static final ReportFilter ALL = new ReportFilter(null, null, null, null, null);

        boolean covers(ReductionForm f) {
            StudentDetails s = f.getStudentDetails();
            return (hostel == null || (s != null && s.getGender() == hostel))
                    && (departments == null || departments.isEmpty() || (s != null && departments.contains(s.getDepartment())))
                    && (years == null || years.isEmpty() || years.contains(f.getYear()));
        }
    }

    /** Approved reductions for the preview and the Excel file, so both always list the same. */
    public List<ReductionFormResDTO> getOfficeReportData(ReportFilter filter) {
        if (filter.from() != null && filter.to() != null && filter.from().isAfter(filter.to())) {
            throw new BadRequestException("The start date must be on or before the end date.");
        }
        LocalDate today = com.hostel.MessReduction.utils.DateTimeUtil.nowLocalDate();
        List<ReductionForm> reports = reductionFormRepo.findByCurrentStatusAndLeaveDateBetweenOrderByLeaveDateAsc(
                FormStatus.Approved,
                filter.from() != null ? filter.from() : today.minusMonths(4),
                filter.to() != null ? filter.to() : today.plusYears(5)
        );
        int adminN = getHolidayDeductionDays();
        var names = new com.hostel.MessReduction.utils.ActorNames(staffUsersRepo);
        return reports.stream()
                .filter(filter::covers)
                .map(form -> names.addTo(ReductionFormMapper.mapToOfficeReportDTO(form, adminN), form, true))
                .toList();
    }

    private boolean canAccessApprovedForm(ReductionForm form) {
        // If form is not approved, it can be accessed
        if (form.getCurrentStatus() != FormStatus.Approved) {
            return true;
        }

        // If form is approved, check if current date > arrival date
        // If current date > arrival date, form cannot be accessed
        LocalDate currentDate = com.hostel.MessReduction.utils.DateTimeUtil.nowLocalDate();
        return !currentDate.isAfter(form.getArrivalDate());
    }

    private void validateResubmitPayload(ReductionFormReqDTO dto) {
        if (dto.getLeaveDate().isBefore(com.hostel.MessReduction.utils.DateTimeUtil.nowLocalDate())) {
            throw new DateNotValidException("From Date cannot be before today");
        }
        if (dto.getToDate() != null && dto.getToDate().isBefore(dto.getLeaveDate())) {
            throw new DateNotValidException("To Date cannot be before From Date");
        }
        if (dto.getToDate() != null && dto.getArrivalDate().isBefore(dto.getToDate())) {
            throw new DateNotValidException("Arrival Date must be greater than or equal to To Date");
        }
        calculateTotalLeaves(dto, getHolidayDeductionDays());
    }

    /** Requests a student may submit per day (DAILY_SUBMISSION_LIMIT, set in GCES Office; default 3). */
    public int getDailySubmissionLimit() {
        if (systemSettingsRepo == null) {
            return 3;
        }
        // The row is created at startup (StaffDataInitializer) and changed only from GCES Office,
        // which validates the value. Reaching the fallback means the table was edited by hand.
        return systemSettingsRepo.findById("DAILY_SUBMISSION_LIMIT")
                .map(setting -> {
                    try {
                        return Math.max(1, Integer.parseInt(setting.getSettingValue().trim()));
                    } catch (Exception e) {
                        log.error(
                                "DAILY_SUBMISSION_LIMIT '{}' is not a number; using 3. Set it again in GCES Office.", setting.getSettingValue());
                        return 3;
                    }
                })
                .orElseGet(() -> {
                    log.error(
                            "DAILY_SUBMISSION_LIMIT is missing from mr_system_settings; using 3. Restart Mess Reduction to recreate it, or set it in GCES Office.");
                    return 3;
                });
    }

    private int getHolidayDeductionDays() {
        if (systemSettingsRepo == null) {
            return 3;
        }
        return systemSettingsRepo.findById("HOLIDAY_DEDUCTION_DAYS")
                .map(setting -> {
                    try {
                        return Math.max(0, Integer.parseInt(setting.getSettingValue()));
                    } catch (Exception e) {
                        return 3;
                    }
                })
                .orElse(3);
    }

    /**
     * Reduced days: the days between the leaving day and the arrival day (both of
     * which are billed) minus the deduction n. See utils.ReducedDays.
     */
    private long calculateTotalLeaves(ReductionFormReqDTO dto, int n) {
        long reduced = com.hostel.MessReduction.utils.ReducedDays.reduced(dto.getLeaveDate(), dto.getToDate(), dto.getArrivalDate(), n);
        if (reduced > 0) {
            return reduced;
        }
        throw new TotalLeaveDateCountException("Mess reduction needs more than " + n + " days between the day you leave and the day you return (both of those days are billed).");
    }

    private void validateBulkRequest(List<Long> formIds) {
        if (formIds == null || formIds.isEmpty()) {
            throw new BadRequestException("Form ID list cannot be empty");
        }
    }

    private String requireEditAction(String action) {
        if (!"EditAndApprove".equals(action)) throw new BadRequestException("Choose Edit and approve to change the dates.");
        return ACTION_APPROVE;
    }

    private void correctDates(ReductionForm form, ApprovalDateEdit edit, String username, String role) {
        Integer stored = com.hostel.MessReduction.utils.ReducedDays.deductionOf(form);
        int deduction = stored == null ? getHolidayDeductionDays() : Math.max(0, stored);
        long days = edit.validate(form, com.hostel.MessReduction.utils.DateTimeUtil.nowLocalDate(), deduction);
        String old = form.getLeaveDate() + " " + form.getLeaveTime() + " to " + form.getArrivalDate() + " " + form.getArrivalTime();
        String updated = edit.leaveDate() + " " + edit.leaveTime() + " to " + edit.arrivalDate() + " " + edit.arrivalTime();
        form.setLeaveDate(edit.leaveDate());
        form.setLeaveTime(edit.leaveTime());
        form.setArrivalDate(edit.arrivalDate());
        form.setArrivalTime(edit.arrivalTime());
        form.setToDate(edit.arrivalDate().minusDays(1));
        form.setHolidayDeductionDays(deduction);
        form.setTotalHolidays(days);
        requireNoApprovedOverlap(form);

        var auth = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        String name = auth != null && auth.getPrincipal() instanceof com.hostel.MessReduction.security.StaffUserDetails staff
                && username.equals(staff.getUsername()) ? staff.displayName() : username;
        String detail = name + "\nPrevious: " + old + "\nUpdated: " + updated + "\n"
                + days + " reduction day" + (days == 1 ? "" : "s") + ". Reason: " + edit.reason().strip();
        saveFormHistory(form, "Dates corrected by " + role, form.getCurrentStatus(), form.getCurrentStatus(), username, detail);
        String notice = role + " " + name.substring(0, Math.min(name.length(), 60)) + " changed your leave from " + old
                + " to " + updated + ". See Details for the reason.";
        // Different approvers can correct the same request within the notification cooldown.
        String kind = switch (form.getCurrentStatus()) {
            case PendingDeputyWarden -> "DATES_CHANGED_DEPUTY";
            case PendingWarden -> "DATES_CHANGED_WARDEN";
            case PendingOffice -> "DATES_CHANGED_OFFICE";
            default -> throw new InvalidStatusException("Only a pending request can be corrected.");
        };
        notificationService.createNotification(form.getStudentDetails().getRegisterNo(), notice, kind, form.getFormId());
    }

    private void validateApproveAction(String action, String rejectMessage) {
        if (action == null || action.isBlank()) {
            throw new BadRequestException("Action is required");
        }
        if (ACTION_APPROVE.equalsIgnoreCase(action)) {
            return;
        }
        if (ACTION_REJECT.equalsIgnoreCase(action)) {
            throw new InvalidActionException(rejectMessage);
        }
        throw new InvalidActionException("Invalid action");
    }

    private void validateRejectReason(String rejectReason) {
        if (rejectReason == null || rejectReason.isBlank()) {
            throw new BadRequestException("Enter a reason. The student sees it with the decision.");
        }
        int letters = rejectReason.trim().length();
        if (letters > REJECT_REASON_MAX) {
            throw new BadRequestException("The reason is too long: " + letters + " letters. Write at most " + REJECT_REASON_MAX + " letters.");
        }
    }

    private ReductionForm getFormOrThrow(Long formId) {
        return reductionFormRepo.findByIdForUpdate(formId)
                .filter(form -> form.isActive())
                .orElseThrow(() -> new ReductionFormNotFoundException("Form not found"));
    }

    private void validateCurrentStatus(ReductionForm form, FormStatus expectedStatus, String message) {
        if (!Objects.equals(form.getCurrentStatus(), expectedStatus)) {
            throw new InvalidStatusException(message);
        }
        if (PENDING_STATUSES.contains(expectedStatus) && isPastLeavingDay(form)) {
            throw new InvalidStatusException("This request expired at the end of its leaving day (" + form.getLeaveDate()
                    + ") because it was not fully approved by then.");
        }
    }

    private static boolean isPastLeavingDay(ReductionForm form) {
        return form.getLeaveDate() != null
                && form.getLeaveDate().isBefore(com.hostel.MessReduction.utils.DateTimeUtil.nowLocalDate());
    }

    /**
     * Refuses a request when nobody holds the deputy warden responsibility for the
     * student's hostel and year: it would wait in a queue no one reviews. Skipped when the
     * central identity tables are not configured.
     */
    private void requireDeputyWarden(Gender gender, Integer year) {
        String reason = deputyWardenGapReason(gender, year);
        if (reason != null) throw new BadRequestException(reason);
    }

    /** Why a student of this hostel and year cannot apply now, or null. */
    public String deputyWardenGapReason(Gender gender, Integer year) {
        if (centralIdentityService == null || gender == null || year == null || !centralIdentityService.isAvailable()) return null;
        if (!centralIdentityService.holdersOf("DEPUTY_WARDEN", gender.name(), year).isEmpty()) return null;
        return "Mess reduction requests cannot be sent now: no deputy warden is assigned for "
                + (gender == Gender.FEMALE ? "Girls" : "Boys") + " hostel, Year " + year + ". Please contact the hostel office.";
    }

    /**
     * Refuses a request whose stay away overlaps an approved one of the same student. The
     * leaving and arrival days themselves may touch (arrive in the morning, leave again).
     */
    private void requireNoOverlapWithApproved(Long studentId, ReductionFormReqDTO dto, Long exceptFormId) {
        if (dto.getLeaveDate() == null || dto.getArrivalDate() == null) return;
        for (ReductionForm f : reductionFormRepo.findByStudentDetailsStudentId(studentId)) {
            if (f.getCurrentStatus() != FormStatus.Approved || f.isDeletedByStudent()) continue;
            if (exceptFormId != null && exceptFormId.equals(f.getFormId())) continue;
            if (f.getLeaveDate() == null || f.getArrivalDate() == null) continue;
            if (dto.getLeaveDate().isBefore(f.getArrivalDate()) && dto.getArrivalDate().isAfter(f.getLeaveDate())) {
                throw new BadRequestException("These dates overlap your approved request #" + f.getFormId() + " ("
                        + f.getLeaveDate() + " to " + f.getArrivalDate() + "). Choose dates outside it.");
            }
        }
    }

    /**
     * Before the final approval: the student may not already have an approved request whose
     * stay away overlaps this one (two requests could be pending together, for example after
     * a resubmit that older versions allowed). Leaving and arrival days may touch.
     */
    private void requireNoApprovedOverlap(ReductionForm form) {
        if (form.getStudentDetails() == null) return;
        for (ReductionForm other : reductionFormRepo.findByStudentDetailsStudentId(form.getStudentDetails().getStudentId())) {
            if (other.getFormId().equals(form.getFormId())) continue;
            if (other.getCurrentStatus() != FormStatus.Approved || other.isDeletedByStudent()) continue;
            if (overlaps(form, other)) {
                throw new BadRequestException("Request #" + form.getFormId() + " overlaps the student's approved request #"
                        + other.getFormId() + " (" + other.getLeaveDate() + " to " + other.getArrivalDate()
                        + "). Reject it, or ask the student to send dates outside the approved request.");
            }
        }
    }

    private static boolean overlaps(ReductionForm a, ReductionForm b) {
        if (a.getLeaveDate() == null || a.getArrivalDate() == null || b.getLeaveDate() == null || b.getArrivalDate() == null) return false;
        return a.getLeaveDate().isBefore(b.getArrivalDate()) && a.getArrivalDate().isAfter(b.getLeaveDate());
    }

    private static boolean sameStudent(ReductionForm a, ReductionForm b) {
        return a.getStudentDetails() != null && b.getStudentDetails() != null
                && a.getStudentDetails().getStudentId().equals(b.getStudentDetails().getStudentId());
    }

    /**
     * Expires every request still waiting for approval after the end of its leaving day
     * (midnight, hostel time), and tells the student. Run every minute and on start-up.
     * Returns how many expired.
     */
    @Transactional
    public int expireOverdueRequests() {
        java.time.LocalDate today = com.hostel.MessReduction.utils.DateTimeUtil.nowLocalDate();
        int n = 0;
        for (ReductionForm form : reductionFormRepo.overduePending(PENDING_STATUSES, today)) {
            FormStatus previous = form.getCurrentStatus();
            form.setCurrentStatus(FormStatus.Expired);
            form.setActive(false);
            reductionFormRepo.save(form);
            saveFormHistory(form, "Expired", previous, FormStatus.Expired, "system",
                    "Not fully approved by the end of the leaving day (" + form.getLeaveDate() + ")");
            if (form.getStudentDetails() != null) {
                notificationService.createNotification(form.getStudentDetails().getRegisterNo(),
                        "Your mess reduction request (" + form.getLeaveDate() + " to " + form.getArrivalDate()
                                + ") expired: it was not fully approved by the end of your leaving day. You can send a new request.",
                        "EXPIRED", form.getFormId());
            }
            n++;
        }
        if (n > 0) log.info("{} mess reduction request(s) expired at the end of their leaving day", n);
        return n;
    }

    /**
     * After a promotion, requests still waiting move with the student: their year follows the
     * hostel records, and one waiting for a deputy warden goes to the new year's deputy
     * warden, who is told. Run every few minutes and on start-up. Returns how many moved.
     */
    @Transactional
    public int forwardPendingAfterPromotion() {
        if (centralIdentityService == null || !centralIdentityService.isAvailable()) return 0;
        int n = 0;
        for (ReductionForm form : reductionFormRepo.findByCurrentStatusInAndIsActiveTrue(PENDING_STATUSES)) {
            StudentDetails st = form.getStudentDetails();
            if (st == null || st.getGender() == null) continue;
            Integer now = centralIdentityService.currentYearByRegisterNo(st.getRegisterNo()).orElse(null);
            if (now == null || now < 1 || now > 4 || now.equals(form.getYear())) continue;
            Integer before = form.getYear();
            form.setYear(now);
            String note = "Student promoted from year " + before + " to year " + now;
            if (form.getCurrentStatus() == FormStatus.PendingDeputyWarden) {
                form.setAssignedDeputyWarden(resolveAssignedDeputyWarden(st.getGender(), now));
                note += "; forwarded to " + (st.getGender() == Gender.FEMALE ? "Girls" : "Boys") + " hostel, Year " + now + " deputy warden";
            }
            reductionFormRepo.save(form);
            saveFormHistory(form, "Forwarded after promotion", form.getCurrentStatus(), form.getCurrentStatus(), "system", note);
            if (form.getCurrentStatus() == FormStatus.PendingDeputyWarden) {
                sendWorkflowNotifications(form);
            }
            n++;
        }
        if (n > 0) log.info("{} waiting mess reduction request(s) moved to the students' new year", n);
        return n;
    }

    /** What one person is told at a set hour (StaffCountJob). */
    public record StaffCount(String userId, String title, String text) {}

    /**
     * How many requests wait for each person now, from the responsibilities given in GCES
     * Office at this moment: someone added today is told before their first sign-in, someone
     * removed or replaced is not. One notice per person, even with several responsibilities;
     * people with nothing waiting are left out. Extra submission requests are the hostel
     * office's work; the administrator only views, so has no count.
     */
    public List<StaffCount> staffPendingCounts() {
        if (centralIdentityService == null || staffPositionService == null) return List.of();
        List<ReductionForm> pending = reductionFormRepo.findByCurrentStatusInAndIsActiveTrue(PENDING_STATUSES).stream()
                .filter(f -> !isPastLeavingDay(f)).toList();
        long extra = extraRequests == null ? 0 : extraRequests.countByStatusAndCreatedAtGreaterThanEqual(
                com.hostel.MessReduction.Entity.RequestStatus.PENDING, com.hostel.MessReduction.utils.DateTimeUtil.nowLocalDate().atStartOfDay());
        List<StaffCount> result = new ArrayList<>();
        if (pending.isEmpty() && extra == 0) return result;
        centralIdentityService.activeStaffAssignments().forEach((userId, assignments) -> {
            // A request may be covered by two of a person's responsibilities; the title counts it once.
            java.util.Set<ReductionForm> mine = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
            List<String> lines = new ArrayList<>();
            long extraForMe = 0;
            for (StaffPositionService.Position p : staffPositionService.positionsFor(assignments)) {
                List<ReductionForm> here = pending.stream().filter(f -> waitsFor(f, p.staff())).toList();
                mine.addAll(here);
                if (!here.isEmpty()) lines.add(waiting(here.size(), "mess reduction request") + " for you as " + p.label() + ".");
                if (p.role() == Role.Office && extra > 0) {
                    extraForMe = extra;
                    lines.add(waiting(extra, "extra submission request") + " for the Hostel Office. Decide in GCES Office before midnight.");
                }
            }
            if (lines.isEmpty()) return;
            if (!mine.isEmpty()) lines.add("A request not approved by the end of its leaving day expires.");
            long total = mine.size() + extraForMe;
            result.add(new StaffCount(userId, total + (total == 1 ? " request pending" : " requests pending"), String.join("\n", lines)));
        });
        return result;
    }

    private static boolean waitsFor(ReductionForm f, StaffUsers position) {
        return switch (position.getRole()) {
            case DeputyWarden -> f.getCurrentStatus() == FormStatus.PendingDeputyWarden
                    && position.getUserName().equals(f.getAssignedDeputyWarden());
            case Warden -> f.getCurrentStatus() == FormStatus.PendingWarden
                    && (position.getYear() == null || position.getYear().equals(f.getYear()));
            case Office -> f.getCurrentStatus() == FormStatus.PendingOffice;
            case ADMIN -> false;
        };
    }

    private static String waiting(long n, String what) {
        return n + " " + what + (n == 1 ? " is waiting" : "s are waiting");
    }

    private boolean isRejectedStatus(FormStatus status) {
        return status == FormStatus.RejectedWarden || status == FormStatus.RejectedDeputyWarden || status == FormStatus.RejectedOffice;
    }

    /** The year a warden position reviews, or null when it reviews all years. */
    private Integer resolveWardenYear(String userName) {
        return positionWithRole(userName, Role.Warden).getYear();
    }

    /** A warden position with no year covers all years. */
    private static boolean wardenCovers(StaffUsers warden, Integer year) {
        return warden.getYear() == null || warden.getYear().equals(year);
    }

    /** The position the session works in, if it has the given role; otherwise the user is refused. */
    private StaffUsers positionWithRole(String userName, Role role) {
        if (userName == null) {
            throw new UnauthorizedUserException("Unauthorized user");
        }
        return staffUsersRepo.findByUserName(userName)
                .filter(p -> p.getRole() == role)
                .orElseThrow(() -> new UnauthorizedUserException("Unauthorized user"));
    }

    private void validateWardenYear(ReductionForm form, Integer year) {
        if (year != null && !Objects.equals(form.getYear(), year)) {
            throw new UnauthorizedUserException("Unauthorized access");
        }
    }

    private int resolveDeputyWardenYear(String userName) {
        StaffUsers position = positionWithRole(userName, Role.DeputyWarden);
        if (position.getYear() == null) {
            throw new UnauthorizedUserException("Unauthorized user");
        }
        return position.getYear();
    }

    private String resolveAssignedDeputyWarden(Gender gender, Integer year) {
        if (gender == null || year == null) {
            throw new BadRequestException("Student gender and year are required for deputy warden routing");
        }
        // The queue for the student's hostel and year; it is created the first time it is needed,
        // so the request waits there until the office assigns a deputy warden in GCES Office.
        if (staffPositionService != null) {
            return staffPositionService.deputyQueue(gender, year).getUserName();
        }
        return staffUsersRepo.findByRoleAndGenderAndYearOrderByUserIdAsc(Role.DeputyWarden, gender, year).stream()
                .findFirst()
                .map(StaffUsers::getUserName)
                .orElseThrow(() -> new BadRequestException("Unable to assign a deputy warden for the given gender and year"));
    }

    private void validateAssignedDeputyWarden(ReductionForm form, String userName) {
        if (!Objects.equals(form.getAssignedDeputyWarden(), userName)) {
            throw new UnauthorizedUserException("Unauthorized access");
        }
    }

    private void validateDeputyWardenUser(String userName) {
        positionWithRole(userName, Role.DeputyWarden);
    }

    static final String OFFICE_VISIT_TYPE = "OFFICE_VISIT";
    /** Stored in mr_app_notification.message, which holds at most 255 characters. */
    static final String OFFICE_VISIT_MESSAGE = "Your request is now with the hostel office. Visit the office in person with your latest mess bill payment receipt for the final check; approval is given only after it. If your mess reduction falls during your examinations, also bring your hall ticket.";

    /** The request reached the hostel office: the student must now come in person with the receipt. */
    private void notifyReachedOffice(ReductionForm form) {
        if (form.getStudentDetails() == null) return;
        notificationService.createNotification(form.getStudentDetails().getRegisterNo(), OFFICE_VISIT_MESSAGE, OFFICE_VISIT_TYPE, form.getFormId());
    }

    /**
     * Records what the officer checked in person for a request waiting for the office:
     * the visit, cleared mess bill dues and the payment receipt. Each save replaces the
     * last one and is kept in the request history with the officer's name.
     */
    public ReductionFormResDTO recordOfficeVerification(Long formId, OfficeVerificationReqDTO req, String userName) {
        validateOfficeUser(userName);
        ReductionForm form = reductionFormRepo.findByIdForUpdate(formId)
                .filter(ReductionForm::isActive)
                .orElseThrow(() -> new ReductionFormNotFoundException("Form not found with id: " + formId));
        validateCurrentStatus(form, FormStatus.PendingOffice, "Only a request waiting for the hostel office can be verified");
        String receipt = req.getReceiptNumber() == null ? null : req.getReceiptNumber().trim();
        String note = req.getNote() == null ? null : req.getNote().trim();
        if (receipt != null && receipt.length() > 60) throw new BadRequestException("The receipt number is too long (60 characters at most).");
        if (note != null && note.length() > 500) throw new BadRequestException("The note is too long (500 characters at most).");
        if (req.isReceiptVerified() && (receipt == null || receipt.isEmpty())) {
            throw new BadRequestException("Enter the number of the receipt you checked.");
        }
        form.setOfficeVisitConfirmed(req.isVisitedInPerson());
        form.setDuesCleared(req.isDuesCleared());
        form.setReceiptVerified(req.isReceiptVerified());
        form.setReceiptNumber(receipt == null || receipt.isEmpty() ? null : receipt);
        form.setVerificationNote(note == null || note.isEmpty() ? null : note);
        form.setVerifiedBy(auditName(userName));
        form.setVerifiedAt(com.hostel.MessReduction.utils.DateTimeUtil.nowLocalDateTime());
        reductionFormRepo.save(form);
        String summary = String.format("Visited in person: %s. Dues cleared: %s. Receipt checked: %s%s.%s",
                yesNo(form.isOfficeVisitConfirmed()), yesNo(form.isDuesCleared()), yesNo(form.isReceiptVerified()),
                form.getReceiptNumber() != null ? " (" + form.getReceiptNumber() + ")" : "",
                form.getVerificationNote() != null ? " Note: " + form.getVerificationNote() : "");
        saveFormHistory(form, "Office verification recorded", FormStatus.PendingOffice, FormStatus.PendingOffice, userName,
                summary.length() > 1000 ? summary.substring(0, 1000) : summary);
        notifyStudentTrackingUpdate(form, form.isOfficeVerified() ? "Verified at the hostel office" : "Office verification updated");
        return staffForm(form, new com.hostel.MessReduction.utils.ActorNames(staffUsersRepo));
    }

    private static String yesNo(boolean b) {
        return b ? "yes" : "no";
    }

    private void validateOfficeUser(String userName) {
        positionWithRole(userName, Role.Office);
    }

    @org.springframework.beans.factory.annotation.Autowired
    private com.hostel.MessReduction.Repo.AutoApprovalPeriodRepo periods;

    public record PeriodSummary(Long id, LocalDate fromDate, LocalDate toDate, String department,
                                String year, LocalDateTime startedAt, LocalDateTime closedAt,
                                String updatedBy, int matched, long approved, long manual) {}

    public List<PeriodSummary> approvalPeriods(String username) {
        var names = new com.hostel.MessReduction.utils.ActorNames(staffUsersRepo);
        return periods.findByUsernameOrderByIdDesc(username).stream().map(p -> {
            var decisions = p.getDecisions().values();
            return new PeriodSummary(p.getId(), p.getFromDate(), p.getToDate(), p.getDepartment(),
                    p.getYear(), p.getStartedAt(), p.getClosedAt(), names.text(p.getUpdatedBy()), decisions.size(),
                    decisions.stream().filter(d -> d == Decision.APPROVED).count(),
                    decisions.stream().filter(d -> d == Decision.MANUAL).count());
        }).toList();
    }

    public record PendingStudent(Long id, String name, String registerNo, String department,
                                 Integer year, LocalDate leaveDate, LocalDate arrivalDate) {}

    public List<PendingStudent> previewAutoApproval(String username, AutoAcceptSettingsDTO dto) {
        return matchingPending(username, dto, false).stream().map(f -> {
            var s = f.getStudentDetails();
            return new PendingStudent(f.getFormId(), s.getName(), s.getRegisterNo(), s.getDepartment(),
                    f.getYear(), f.getLeaveDate(), f.getArrivalDate());
        }).toList();
    }

    private List<ReductionForm> matchingPending(String username, AutoAcceptSettingsDTO dto, boolean lock) {
        if (dto.getToDate().isBefore(dto.getFromDate()) || dto.getToDate().isBefore(DateTimeUtil.nowLocalDate()))
            throw new BadRequestException("Choose a valid date range ending today or later.");
        if (dto.getYear() != null && !dto.getYear().matches("ALL|[1-4](,[1-4])*"))
            throw new BadRequestException("Choose a valid year.");
        StaffUsers position = staffUsersRepo.findByUserName(username)
                .orElseThrow(() -> new UnauthorizedUserException("Unknown position"));
        boolean deputy = position.getRole() == Role.DeputyWarden;
        if (!deputy && position.getRole() != Role.Warden)
            throw new UnauthorizedUserException("Only wardens can configure automatic approval.");
        var stage = deputy ? FormStatus.PendingDeputyWarden : FormStatus.PendingWarden;
        AutoAcceptSettings filter = new AutoAcceptSettings();
        filter.setDepartment(dto.getDepartment());
        filter.setYear(dto.getYear());
        java.util.function.Predicate<ReductionForm> eligible = f -> f.isActive() && !f.isDeletedByStudent()
                && f.getCurrentStatus() == stage && f.getStudentDetails() != null
                && f.getLeaveDate() != null && !isPastLeavingDay(f) && !f.getLeaveDate().isBefore(dto.getFromDate())
                && (deputy ? username.equals(f.getAssignedDeputyWarden()) : wardenCovers(position, f.getYear()))
                && isMatchingDepartmentAndYear(filter, f);
        if (!lock) return reductionFormRepo.findByCurrentStatusAndIsActiveTrue(stage).stream()
                .filter(eligible).toList();
        return reductionFormRepo.pendingIds(List.of(stage)).stream()
                .map(reductionFormRepo::findByIdForUpdate).flatMap(Optional::stream).filter(eligible).toList();
    }

    private void closePeriod(AutoAcceptSettings settings) {
        if (settings.getPeriod() != null && settings.getPeriod().getClosedAt() == null)
            settings.getPeriod().setClosedAt(DateTimeUtil.nowLocalDateTime());
    }

    private List<ReductionForm> startPeriod(AutoAcceptSettings settings, AutoAcceptSettingsDTO dto) {
        closePeriod(settings);
        if (!dto.isEnabled()) return List.of();
        var pending = matchingPending(settings.getUsername(), dto, true);
        var ids = pending.stream().map(ReductionForm::getFormId).sorted().toList();
        if (!ids.equals(dto.getPendingIds() == null ? List.of() : dto.getPendingIds().stream().sorted().toList()))
            throw new BadRequestException("Pending requests changed. Save again to review the updated list.");
        boolean manual = "MANUAL".equals(dto.getPendingChoice());
        if (!pending.isEmpty() && !manual && !"APPROVE".equals(dto.getPendingChoice()))
            throw new BadRequestException("Choose Approve all or Review manually.");
        var p = new AutoApprovalPeriod();
        p.setUsername(settings.getUsername());
        p.setUpdatedBy(settings.getUpdatedBy());
        p.setFromDate(settings.getFromDate());
        p.setToDate(settings.getToDate());
        p.setDepartment(settings.getDepartment());
        p.setYear(settings.getYear());
        p.setStartedAt(DateTimeUtil.nowLocalDateTime());
        ids.forEach(id -> p.getDecisions().put(id, manual ? Decision.MANUAL : Decision.QUEUED));
        settings.setPeriod(p);
        return manual || !isWithinDateRange(settings) ? List.of() : pending;
    }

    private boolean reservedForManual(AutoAcceptSettings s, ReductionForm f) {
        return s.getPeriod() != null && s.getPeriod().getDecisions().get(f.getFormId()) == Decision.MANUAL;
    }

    private void recordApproval(AutoAcceptSettings s, ReductionForm f) {
        if (s.getPeriod() != null) s.getPeriod().getDecisions().put(f.getFormId(), Decision.APPROVED);
    }

    private ReductionFormResDTO staffForm(ReductionForm form, com.hostel.MessReduction.utils.ActorNames names) {
        var dto = names.addTo(ReductionFormMapper.mapToReductionFormResDTO(form), form, true);
        dto.setAutoApprovedBy(dto.getDecisions().stream()
                .filter(d -> Boolean.TRUE.equals(d.auto()))
                .map(com.hostel.MessReduction.DTO.ResDTO.DecisionDTO::by)
                .distinct().toList());
        return dto;
    }

    public AutoAcceptSettings getAutoAcceptSettings(String username) {
        return autoAcceptSettingsRepo.findByUsername(username)
                .orElseGet(() -> {
                    AutoAcceptSettings defaultSettings = new AutoAcceptSettings();
                    defaultSettings.setUsername(username);
                    defaultSettings.setRole(staffUsersRepo.findByUserName(username)
                            .filter(p -> p.getRole() == Role.DeputyWarden).isPresent()
                            ? "DEPUTY_WARDEN" : "WARDEN");
                    defaultSettings.setEnabled(false);
                    defaultSettings.setFromDate(com.hostel.MessReduction.utils.DateTimeUtil.nowLocalDate());
                    defaultSettings.setToDate(com.hostel.MessReduction.utils.DateTimeUtil.nowLocalDate());
                    defaultSettings.setReason("");
                    return defaultSettings;
                });
    }

    public AutoAcceptSettings saveAutoAcceptSettings(String username, String role, AutoAcceptSettingsDTO dto) {
        AutoAcceptSettings settings = autoAcceptSettingsRepo.findByUsername(username)
                .orElse(new AutoAcceptSettings());
        String before = settings.getId() == null ? "none" : describeAutoAccept(settings);
        String actor = auditName(username);

        settings.setUsername(username);
        settings.setRole(role);
        settings.setEnabled(dto.isEnabled());
        settings.setFromDate(dto.getFromDate());
        settings.setToDate(dto.getToDate());
        settings.setDepartment(dto.getDepartment());
        settings.setYear(dto.getYear());
        settings.setReason(dto.getReason());
        settings.setUpdatedBy(actor);
        var pending = startPeriod(settings, dto);
        AutoAcceptSettings saved = autoAcceptSettingsRepo.save(settings);
        for (var form : pending) {
            if (form.getCurrentStatus() == FormStatus.PendingDeputyWarden) {
                if (checkAndApplyAutoAcceptForDeputy(form)) {
                    checkAndApplyAutoAcceptForWarden(form);
                    sendWorkflowNotifications(form);
                }
            } else {
                if (applyWarden(form, saved)) sendWorkflowNotifications(form);
            }
        }

        AuditLog auditLog = new AuditLog();
        auditLog.setEventType("AUTO_ACCEPT_SETTINGS_CHANGE");
        auditLog.setPerformedBy(actor);
        auditLog.setPerformedByRole(role);
        auditLog.setTimestamp(LocalDateTime.now(ZoneId.of("Asia/Kolkata")));
        auditLog.setMessage(clip(String.format("Auto accept for %s changed from [%s] to [%s].",
                username, before, describeAutoAccept(saved)), 1000));
        auditLogRepo.save(auditLog);
        return saved;
    }

    private static String clip(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max);
    }

    private static String describeAutoAccept(AutoAcceptSettings s) {
        return String.format("%s, %s to %s, department %s, year %s, reason: %s",
                s.isEnabled() ? "on" : "off", s.getFromDate(), s.getToDate(),
                s.getDepartment() == null || s.getDepartment().isBlank() ? "ALL" : s.getDepartment(),
                s.getYear() == null || s.getYear().isBlank() ? "ALL" : s.getYear(),
                s.getReason() == null || s.getReason().isBlank() ? "-" : s.getReason());
    }

    /** "SYSTEM (Auto Accept set by <person>)" so an automatic approval names who switched it on. */
    private static String autoAcceptActor(AutoAcceptSettings s) {
        return s.getUpdatedBy() == null || s.getUpdatedBy().isBlank()
                ? "SYSTEM (Auto Accept)"
                : clip("SYSTEM (Auto Accept set by " + s.getUpdatedBy() + ")", 255);
    }

    private boolean isWithinDateRange(AutoAcceptSettings settings) {
        ZoneId systemZone = ZoneId.of("Asia/Kolkata");
        LocalDate today = LocalDate.now(systemZone);
        return !today.isBefore(settings.getFromDate()) && !today.isAfter(settings.getToDate());
    }

    private boolean isMatchingDepartmentAndYear(AutoAcceptSettings settings, ReductionForm form) {
        if (settings == null || form == null) {
            return false;
        }

        // Department check (supports multi-select comma-separated values)
        String reqDept = settings.getDepartment();
        if (reqDept != null && !reqDept.trim().isEmpty() && !"ALL".equalsIgnoreCase(reqDept.trim())) {
            String formDept = form.getStudentDetails() != null ? form.getStudentDetails().getDepartment() : null;
            if (formDept == null) {
                return false;
            }
            java.util.List<String> depts = java.util.Arrays.stream(reqDept.split(","))
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .toList();
            if (!depts.isEmpty() && !depts.stream().anyMatch(d -> "ALL".equalsIgnoreCase(d) || d.equalsIgnoreCase(formDept.trim()))) {
                return false;
            }
        }

        // Year check (supports multi-select comma-separated values)
        String reqYear = settings.getYear();
        if (reqYear != null && !reqYear.trim().isEmpty() && !"ALL".equalsIgnoreCase(reqYear.trim())) {
            Integer formYear = form.getYear();
            if (formYear == null) {
                return false;
            }
            java.util.List<String> years = java.util.Arrays.stream(reqYear.split(","))
                    .map(s -> s.replaceAll("[^0-9]", "").trim())
                    .filter(s -> !s.isEmpty())
                    .toList();
            if (!years.isEmpty() && !years.stream().anyMatch(y -> "ALL".equalsIgnoreCase(y) || y.equalsIgnoreCase(String.valueOf(formYear)))) {
                return false;
            }
        }

        return true;
    }

    public void processAutoAcceptIfApplicable(ReductionForm form) {
        if (form == null || !form.isActive() || form.isDeletedByStudent() || isPastLeavingDay(form)) {
            return;
        }

        if (form.getCurrentStatus() == FormStatus.PendingDeputyWarden) {
            checkAndApplyAutoAcceptForDeputy(form);
        }
        
        if (form.getCurrentStatus() == FormStatus.PendingWarden) {
            checkAndApplyAutoAcceptForWarden(form);
        }
    }

    private boolean checkAndApplyAutoAcceptForDeputy(ReductionForm form) {
        String deputyWarden = form.getAssignedDeputyWarden();
        if (deputyWarden == null) {
            return false;
        }
        
        Optional<AutoAcceptSettings> settingOpt = autoAcceptSettingsRepo.findByUsername(deputyWarden);
        if (settingOpt.isEmpty()) {
            return false;
        }
        
        AutoAcceptSettings settings = settingOpt.get();
        if (!settings.isEnabled() || !isWithinDateRange(settings) || !isMatchingDepartmentAndYear(settings, form) || reservedForManual(settings, form)) {
            return false;
        }
        
        log.info("Deputy Warden auto approval enabled");
        
        // Prevent duplicate auto-accept action for the same transition
        boolean alreadyTransitioned = reductionFormHistoryRepo.findByReductionFormFormIdOrderByEventTimestampAsc(form.getFormId())
                .stream()
                .anyMatch(history -> "AUTO_ACCEPT".equals(history.getEventType()) && history.getFromStatus() == FormStatus.PendingDeputyWarden);
        if (alreadyTransitioned) {
            return false;
        }
        
        // Auto Accept and transition!
        FormStatus previousStatus = form.getCurrentStatus();
        form.setCurrentStatus(FormStatus.PendingWarden);
        reductionFormRepo.save(form);
        
        log.info("Deputy Warden auto approved request");
        log.info("[AUTO_ACCEPT] DeputyWarden auto-accept triggered: user={}, formId={}, previousStatus={}", deputyWarden, form.getFormId(), previousStatus);
        
        recordApproval(settings, form);
        try {
            saveFormHistory(form, "AUTO_ACCEPT", previousStatus, FormStatus.PendingWarden, autoAcceptActor(settings), "Automatically approved because Auto Accept was enabled.");
            log.info("[AUTO_ACCEPT] FormHistory saved for formId={}", form.getFormId());
        } catch (Exception e) {
            log.error("[AUTO_ACCEPT] FAILED to save FormHistory for formId={}: {}", form.getFormId(), e.getMessage(), e);
        }
        
        try {
            createActivityLog(form, Role.DeputyWarden, "SYSTEM", "Approved");
            log.info("[AUTO_ACCEPT] ActivityLog saved for formId={}, role=DeputyWarden, action=Approved", form.getFormId());
        } catch (Exception e) {
            log.error("[AUTO_ACCEPT] FAILED to save ActivityLog for formId={}: {}", form.getFormId(), e.getMessage(), e);
        }
        
        try {
            saveAuditLog(form.getFormId(), settings);
            log.info("[AUTO_ACCEPT] AuditLog saved for formId={}", form.getFormId());
        } catch (Exception e) {
            log.error("[AUTO_ACCEPT] FAILED to save AuditLog for formId={}: {}", form.getFormId(), e.getMessage(), e);
        }
        
        // WhatsApp notification will be sent by batch scheduler
        
        return true;
    }

    private boolean checkAndApplyAutoAcceptForWarden(ReductionForm form) {
        // The year's own warden queue first, then the all-years queue: the first one with
        // Auto Accept switched on decides.
        List<StaffUsers> covering = new java.util.ArrayList<>(
                staffUsersRepo.findByRoleAndYearOrderByUserIdAsc(Role.Warden, form.getYear()));
        covering.addAll(staffUsersRepo.findByRoleAndYearIsNullOrderByUserIdAsc(Role.Warden));
        Optional<AutoAcceptSettings> wardenSettingOpt = covering.stream()
                .map(w -> autoAcceptSettingsRepo.findByUsername(w.getUserName()))
                .flatMap(Optional::stream)
                .filter(AutoAcceptSettings::isEnabled)
                .filter(s -> isWithinDateRange(s) && isMatchingDepartmentAndYear(s, form))
                .findFirst();

        if (wardenSettingOpt.isEmpty()) {
            return false;
        }

        return applyWarden(form, wardenSettingOpt.get());
    }

    private boolean applyWarden(ReductionForm form, AutoAcceptSettings settings) {
        if (!settings.isEnabled() || !isWithinDateRange(settings) || !isMatchingDepartmentAndYear(settings, form) || reservedForManual(settings, form)) {
            return false;
        }
        
        log.info("Warden auto approval enabled");
        
        // Prevent duplicate auto-accept action for the same transition
        boolean alreadyTransitioned = reductionFormHistoryRepo.findByReductionFormFormIdOrderByEventTimestampAsc(form.getFormId())
                .stream()
                .anyMatch(history -> "AUTO_ACCEPT".equals(history.getEventType()) && history.getFromStatus() == FormStatus.PendingWarden);
        if (alreadyTransitioned) {
            return false;
        }
        
        // Auto Accept and transition!
        FormStatus previousStatus = form.getCurrentStatus();
        form.setCurrentStatus(FormStatus.PendingOffice);
        reductionFormRepo.save(form);
        
        log.info("Warden auto approved request");
        log.info("[AUTO_ACCEPT] Warden auto-accept triggered: user={}, formId={}, previousStatus={}", settings.getUsername(), form.getFormId(), previousStatus);
        
        recordApproval(settings, form);
        try {
            saveFormHistory(form, "AUTO_ACCEPT", previousStatus, FormStatus.PendingOffice, autoAcceptActor(settings), "Automatically approved because Auto Accept was enabled.");
            log.info("[AUTO_ACCEPT] FormHistory saved for formId={}", form.getFormId());
        } catch (Exception e) {
            log.error("[AUTO_ACCEPT] FAILED to save FormHistory for formId={}: {}", form.getFormId(), e.getMessage(), e);
        }
        
        try {
            createActivityLog(form, Role.Warden, "SYSTEM", "Approved");
            log.info("[AUTO_ACCEPT] ActivityLog saved for formId={}, role=Warden, action=Approved", form.getFormId());
        } catch (Exception e) {
            log.error("[AUTO_ACCEPT] FAILED to save ActivityLog for formId={}: {}", form.getFormId(), e.getMessage(), e);
        }
        
        try {
            saveAuditLog(form.getFormId(), settings);
            log.info("[AUTO_ACCEPT] AuditLog saved for formId={}", form.getFormId());
        } catch (Exception e) {
            log.error("[AUTO_ACCEPT] FAILED to save AuditLog for formId={}: {}", form.getFormId(), e.getMessage(), e);
        }
        
        notifyReachedOffice(form);

        return true;
    }

    private void saveAuditLog(Long formId, AutoAcceptSettings settings) {
        AuditLog auditLog = new AuditLog();
        auditLog.setEventType("AUTO_ACCEPT");
        auditLog.setPerformedBy(autoAcceptActor(settings));
        auditLog.setPerformedByRole("SYSTEM");
        auditLog.setFormId(formId);
        auditLog.setTimestamp(LocalDateTime.now(ZoneId.of("Asia/Kolkata")));
        auditLog.setMessage("Auto accepted due to staff availability settings");
        
        auditLogRepo.saveAndFlush(auditLog);
    }

    public void autoApplyActiveSettings() {
        var ids = reductionFormRepo.pendingIds(List.of(FormStatus.PendingDeputyWarden, FormStatus.PendingWarden));
        for (Long id : ids) {
            reductionFormRepo.findByIdForUpdate(id).ifPresent(form -> {
                var before = form.getCurrentStatus();
                processAutoAcceptIfApplicable(form);
                if (before != form.getCurrentStatus())
                    sendWorkflowNotifications(form);
            });
        }
    }

    public void autoDisableExpiredSettings() {
        ZoneId systemZone = ZoneId.of("Asia/Kolkata");
        LocalDate today = LocalDate.now(systemZone);
        List<AutoAcceptSettings> activeSettings = autoAcceptSettingsRepo.findAll();
        List<AutoAcceptSettings> updated = new java.util.ArrayList<>();
        for (AutoAcceptSettings setting : activeSettings) {
            if (setting.isEnabled() && setting.getToDate().isBefore(today)) {
                closePeriod(setting);
                setting.setEnabled(false);
                updated.add(setting);
                log.info("Auto-disabled expired auto-accept setting for user: {}", setting.getUsername());
            }
        }
        if (!updated.isEmpty()) {
            autoAcceptSettingsRepo.saveAll(updated);
        }
    }

    @Transactional(readOnly = true)
    /** Tracking for the student who owns the form; another student's form is reported as not found. */
    public RequestTrackingResDTO getTrackingDetailsForStudent(Long formId, Long studentId) {
        ReductionForm form = reductionFormRepo.findById(formId)
                .orElseThrow(() -> new ReductionFormNotFoundException("Form not found"));
        if (form.getStudentDetails() == null || !studentId.equals(form.getStudentDetails().getStudentId())) {
            throw new ReductionFormNotFoundException("Form not found");
        }
        return getTrackingDetails(formId);
    }

    public RequestTrackingResDTO getTrackingDetails(Long formId) {
        ReductionForm form = reductionFormRepo.findById(formId)
                .orElseThrow(() -> new ReductionFormNotFoundException("Form not found"));

        RequestTrackingResDTO tracking = new RequestTrackingResDTO();
        tracking.setCurrentStatus(form.getCurrentStatus().name());
        tracking.setSubmittedTime(form.getSubmittedAt());

        // Map status to current stage
        String currentStage;
        if (form.getCurrentStatus() == FormStatus.Approved) {
            currentStage = "COMPLETED";
        } else if (form.getCurrentStatus().name().startsWith("Rejected")) {
            currentStage = "REJECTED";
        } else if (form.getCurrentStatus() == FormStatus.Expired) {
            currentStage = "EXPIRED";
        } else if (form.getCurrentStatus() == FormStatus.PendingOffice) {
            currentStage = "OFFICE";
        } else if (form.getCurrentStatus() == FormStatus.PendingWarden) {
            currentStage = "WARDEN";
        } else if (form.getCurrentStatus() == FormStatus.PendingDeputyWarden) {
            currentStage = "DEPUTY_WARDEN";
        } else {
            currentStage = "SUBMITTED";
        }
        tracking.setCurrentStage(currentStage);

        // Fetch history to populate approval times and actors
        List<ReductionFormHistory> history = form.getHistory();
        var names = new com.hostel.MessReduction.utils.ActorNames(staffUsersRepo);
        if (history != null) {
            for (ReductionFormHistory h : history) {
                if (h.getToStatus() == null) {
                    continue;
                }
                // Tracking who rejected
                if (h.getToStatus().name().startsWith("Rejected")) {
                    tracking.setRejectedBy(h.getToStatus().name().replace("Rejected", ""));
                    tracking.setRejectionReason(form.getRejectReason() != null ? form.getRejectReason() : h.getComment());
                    tracking.setRejectedTime(h.getEventTimestamp());
                    tracking.setRejectedByName(names.decidedBy(h, form));
                }

                // If it moved TO PendingWarden, it means DeputyWarden approved it
                if (h.getToStatus() == FormStatus.PendingWarden && h.getFromStatus() == FormStatus.PendingDeputyWarden) {
                    tracking.setDeputyApprovalTime(h.getEventTimestamp());
                    tracking.setDeputyWardenName(names.decidedBy(h, form));
                }

                // If it moved TO PendingOffice, it means Warden approved it
                if (h.getToStatus() == FormStatus.PendingOffice && h.getFromStatus() == FormStatus.PendingWarden) {
                    tracking.setWardenApprovalTime(h.getEventTimestamp());
                    tracking.setWardenName(names.decidedBy(h, form));
                }

                // If it moved TO Approved, it means Office approved it
                if (h.getToStatus() == FormStatus.Approved) {
                    tracking.setOfficeApprovalTime(h.getEventTimestamp());
                    tracking.setOfficeName(names.decidedBy(h, form));
                    
                    if (h.getPerformedBy() != null && h.getPerformedBy().startsWith("SYSTEM")) {
                        tracking.setAutoAccepted(true);
                    }
                }
            }
        }

        if (form.getCurrentStatus().name().startsWith("Rejected")) {
            if (tracking.getRejectedTime() == null && form.getRejectedAt() != null) {
                tracking.setRejectedTime(form.getRejectedAt());
            }
            if (tracking.getRejectionReason() == null && form.getRejectReason() != null) {
                tracking.setRejectionReason(form.getRejectReason());
            }
            if (tracking.getRejectedBy() == null) {
                tracking.setRejectedBy(form.getRejectedStage() != null
                        ? form.getRejectedStage().name().replace("Pending", "")
                        : form.getCurrentStatus().name().replace("Rejected", ""));
            }
        }

        return tracking;
    }

    public void notifyStudentTrackingUpdate(ReductionForm form, String message) {
        if (studentSseService == null || form == null || form.getStudentDetails() == null) {
            return;
        }
        final Long studentId = form.getStudentDetails().getStudentId();
        final Long formId = form.getFormId();
        if (studentId == null || formId == null) {
            return;
        }

        Runnable sendTask = () -> {
            try {
                RequestTrackingResDTO tracking = getTrackingDetails(formId);
                studentSseService.sendTrackingUpdate(studentId, formId, tracking, message);
            } catch (Exception e) {
                log.warn("Failed to dispatch SSE update to student {}: {}", studentId, e.getMessage());
            }
        };

        if (org.springframework.transaction.support.TransactionSynchronizationManager.isSynchronizationActive()) {
            org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(
                    new org.springframework.transaction.support.TransactionSynchronization() {
                        @Override
                        public void afterCommit() {
                            sendTask.run();
                        }
                    });
        } else {
            sendTask.run();
        }
    }
}

