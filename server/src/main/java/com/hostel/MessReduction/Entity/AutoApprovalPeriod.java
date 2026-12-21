package com.hostel.MessReduction.Entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

@Entity
@Table(name = "mr_auto_approval_period")
@Getter @Setter
public class AutoApprovalPeriod {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Version private long version;
    private String username;
    private LocalDate fromDate;
    private LocalDate toDate;
    private String department;
    @Column(name = "year_filter") private String year;
    private LocalDateTime startedAt;
    private LocalDateTime closedAt;
    private String updatedBy;

    public enum Decision { MANUAL, QUEUED, APPROVED }

    @org.hibernate.annotations.OptimisticLock(excluded = true)
    @ElementCollection
    @CollectionTable(name = "mr_auto_approval_item", joinColumns = @JoinColumn(name = "period_id"))
    @MapKeyColumn(name = "form_id")
    @Enumerated(EnumType.STRING)
    @Column(name = "decision")
    private Map<Long, Decision> decisions = new HashMap<>();
}
