package com.hostel.MessReduction.DTO.ReqDTO;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** What the hostel officer checked in person before the final approval. */
@Getter
@Setter
@NoArgsConstructor
public class OfficeVerificationReqDTO {
    private boolean visitedInPerson;
    private boolean duesCleared;
    private boolean receiptVerified;
    private String receiptNumber;
    // Preserve the JSON numeric type so fractional paise cannot be truncated to Long.
    private Number receiptAmountPaise;
    private Long receiptBillLineId;
    private String note;
}
