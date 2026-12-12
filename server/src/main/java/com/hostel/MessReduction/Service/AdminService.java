package com.hostel.MessReduction.Service;

import com.hostel.MessReduction.DTO.ResDTO.PaginatedResponseDTO;
import com.hostel.MessReduction.DTO.ResDTO.StudentResponseDTO;
import com.hostel.MessReduction.Entity.Department;
import com.hostel.MessReduction.Entity.Gender;
import com.hostel.MessReduction.Entity.StudentDetails;
import com.hostel.MessReduction.Repo.StudentDetailsRepo;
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
import com.hostel.MessReduction.DTO.ReqDTO.UpdateStaffCredentialReqDTO;
import com.hostel.MessReduction.DTO.ResDTO.StaffCredentialResponseDTO;
import com.hostel.MessReduction.Entity.AuditLog;
import com.hostel.MessReduction.Entity.Role;
import com.hostel.MessReduction.Entity.StaffUsers;
import com.hostel.MessReduction.Repo.AuditLogRepo;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@lombok.extern.slf4j.Slf4j
public class AdminService {

    private final StudentDetailsRepo studentDetailsRepo;
    private final com.hostel.MessReduction.Repo.StaffUsersRepo staffUsersRepo;
    private final com.hostel.MessReduction.Repo.SystemSettingsRepo systemSettingsRepo;
    private final AuditLogRepo auditLogRepo;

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

    /** Mess reduction requests a student may submit per day, set in GCES Office (default 3). */
    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    public int getDailySubmissionLimit() {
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

}
