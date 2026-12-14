package com.hostel.MessReduction.Entity;

public enum FormStatus {
    PendingWarden,
    PendingDeputyWarden,
    PendingOffice,
    Approved,
    RejectedWarden,
    RejectedDeputyWarden,
    RejectedOffice,
    /** Not fully approved by the end of its leaving day (midnight, hostel time). */
    Expired
}
