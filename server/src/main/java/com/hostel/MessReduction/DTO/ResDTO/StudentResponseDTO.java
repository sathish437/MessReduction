package com.hostel.MessReduction.DTO.ResDTO;

import com.hostel.MessReduction.Entity.Gender;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class StudentResponseDTO {
    private Long studentId;
    private String name;
    private String registerNo;
    private String rollNo;
    private String department;
    private Gender gender;
    private LocalDate dob;
    private String emailId;
    private String phoneNo;
    private Integer currentYear;
    /** Approved requests the student has not deleted. */
    private long approvedReductions;
    /** Reduced days over those approved requests (the Office report's count). */
    private long reducedDays;

    public StudentResponseDTO(Long studentId, String name, String registerNo, String rollNo, String department,
                              Gender gender, LocalDate dob, String emailId, String phoneNo, Integer currentYear) {
        this(studentId, name, registerNo, rollNo, department, gender, dob, emailId, phoneNo, currentYear, 0, 0);
    }
}
