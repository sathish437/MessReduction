package com.hostel.MessReduction.Service;

import com.hostel.MessReduction.CustomException.BadRequestException;
import com.hostel.MessReduction.CustomException.StudentNotFoundException;
import com.hostel.MessReduction.Entity.ExtraSubmissionRequest;
import com.hostel.MessReduction.Entity.RequestStatus;
import com.hostel.MessReduction.Entity.StudentDetails;
import com.hostel.MessReduction.Repo.ExtraSubmissionRequestRepo;
import com.hostel.MessReduction.Repo.StudentDetailsRepo;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional
public class ExtraSubmissionService {

    private final ExtraSubmissionRequestRepo extraSubmissionRequestRepo;
    private final StudentDetailsRepo studentDetailsRepo;
    private final NotificationService notificationService;
    private final StaffPositionService staffPositionService;

    public ExtraSubmissionRequest requestExtraSubmission(Long studentId, String reason) {
        StudentDetails student = studentDetailsRepo.findById(studentId)
                .orElseThrow(() -> new StudentNotFoundException("Student not found"));

        // Check if there's already a pending request
        boolean hasPending = extraSubmissionRequestRepo.findByStudentDetailsStudentId(studentId).stream()
                .anyMatch(req -> req.getStatus() == RequestStatus.PENDING);
        if (hasPending) {
            throw new BadRequestException("You already have a pending extra submission request.");
        }

        ExtraSubmissionRequest request = new ExtraSubmissionRequest();
        request.setStudentDetails(student);
        request.setReason(reason);
        request.setStatus(RequestStatus.PENDING);
        
        ExtraSubmissionRequest saved = extraSubmissionRequestRepo.save(request);

        // The hostel office decides these, in GCES Office; the Mess Reduction administrator only views.
        notificationService.createNotification(
                staffPositionService.singleQueue(com.hostel.MessReduction.Entity.Role.Office).getUserName(),
                "New extra submission request from " + student.getName() + ". Decide it in GCES Office today.", "EXTRA_REQUEST", saved.getId());

        return saved;
    }

    public List<ExtraSubmissionRequest> getRequestsByStudent(Long studentId) {
        List<ExtraSubmissionRequest> list = extraSubmissionRequestRepo.findByStudentDetailsStudentId(studentId);
        for (ExtraSubmissionRequest req : list) {
            if (req.getStudentDetails() != null && req.getStudentDetails().resetSubmissionCountIfNewDay()) {
                studentDetailsRepo.save(req.getStudentDetails());
            }
        }
        return list;
    }
}
