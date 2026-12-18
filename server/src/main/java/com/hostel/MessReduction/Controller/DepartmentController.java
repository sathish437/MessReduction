package com.hostel.MessReduction.Controller;

import com.hostel.MessReduction.DTO.ResDTO.DepartmentResDTO;
import com.hostel.MessReduction.DTO.ResDTO.PaginatedResponseDTO;
import com.hostel.MessReduction.Service.DepartmentService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/departments")
@RequiredArgsConstructor
public class DepartmentController {

    private final DepartmentService departmentService;

    @GetMapping("/active")
    public ResponseEntity<List<DepartmentResDTO>> getActiveDepartments() {
        return ResponseEntity.ok(departmentService.getActiveDepartments());
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'Warden', 'DeputyWarden', 'Office')")
    public ResponseEntity<?> getDepartments(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Boolean isActive,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "100") int size,
            @RequestParam(defaultValue = "displayOrder") String sortBy,
            @RequestParam(defaultValue = "asc") String sortDir,
            @RequestParam(required = false, defaultValue = "false") boolean paged) {

        if (!paged && (search == null || search.trim().isEmpty())) {
            return ResponseEntity.ok(departmentService.getAllDepartmentsList());
        }

        PaginatedResponseDTO<DepartmentResDTO> result = departmentService.getDepartmentsPaginated(
                search, isActive, page, size, sortBy, sortDir);
        return ResponseEntity.ok(result);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'Warden', 'DeputyWarden', 'Office')")
    public ResponseEntity<DepartmentResDTO> getDepartmentById(@PathVariable Long id) {
        return ResponseEntity.ok(departmentService.getDepartmentById(id));
    }

    // Departments are added and changed only in GCES Office; Mess Reduction lists the same departments.
}
