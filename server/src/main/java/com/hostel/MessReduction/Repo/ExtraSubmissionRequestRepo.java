package com.hostel.MessReduction.Repo;

import com.hostel.MessReduction.Entity.ExtraSubmissionRequest;
import com.hostel.MessReduction.Entity.RequestStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ExtraSubmissionRequestRepo extends JpaRepository<ExtraSubmissionRequest, Long> {
    List<ExtraSubmissionRequest> findByStudentDetailsStudentId(Long studentId);
    
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"studentDetails"})
    List<ExtraSubmissionRequest> findByStatus(RequestStatus status);

    long countByStatusAndCreatedAtGreaterThanEqual(RequestStatus status, java.time.LocalDateTime from);

    /**
     * Closes requests still undecided from an earlier day. One conditional update, so a
     * decision the hostel office makes at the same moment is never overwritten, and running it
     * again (or after several days off) changes nothing more. Returns how many were closed.
     */
    @org.springframework.transaction.annotation.Transactional
    @org.springframework.data.jpa.repository.Modifying(clearAutomatically = true, flushAutomatically = true)
    @org.springframework.data.jpa.repository.Query("UPDATE ExtraSubmissionRequest e SET e.status = com.hostel.MessReduction.Entity.RequestStatus.REJECTED, "
            + "e.approvedBy = :by, e.approvedAt = :now WHERE e.status = com.hostel.MessReduction.Entity.RequestStatus.PENDING AND e.createdAt < :today")
    int closeUndecidedBefore(@org.springframework.data.repository.query.Param("today") java.time.LocalDateTime today,
                             @org.springframework.data.repository.query.Param("by") String by,
                             @org.springframework.data.repository.query.Param("now") java.time.LocalDateTime now);

    @org.springframework.data.jpa.repository.Modifying(clearAutomatically = true, flushAutomatically = true)
    @org.springframework.data.jpa.repository.Query("DELETE FROM ExtraSubmissionRequest e WHERE e.studentDetails.id IN :studentIds")
    int deleteExtraSubmissionsByStudentIdsIn(@org.springframework.data.repository.query.Param("studentIds") List<Long> studentIds);
}
