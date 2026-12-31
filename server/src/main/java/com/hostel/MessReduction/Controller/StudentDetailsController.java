package com.hostel.MessReduction.Controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/student")
@Tag(name = "Student Details", description = "Student management and onboarding APIs")
public class StudentDetailsController {

    /**
     * Retired: students are not registered here any more. They sign in with their GCES Hostel
     * register number and password, and their record is created from the central identity.
     */
    @PostMapping("/reg")
    @Operation(summary = "Retired: student records are created from the central GCES Hostel identity at sign-in")
    public ResponseEntity<Map<String, Object>> studentDetail() {
        return ResponseEntity.status(org.springframework.http.HttpStatus.GONE).body(Map.of(
                "success", false,
                "message", "Registration is no longer needed. Sign in with your GCES Hostel register number and password."));
    }

    /**
     * Retired: students cannot change their mobile, roll number or other details here. They
     * come from the hostel records at every sign-in, and the hostel office corrects them.
     */
    @PostMapping("/complete-profile")
    @Operation(summary = "Retired: student details come from the hostel records")
    public ResponseEntity<Map<String, Object>> completeProfile() {
        return ResponseEntity.status(org.springframework.http.HttpStatus.GONE).body(Map.of(
                "success", false,
                "message", "Your details come from the hostel records and cannot be changed here. If something is wrong, tell the hostel office."));
    }
}
