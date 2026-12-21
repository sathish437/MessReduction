package com.hostel.MessReduction.DTO.ReqDTO;

import com.hostel.MessReduction.CustomException.BadRequestException;
import com.hostel.MessReduction.Entity.ReductionForm;
import com.hostel.MessReduction.utils.ReducedDays;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Objects;

public record ApprovalDateEdit(
        LocalDate originalLeaveDate, LocalTime originalLeaveTime,
        LocalDate originalArrivalDate, LocalTime originalArrivalTime,
        LocalDate leaveDate, LocalTime leaveTime, LocalDate arrivalDate, LocalTime arrivalTime,
        String reason) {

    public long validate(ReductionForm form, LocalDate today, int deduction) {
        if (!Objects.equals(originalLeaveDate, form.getLeaveDate()) ||
            !Objects.equals(originalLeaveTime, form.getLeaveTime()) ||
            !Objects.equals(originalArrivalDate, form.getArrivalDate()) ||
            !Objects.equals(originalArrivalTime, form.getArrivalTime())) {
            throw new BadRequestException("The student’s dates have changed. Refresh and review the latest request.");
        }
        if (leaveDate == null || arrivalDate == null || leaveTime == null || arrivalTime == null)
            throw new BadRequestException("Enter both leaving and arrival dates and times.");
        if (leaveDate.isBefore(today))
            throw new BadRequestException("Leaving date cannot be before today (" + today + ").");
        if (!arrivalDate.isAfter(leaveDate))
            throw new BadRequestException("Arrival must be after the leaving date.");
        if (leaveDate.equals(originalLeaveDate) && arrivalDate.equals(originalArrivalDate) &&
            leaveTime.equals(originalLeaveTime) && arrivalTime.equals(originalArrivalTime))
            throw new BadRequestException("Change a date or time, or use normal approval.");
        long days = ReducedDays.reduced(leaveDate, null, arrivalDate, deduction);
        if (days < 1)
            throw new BadRequestException("No eligible days. Leaving and arrival days are billed. After deducting " +
                deduction + " days, the earliest valid arrival is " + leaveDate.plusDays(deduction + 2L) + ".");
        if (reason == null || reason.isBlank() || reason.strip().length() > 300)
            throw new BadRequestException("Enter the reason for this correction (up to 300 characters).");
        return days;
    }
}
