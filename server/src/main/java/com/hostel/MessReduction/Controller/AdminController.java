package com.hostel.MessReduction.Controller;

import com.hostel.MessReduction.DTO.ResDTO.PaginatedResponseDTO;
import com.hostel.MessReduction.DTO.ResDTO.ReductionFormResDTO;
import com.hostel.MessReduction.DTO.ResDTO.StudentResponseDTO;
import com.hostel.MessReduction.Entity.Gender;
import com.hostel.MessReduction.Service.AdminService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * The Mess Reduction administrator's area is a read-only history of each student's mess
 * reductions. Students, positions, settings and extra requests are all managed in GCES
 * Office, so this controller has no write endpoints.
 */
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminController {

    private final AdminService adminService;

    /** Students with their number of approved reductions and total reduced days. */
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

    /** Every request of one student, newest leave first, with reduced days and the month-wise split. */
    @GetMapping("/students/{id}/reductions")
    public ResponseEntity<List<ReductionFormResDTO>> getStudentReductions(@PathVariable Long id) {
        return ResponseEntity.ok(adminService.getStudentReductions(id));
    }
}
