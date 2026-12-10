package com.hostel.MessReduction.Service;

import com.hostel.MessReduction.DTO.ReqDTO.StudentRequestDTO;
import com.hostel.MessReduction.DTO.ResDTO.PaginatedResponseDTO;
import com.hostel.MessReduction.DTO.ResDTO.StudentResponseDTO;
import com.hostel.MessReduction.Entity.Department;
import com.hostel.MessReduction.Entity.Gender;
import com.hostel.MessReduction.Entity.StudentDetails;
import com.hostel.MessReduction.Repo.StudentDetailsRepo;
import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.web.multipart.MultipartFile;
import com.hostel.MessReduction.DTO.ReqDTO.UpdateStaffCredentialReqDTO;
import com.hostel.MessReduction.DTO.ResDTO.StaffCredentialResponseDTO;
import com.hostel.MessReduction.Entity.AuditLog;
import com.hostel.MessReduction.Entity.Role;
import com.hostel.MessReduction.Entity.StaffUsers;
import com.hostel.MessReduction.Repo.AuditLogRepo;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@lombok.extern.slf4j.Slf4j
public class AdminService {

    private final StudentDetailsRepo studentDetailsRepo;
    private final com.hostel.MessReduction.Repo.ReductionFormRepo reductionFormRepo;
    private final com.hostel.MessReduction.Repo.StaffUsersRepo staffUsersRepo;
    private final com.hostel.MessReduction.Repo.ReductionFormHistoryRepo reductionFormHistoryRepo;
    private final com.hostel.MessReduction.Repo.ExtraSubmissionRequestRepo extraSubmissionRequestRepo;
    private final com.hostel.MessReduction.Repo.ActivityLogRepository activityLogRepository;
    private final com.hostel.MessReduction.Repo.SystemSettingsRepo systemSettingsRepo;
    private final AuditLogRepo auditLogRepo;
    private final DepartmentService departmentService;
    private final EntityManager entityManager;

    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    public PaginatedResponseDTO<StudentResponseDTO> getStudents(
            String search, String department, Gender gender, Integer year,
            int page, int size, String sortBy, String sortDir) {

        Sort sort = sortDir.equalsIgnoreCase(Sort.Direction.ASC.name()) ? Sort.by(sortBy).ascending()
                : Sort.by(sortBy).descending();

        Pageable pageable = PageRequest.of(page, size, sort);

        Specification<StudentDetails> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (search != null && !search.trim().isEmpty()) {
                String searchPattern = "%" + search.trim().toLowerCase() + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("name")), searchPattern),
                        cb.like(cb.lower(root.get("registerNo")), searchPattern),
                        cb.like(cb.lower(root.get("rollNo")), searchPattern),
                        cb.like(cb.lower(root.get("phoneNo")), searchPattern),
                        cb.like(cb.lower(root.get("emailId")), searchPattern)
                ));
            }

            if (department != null && !department.trim().isEmpty()) {
                String d = department.trim().toLowerCase();
                predicates.add(cb.equal(cb.lower(root.get("department")), d));
            }

            if (gender != null) {
                predicates.add(cb.equal(root.get("gender"), gender));
            }

            if (year != null) {
                predicates.add(cb.equal(root.get("currentYear"), year));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Page<StudentDetails> studentPage = studentDetailsRepo.findAll(spec, pageable);

        List<StudentResponseDTO> content = studentPage.getContent().stream()
                .map(this::mapToDTO)
                .collect(Collectors.toList());

        return new PaginatedResponseDTO<>(
                content,
                studentPage.getNumber(),
                studentPage.getSize(),
                studentPage.getTotalElements(),
                studentPage.getTotalPages(),
                studentPage.isLast()
        );
    }

    public StudentResponseDTO getStudentById(Long id) {
        StudentDetails student = studentDetailsRepo.findById(id)
                .orElseThrow(() -> new com.hostel.MessReduction.CustomException.StudentNotFoundException("Student not found with ID: " + id));
        return mapToDTO(student);
    }

    public StudentResponseDTO createStudent(StudentRequestDTO dto) {
        if (studentDetailsRepo.findByRegisterNo(dto.getRegisterNo()).isPresent()) {
            throw new com.hostel.MessReduction.CustomException.BadRequestException("Register number already exists");
        }
        if (studentDetailsRepo.findByRollNo(dto.getRollNo()).isPresent()) {
            throw new com.hostel.MessReduction.CustomException.BadRequestException("Roll number already exists");
        }
        if (studentDetailsRepo.existsByEmailId(dto.getEmailId())) {
            throw new com.hostel.MessReduction.CustomException.BadRequestException("Email already exists");
        }

        StudentDetails student = new StudentDetails();
        updateEntity(student, dto);
        student = studentDetailsRepo.save(student);
        return mapToDTO(student);
    }

    public StudentResponseDTO updateStudent(Long id, StudentRequestDTO dto) {
        StudentDetails student = studentDetailsRepo.findById(id)
                .orElseThrow(() -> new com.hostel.MessReduction.CustomException.StudentNotFoundException("Student not found with ID: " + id));

        if (!student.getRegisterNo().equals(dto.getRegisterNo()) && studentDetailsRepo.findByRegisterNo(dto.getRegisterNo()).isPresent()) {
            throw new com.hostel.MessReduction.CustomException.BadRequestException("Register number already exists");
        }
        if (!student.getRollNo().equals(dto.getRollNo()) && studentDetailsRepo.findByRollNo(dto.getRollNo()).isPresent()) {
            throw new com.hostel.MessReduction.CustomException.BadRequestException("Roll number already exists");
        }
        if (!student.getEmailId().equals(dto.getEmailId()) && studentDetailsRepo.existsByEmailId(dto.getEmailId())) {
            throw new com.hostel.MessReduction.CustomException.BadRequestException("Email already exists");
        }

        updateEntity(student, dto);
        student = studentDetailsRepo.save(student);
        return mapToDTO(student);
    }

    public void deleteStudent(Long id) {
        if (id == null) return;
        bulkDeleteStudents(List.of(id));
    }

    @org.springframework.transaction.annotation.Transactional
    public void bulkDeleteStudents(List<Long> ids) {
        if (ids == null || ids.isEmpty()) return;
        List<Long> distinctIds = ids.stream().filter(java.util.Objects::nonNull).distinct().toList();
        if (distinctIds.isEmpty()) return;

        long start = System.nanoTime();

        // 1. Delete all ReductionFormHistory entries referencing forms of these students
        long historyStart = System.nanoTime();
        int deletedHistories = reductionFormHistoryRepo.deleteHistoriesByStudentIdsIn(distinctIds);
        long historyDurationMs = (System.nanoTime() - historyStart) / 1_000_000;

        // 2. Delete all ReductionForm entries of these students
        long formStart = System.nanoTime();
        int deletedForms = reductionFormRepo.deleteFormsByStudentIdsIn(distinctIds);
        long formDurationMs = (System.nanoTime() - formStart) / 1_000_000;

        // 3. Delete all ExtraSubmissionRequest entries of these students
        long extraStart = System.nanoTime();
        int deletedExtras = extraSubmissionRequestRepo.deleteExtraSubmissionsByStudentIdsIn(distinctIds);
        long extraDurationMs = (System.nanoTime() - extraStart) / 1_000_000;

        // 4. Delete the StudentDetails entries
        long studentStart = System.nanoTime();
        int deletedStudents = studentDetailsRepo.deleteStudentsByIdsIn(distinctIds);
        long studentDurationMs = (System.nanoTime() - studentStart) / 1_000_000;

        long totalDurationMs = (System.nanoTime() - start) / 1_000_000;
        log.info("Bulk Delete Students Performance [Total: {} ms]: deletedStudents={} ({} ms), deletedForms={} ({} ms), deletedHistories={} ({} ms), deletedExtraSubmissions={} ({} ms)",
                totalDurationMs, deletedStudents, studentDurationMs, deletedForms, formDurationMs, deletedHistories, historyDurationMs, deletedExtras, extraDurationMs);
    }

    private void updateEntity(StudentDetails student, StudentRequestDTO dto) {
        student.setName(dto.getName());
        student.setRegisterNo(dto.getRegisterNo());
        student.setRollNo(dto.getRollNo());
        if (dto.getDepartment() != null && !dto.getDepartment().trim().isEmpty()) {
            student.setDepartment(dto.getDepartment().trim());
        }
        student.setGender(dto.getGender());
        student.setDob(dto.getDob());
        student.setEmailId(dto.getEmailId());
        student.setPhoneNo(dto.getPhoneNo());
        student.setCurrentYear(dto.getCurrentYear());
    }

    private StudentResponseDTO mapToDTO(StudentDetails student) {
        return new StudentResponseDTO(
                student.getStudentId(),
                student.getName(),
                student.getRegisterNo(),
                student.getRollNo(),
                student.getDepartment(),
                student.getGender(),
                student.getDob(),
                student.getEmailId(),
                student.getPhoneNo(),
                student.getCurrentYear() != null ? student.getCurrentYear() : 3
        );
    }


    /**
     * Staff passwords are the person's own GCESHostel password, changed in the GCES Hostel app
     * or GCES Office. MessReduction keeps no staff passwords of its own.
     */
    public void updatePassword(String oldPassword, String newPassword) {
        throw new com.hostel.MessReduction.CustomException.BadRequestException(
                "Passwords are managed centrally. Change your password in the GCES Hostel app or GCES Office.");
    }

    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    public int getReminderOffsetDays() {
        return systemSettingsRepo.findById("REMINDER_BEFORE_ARRIVAL_DAYS")
                .map(setting -> {
                    try {
                        return Integer.parseInt(setting.getSettingValue());
                    } catch (Exception e) {
                        return 3;
                    }
                })
                .orElse(3);
    }

    public int updateReminderOffsetDays(int days) {
        if (days < 1) {
            throw new com.hostel.MessReduction.CustomException.BadRequestException("Reminder offset days must be at least 1");
        }
        com.hostel.MessReduction.Entity.SystemSettings setting = systemSettingsRepo.findById("REMINDER_BEFORE_ARRIVAL_DAYS")
                .orElseGet(() -> new com.hostel.MessReduction.Entity.SystemSettings("REMINDER_BEFORE_ARRIVAL_DAYS", "3"));
        setting.setSettingValue(String.valueOf(days));
        systemSettingsRepo.save(setting);
        return days;
    }

    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    public int getHolidayDeductionDays() {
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

    public int updateHolidayDeductionDays(int days) {
        if (days < 0) {
            throw new com.hostel.MessReduction.CustomException.BadRequestException("Holiday deduction days cannot be negative");
        }
        com.hostel.MessReduction.Entity.SystemSettings setting = systemSettingsRepo.findById("HOLIDAY_DEDUCTION_DAYS")
                .orElseGet(() -> new com.hostel.MessReduction.Entity.SystemSettings("HOLIDAY_DEDUCTION_DAYS", "3"));
        setting.setSettingValue(String.valueOf(days));
        systemSettingsRepo.save(setting);
        return days;
    }

    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    public List<StaffCredentialResponseDTO> getStaffCredentials() {
        return staffUsersRepo.findAll().stream()
                .sorted((a, b) -> {
                    int roleOrderA = getRoleOrder(a.getRole());
                    int roleOrderB = getRoleOrder(b.getRole());
                    if (roleOrderA != roleOrderB) {
                        return Integer.compare(roleOrderA, roleOrderB);
                    }
                    if (a.getYear() != null && b.getYear() != null) {
                        int yearComp = Integer.compare(a.getYear(), b.getYear());
                        if (yearComp != 0) return yearComp;
                    }
                    if (a.getGender() != null && b.getGender() != null) {
                        int genComp = a.getGender().compareTo(b.getGender());
                        if (genComp != 0) return genComp;
                    }
                    return a.getUserName().compareToIgnoreCase(b.getUserName());
                })
                .map(this::mapToStaffCredentialDTO)
                .collect(Collectors.toList());
    }

    @org.springframework.transaction.annotation.Transactional
    /**
     * Updates a position's notification contact details (gmail, phone).
     *
     * Positions are not accounts: people sign in with their own GCESHostel staff ID and are
     * assigned to positions from GCES Office. Position usernames stay fixed because requests
     * are routed by them, and positions have no usable password, so neither can be changed here.
     */
    public Map<String, Object> updateStaffCredential(Long id, UpdateStaffCredentialReqDTO dto) {
        StaffUsers staff = staffUsersRepo.findById(id)
                .orElseThrow(() -> new com.hostel.MessReduction.CustomException.BadRequestException("Staff position not found with ID: " + id));

        if (dto.getUsername() != null && !dto.getUsername().trim().isEmpty()
                && !dto.getUsername().trim().equals(staff.getUserName())) {
            throw new com.hostel.MessReduction.CustomException.BadRequestException(
                    "Position names cannot be changed: requests are routed by them. Assign people to positions in GCES Office.");
        }
        if (dto.getPassword() != null && !dto.getPassword().trim().isEmpty()) {
            throw new com.hostel.MessReduction.CustomException.BadRequestException(
                    "Positions have no password. Staff sign in with their own GCES Hostel staff ID and password.");
        }

        boolean contactChanged = false;
        if (dto.getGmail() != null && !dto.getGmail().trim().isEmpty()) {
            String newGmail = dto.getGmail().trim();
            if (!newGmail.equals(staff.getGmail())) {
                staff.setGmail(newGmail);
                contactChanged = true;
            }
        }
        if (dto.getPhoneNo() != null) {
            String newPhone = dto.getPhoneNo().trim();
            if (!newPhone.equals(staff.getPhoneNo())) {
                staff.setPhoneNo(newPhone);
                contactChanged = true;
            }
        }
        staffUsersRepo.save(staff);

        org.springframework.security.core.Authentication auth =
                org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        String currentAdmin = auth != null && auth.getPrincipal() instanceof com.hostel.MessReduction.security.StaffUserDetails sud
                ? sud.getAuditName()
                : (auth != null ? auth.getName() : "unknown");

        AuditLog auditLog = new AuditLog();
        auditLog.setEventType("STAFF_CREDENTIAL_UPDATE");
        auditLog.setPerformedBy(currentAdmin);
        auditLog.setPerformedByRole("ADMIN");
        auditLog.setTimestamp(LocalDateTime.now(java.time.ZoneId.of("Asia/Kolkata")));
        auditLog.setMessage(String.format("Admin updated contact details of position %s (%s, ID: %d): %s.",
                staff.getUserName(), staff.getRole(), id, contactChanged ? "Updated" : "Unchanged"));
        auditLogRepo.save(auditLog);

        Map<String, Object> response = new java.util.HashMap<>();
        response.put("success", true);
        response.put("message", "Position contact details updated");
        return response;
    }

    private int getRoleOrder(Role role) {
        if (role == null) return 99;
        return switch (role) {
            case Warden -> 1;
            case DeputyWarden -> 2;
            case Office -> 3;
            case ADMIN -> 4;
        };
    }

    private StaffCredentialResponseDTO mapToStaffCredentialDTO(StaffUsers staff) {
        return new StaffCredentialResponseDTO(
                staff.getUserId(),
                staff.getRole(),
                staff.getUserName(),
                staff.getGender(),
                staff.getYear(),
                staff.getGmail(),
                staff.getPhoneNo()
        );
    }

    /**
     * Truncates all data except default/config tables.
     *
     * Preserved (default data):
     *   staff_users, department, system_settings, auto_accept_settings
     *
     * Truncated:
     *   reduction_form_history, reduction_form, extra_submission_request,
     *   student_details, activity_log, app_notification, audit_log,
     *   queued_notifications, notification_reminder_logs, fcm_tokens,
     *   push_subscriptions
     */
    @org.springframework.transaction.annotation.Transactional
    public Map<String, Object> truncateTransactionalData() {
        log.warn("TRUNCATE ALL DATA (except defaults) requested by: {}",
                org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication() != null
                        ? org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication().getName()
                        : "UNKNOWN");

        String sql = "TRUNCATE TABLE "
                + "mr_reduction_form_history, "
                + "mr_reduction_form, "
                + "mr_extra_submission_request, "
                + "mr_student_details, "
                + "mr_activity_log, "
                + "mr_app_notification, "
                + "mr_audit_log, "
                + "mr_queued_notifications, "
                + "mr_notification_reminder_logs, "
                + "mr_fcm_tokens, "
                + "mr_push_subscriptions "
                + "RESTART IDENTITY CASCADE";

        entityManager.createNativeQuery(sql).executeUpdate();

        log.info("All data truncated successfully (defaults preserved).");

        return Map.of(
                "success", true,
                "message", "All data has been truncated. Default data (staff, departments, settings) preserved.",
                "tablesCleared", List.of(
                        "mr_reduction_form_history",
                        "mr_reduction_form",
                        "mr_extra_submission_request",
                        "mr_student_details",
                        "mr_activity_log",
                        "mr_app_notification",
                        "mr_audit_log",
                        "mr_queued_notifications",
                        "mr_notification_reminder_logs",
                        "mr_fcm_tokens",
                        "mr_push_subscriptions"
                ),
                "tablesPreserved", List.of(
                        "mr_staff_users",
                        "mr_departments",
                        "mr_system_settings",
                        "mr_auto_accept_settings"
                )
        );
    }
}
