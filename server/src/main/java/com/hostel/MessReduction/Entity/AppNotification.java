package com.hostel.MessReduction.Entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
@Entity
@Table(name = "mr_app_notification", indexes = {
        @Index(name = "idx_an_recipient_read", columnList = "recipientUsername, isRead"),
        @Index(name = "idx_an_whatsapp_status", columnList = "whatsappStatus"),
        @Index(name = "idx_an_created_at", columnList = "createdAt")
})
public class AppNotification {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String recipientUsername; // Can be a specific studentId/userName or a generic Role like "Warden"

    /** Holds a whole reject reason (500 letters); the GCES Hostel inbox takes 1000. See TextColumnWidths. */
    @Column(nullable = false, length = 1000)
    private String message;

    @Column(nullable = false)
    private String type; // "NORMAL_REQUEST", "EMERGENCY_REQUEST", "APPROVED", "REJECTED", "REMINDER"

    @Column(nullable = false)
    private boolean isRead = false;

    private Long relatedFormId;

    @CreationTimestamp
    @Column(updatable = false)
    private LocalDateTime createdAt;

    @Column(length = 20)
    private String whatsappStatus = "PENDING";

    @Column
    private Integer retryCount = 0;

    @Column
    private LocalDateTime sentTime;

    @Column(length = 50)
    private String recipientRole;
}
