package com.hostel.MessReduction.Service;

import com.hostel.MessReduction.CustomException.BadRequestException;
import com.hostel.MessReduction.DTO.ReqDTO.DepartmentReqDTO;
import com.hostel.MessReduction.DTO.ResDTO.DepartmentResDTO;
import com.hostel.MessReduction.DTO.ResDTO.PaginatedResponseDTO;
import com.hostel.MessReduction.Entity.Department;
import com.hostel.MessReduction.Repo.DepartmentRepo;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class DepartmentService {

    private final DepartmentRepo departmentRepo;
    private final org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    /*
     * Departments are kept centrally (GCESHostel "departments", managed in GCES Office);
     * students' departments come from there too. Mess Reduction lists that table so its
     * filters and auto-accept choices use the same codes as the students. Its own
     * mr_departments copy is used only where the central table does not exist (a
     * stand-alone Mess Reduction database), and is no longer edited here.
     */
    private List<DepartmentResDTO> centralDepartments() {
        Integer columns = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.columns WHERE LOWER(table_name) = 'departments' AND LOWER(column_name) IN ('code', 'name')",
                Integer.class);
        if (columns == null || columns < 2) return null;
        List<DepartmentResDTO> list = new java.util.ArrayList<>();
        jdbcTemplate.query("SELECT code, name FROM departments ORDER BY code", (org.springframework.jdbc.core.RowCallbackHandler) rs -> {
            String code = rs.getString("code");
            list.add(DepartmentResDTO.builder()
                    .id((long) (list.size() + 1))
                    .departmentCode(code)
                    .departmentName(rs.getString("name"))
                    .shortName(code)
                    .displayOrder(list.size())
                    .isActive(true)
                    .build());
        });
        return list;
    }

    public List<DepartmentResDTO> getActiveDepartments() {
        List<DepartmentResDTO> central = centralDepartments();
        if (central != null) return central;
        return departmentRepo.findAllByIsActiveTrueOrderByDisplayOrderAscDepartmentNameAsc()
                .stream()
                .map(this::mapToDTO)
                .collect(Collectors.toList());
    }

    public List<DepartmentResDTO> getAllDepartmentsList() {
        List<DepartmentResDTO> central = centralDepartments();
        if (central != null) return central;
        return departmentRepo.findAllByOrderByDisplayOrderAscDepartmentNameAsc()
                .stream()
                .map(this::mapToDTO)
                .collect(Collectors.toList());
    }

    public PaginatedResponseDTO<DepartmentResDTO> getDepartmentsPaginated(
            String search, Boolean isActive, int page, int size, String sortBy, String sortDir) {
        List<DepartmentResDTO> central = centralDepartments();
        if (central != null) {
            String q = search == null ? "" : search.trim().toLowerCase();
            List<DepartmentResDTO> matched = central.stream()
                    .filter(d -> q.isEmpty() || d.getDepartmentCode().toLowerCase().contains(q)
                            || (d.getDepartmentName() != null && d.getDepartmentName().toLowerCase().contains(q)))
                    .collect(Collectors.toList());
            int safeSize = Math.max(1, size);
            int safePage = Math.max(0, page);
            int from = Math.min(safePage * safeSize, matched.size());
            int to = Math.min(from + safeSize, matched.size());
            int pages = (matched.size() + safeSize - 1) / safeSize;
            return new PaginatedResponseDTO<>(new java.util.ArrayList<>(matched.subList(from, to)), safePage, safeSize,
                    matched.size(), pages, to >= matched.size());
        }

        Sort sort = sortDir.equalsIgnoreCase(Sort.Direction.ASC.name())
                ? Sort.by(sortBy).ascending()
                : Sort.by(sortBy).descending();

        Pageable pageable = PageRequest.of(page, size, sort);

        Page<Department> deptPage;
        if (search != null && !search.trim().isEmpty()) {
            deptPage = departmentRepo.findByDepartmentNameContainingIgnoreCaseOrDepartmentCodeContainingIgnoreCaseOrShortNameContainingIgnoreCase(
                    search.trim(), search.trim(), search.trim(), pageable);
        } else {
            deptPage = departmentRepo.findAll(pageable);
        }

        List<DepartmentResDTO> content = deptPage.getContent().stream()
                .map(this::mapToDTO)
                .collect(Collectors.toList());

        return new PaginatedResponseDTO<>(
                content,
                deptPage.getNumber(),
                deptPage.getSize(),
                deptPage.getTotalElements(),
                deptPage.getTotalPages(),
                deptPage.isLast()
        );
    }

    public DepartmentResDTO getDepartmentById(Long id) {
        Department department = departmentRepo.findById(id)
                .orElseThrow(() -> new BadRequestException("Department not found with ID: " + id));
        return mapToDTO(department);
    }

    public Department findEntityByCode(String code) {
        if (code == null || code.trim().isEmpty()) {
            throw new BadRequestException("Department code cannot be empty");
        }
        return departmentRepo.findByDepartmentCodeIgnoreCase(code.trim())
                .orElseGet(() -> departmentRepo.findByDepartmentNameIgnoreCase(code.trim())
                        .orElseThrow(() -> new BadRequestException("Invalid Department: " + code)));
    }

    public DepartmentResDTO mapToDTO(Department department) {
        if (department == null) return null;
        return DepartmentResDTO.builder()
                .id(department.getId())
                .departmentCode(department.getDepartmentCode())
                .departmentName(department.getDepartmentName())
                .shortName(department.getShortName())
                .description(department.getDescription())
                .displayOrder(department.getDisplayOrder())
                .isActive(department.getIsActive())
                .createdAt(department.getCreatedAt())
                .updatedAt(department.getUpdatedAt())
                .build();
    }
}
