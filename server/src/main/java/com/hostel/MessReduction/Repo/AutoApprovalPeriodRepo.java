package com.hostel.MessReduction.Repo;

import com.hostel.MessReduction.Entity.AutoApprovalPeriod;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AutoApprovalPeriodRepo extends JpaRepository<AutoApprovalPeriod, Long> {
    Optional<AutoApprovalPeriod> findFirstByUsernameAndClosedAtIsNullOrderByIdDesc(String username);
    List<AutoApprovalPeriod> findByUsernameOrderByIdDesc(String username);
}
