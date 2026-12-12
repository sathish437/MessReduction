package com.hostel.MessReduction.Controller;

import com.hostel.MessReduction.DTO.ResDTO.DepartmentResDTO;
import com.hostel.MessReduction.DTO.ResDTO.PaginatedResponseDTO;
import com.hostel.MessReduction.Service.DepartmentService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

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

    /** Departments are added and changed in GCES Office; Mess Reduction lists the same departments. */
    private static final String DEPARTMENTS_MOVED = "Departments are managed in GCES Office. Mess Reduction lists the same departments.";

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, Object>> createDepartment(@RequestBody(required = false) Object ignored) {
        return ResponseEntity.status(HttpStatus.GONE).body(Map.of("message", DEPARTMENTS_MOVED));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, Object>> updateDepartment(@PathVariable Long id, @RequestBody(required = false) Object ignored) {
        return ResponseEntity.status(HttpStatus.GONE).body(Map.of("message", DEPARTMENTS_MOVED));
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, Object>> toggleDepartmentStatus(@PathVariable Long id, @RequestBody(required = false) Object ignored) {
        return ResponseEntity.status(HttpStatus.GONE).body(Map.of("message", DEPARTMENTS_MOVED));
    }
}
