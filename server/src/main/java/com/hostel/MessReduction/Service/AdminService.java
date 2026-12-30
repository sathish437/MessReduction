package com.hostel.MessReduction.Service;

import com.hostel.MessReduction.DTO.ResDTO.PaginatedResponseDTO;
import com.hostel.MessReduction.DTO.ResDTO.ReductionFormResDTO;
import com.hostel.MessReduction.DTO.ResDTO.StudentResponseDTO;
import com.hostel.MessReduction.Entity.FormStatus;
import com.hostel.MessReduction.Entity.Gender;
import com.hostel.MessReduction.Entity.ReductionForm;
import com.hostel.MessReduction.Entity.StudentDetails;
import com.hostel.MessReduction.MappingDTO.ReductionFormMapper;
import com.hostel.MessReduction.Repo.ReductionFormRepo;
import com.hostel.MessReduction.Repo.StudentDetailsRepo;
import com.hostel.MessReduction.utils.ReducedDays;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The Mess Reduction administrator's read-only view: each student's reduction history.
 * Everything that changes data is done in GCES Office.
 */
@Service
@RequiredArgsConstructor
@lombok.extern.slf4j.Slf4j
public class AdminService {

    /** Columns the student list may be sorted by ("year" is the page's name for currentYear). */
    private static final Set<String> SORTABLE = Set.of("studentId", "registerNo", "name", "department", "currentYear");

    private final StudentDetailsRepo studentDetailsRepo;
    private final ReductionFormRepo reductionFormRepo;
    private final com.hostel.MessReduction.Repo.SystemSettingsRepo systemSettingsRepo;
    private final com.hostel.MessReduction.Repo.StaffUsersRepo staffUsersRepo;

    @Transactional(readOnly = true)
    public PaginatedResponseDTO<StudentResponseDTO> getStudents(
            String search, String department, Gender gender, Integer year,
            int page, int size, String sortBy, String sortDir) {

        String sortField = "year".equals(sortBy) ? "currentYear" : sortBy;
        if (sortField == null || !SORTABLE.contains(sortField)) {
            sortField = "studentId";
        }
        Sort sort = Sort.Direction.ASC.name().equalsIgnoreCase(sortDir) ? Sort.by(sortField).ascending()
                : Sort.by(sortField).descending();

        Pageable pageable = PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), 200), sort);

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
                .toList();
        addReductionTotals(content);

        return new PaginatedResponseDTO<>(
                content,
                studentPage.getNumber(),
                studentPage.getSize(),
                studentPage.getTotalElements(),
                studentPage.getTotalPages(),
                studentPage.isLast()
        );
    }

    @Transactional(readOnly = true)
    public StudentResponseDTO getStudentById(Long id) {
        StudentDetails student = findStudent(id);
        StudentResponseDTO dto = mapToDTO(student);
        addReductionTotals(List.of(dto));
        return dto;
    }

    /**
     * All of one student's requests, newest leave first, whatever their status. Reduced days
     * and the month-wise split are worked out the same way as the Office report.
     */
    @Transactional(readOnly = true)
    public List<ReductionFormResDTO> getStudentReductions(Long studentId) {
        findStudent(studentId);
        int deduction = getHolidayDeductionDays();
        var names = new com.hostel.MessReduction.utils.ActorNames(staffUsersRepo);
        return reductionFormRepo.findByStudentDetailsStudentId(studentId).stream()
                .sorted(Comparator.comparing(ReductionForm::getLeaveDate, Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(ReductionForm::getFormId, Comparator.nullsLast(Comparator.reverseOrder())))
                .map(form -> names.addTo(ReductionFormMapper.mapToOfficeReportDTO(form, deduction), form, true))
                .toList();
    }

    /** Counts only approved requests the student has not deleted, as mess bills do. */
    static boolean countsTowardsTotals(ReductionForm form) {
        return form.getCurrentStatus() == FormStatus.Approved && !form.isDeletedByStudent();
    }

    private void addReductionTotals(List<StudentResponseDTO> students) {
        if (students.isEmpty()) {
            return;
        }
        Map<Long, StudentResponseDTO> byId = new HashMap<>();
        for (StudentResponseDTO s : students) {
            byId.put(s.getStudentId(), s);
        }
        int deduction = getHolidayDeductionDays();
        for (ReductionForm form : reductionFormRepo.findByStudentDetailsStudentIdIn(byId.keySet())) {
            if (!countsTowardsTotals(form) || form.getStudentDetails() == null) {
                continue;
            }
            StudentResponseDTO dto = byId.get(form.getStudentDetails().getStudentId());
            if (dto == null) {
                continue;
            }
            Long days = ReducedDays.effective(form, deduction);
            dto.setApprovedReductions(dto.getApprovedReductions() + 1);
            dto.setReducedDays(dto.getReducedDays() + (days == null ? 0 : days));
        }
    }

    private StudentDetails findStudent(Long id) {
        return studentDetailsRepo.findById(id)
                .orElseThrow(() -> new com.hostel.MessReduction.CustomException.StudentNotFoundException("Student not found with ID: " + id));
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
                student.getCurrentYear()
        );
    }

    /** The deduction a request is counted with when it records neither its deduction nor its days. */
    @Transactional(readOnly = true)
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
}
