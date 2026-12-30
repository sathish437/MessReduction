package com.hostel.MessReduction.MappingDTO;

import com.hostel.MessReduction.DTO.ReqDTO.ReductionFormReqDTO;
import com.hostel.MessReduction.DTO.ResDTO.ReductionFormResDTO;
import com.hostel.MessReduction.Entity.ReductionForm;
import com.hostel.MessReduction.Entity.StudentDetails;

import java.time.LocalDate;

public class ReductionFormMapper {
    public static ReductionForm mapToReductionForm(ReductionFormReqDTO reductionFormReqDTO, StudentDetails studentDetails, LocalDate presentDate, Long totalHolidays, String assignedDeputyWarden){
        ReductionForm reductionForm=new ReductionForm();

        reductionForm.setStudentDetails(studentDetails);
        reductionForm.setYear(reductionFormReqDTO.getYear());
        reductionForm.setRoomNo(reductionFormReqDTO.getRoomNo());
        reductionForm.setLeaveDate(reductionFormReqDTO.getLeaveDate());
        reductionForm.setLeaveTime(reductionFormReqDTO.getLeaveTime());
        reductionForm.setAssignedDeputyWarden(assignedDeputyWarden);
        reductionForm.setArrivalDate(reductionFormReqDTO.getArrivalDate());
        reductionForm.setArrivalTime(reductionFormReqDTO.getArrivalTime());
        reductionForm.setPresentDate(presentDate);
        reductionForm.setTotalHolidays(totalHolidays);
        reductionForm.setReason(reductionFormReqDTO.getReason());
        reductionForm.setToDate(reductionFormReqDTO.getToDate());
        reductionForm.setAdditionalRemarks(reductionFormReqDTO.getAdditionalRemarks());
        reductionForm.setSubmittedAt(com.hostel.MessReduction.utils.DateTimeUtil.nowLocalDateTime());

        return reductionForm;
    }

    public static ReductionFormResDTO mapToReductionFormResDTO(ReductionForm reductionForm){
        if (reductionForm == null) {
            return null;
        }
        ReductionFormResDTO reductionFormResDTO=new ReductionFormResDTO();

        reductionFormResDTO.setFormId(reductionForm.getFormId());

        StudentDetails studentDetails = reductionForm.getStudentDetails();
        if (studentDetails != null) {
            reductionFormResDTO.setStudentId(studentDetails.getStudentId());
            reductionFormResDTO.setName(studentDetails.getName());
            reductionFormResDTO.setDepartment(studentDetails.getDepartment());
            reductionFormResDTO.setRegisterNo(studentDetails.getRegisterNo());
            reductionFormResDTO.setRollNo(studentDetails.getRollNo());
            reductionFormResDTO.setGender(studentDetails.getGender());
            reductionFormResDTO.setPhoneNo(studentDetails.getPhoneNo());
        }

        reductionFormResDTO.setYear(reductionForm.getYear());
        reductionFormResDTO.setDeductionDays(com.hostel.MessReduction.utils.ReducedDays.deductionOf(reductionForm));
        if (reductionForm.getHistory() != null) {
            reductionFormResDTO.setDateChanges(reductionForm.getHistory().stream()
                    .filter(h -> h.getEventType() != null && h.getEventType().startsWith("Dates corrected by "))
                    .sorted(java.util.Comparator.comparing(h -> h.getId()))
                    .map(h -> h.getEventType() + " - " + h.getComment()).toList());
        }
        reductionFormResDTO.setRoomNo(reductionForm.getRoomNo());
        reductionFormResDTO.setLeaveDate(reductionForm.getLeaveDate());
        reductionFormResDTO.setLeaveTime(reductionForm.getLeaveTime());
        reductionFormResDTO.setAssignedDeputyWarden(reductionForm.getAssignedDeputyWarden());
        reductionFormResDTO.setArrivalDate(reductionForm.getArrivalDate());
        reductionFormResDTO.setArrivalTime(reductionForm.getArrivalTime());
        reductionFormResDTO.setPresentDate(reductionForm.getPresentDate());
        // The days the request reduces under the current rule (ReducedDays), also for
        // requests stored with the old count; the stored deduction is kept.
        applyReducedDays(reductionFormResDTO, reductionForm, null);
        reductionFormResDTO.setReason(reductionForm.getReason());
        reductionFormResDTO.setCurrentStatus(reductionForm.getCurrentStatus());
        reductionFormResDTO.setRejectReason(reductionForm.getRejectReason());
        reductionFormResDTO.setSubmittedAt(reductionForm.getSubmittedAt());
        reductionFormResDTO.setToDate(reductionForm.getToDate());
        reductionFormResDTO.setAdditionalRemarks(reductionForm.getAdditionalRemarks());
        reductionFormResDTO.setResubmissionCount(reductionForm.getResubmissionCount());
        reductionFormResDTO.setDeletedByStudent(reductionForm.isDeletedByStudent());
        reductionFormResDTO.setDeletedAt(reductionForm.getDeletedAt());
        reductionFormResDTO.setRejectedStage(reductionForm.getRejectedStage() != null ? reductionForm.getRejectedStage().name() : null);
        reductionFormResDTO.setRejectedAt(reductionForm.getRejectedAt());
        reductionFormResDTO.setResumeStage(reductionForm.getResumeStage() != null ? reductionForm.getResumeStage().name() : null);
        reductionFormResDTO.setActive(reductionForm.isActive());
        reductionFormResDTO.setOfficeVisitConfirmed(reductionForm.isOfficeVisitConfirmed());
        reductionFormResDTO.setDuesCleared(reductionForm.isDuesCleared());
        reductionFormResDTO.setReceiptVerified(reductionForm.isReceiptVerified());
        reductionFormResDTO.setOfficeVerified(reductionForm.isOfficeVerified());
        reductionFormResDTO.setReceiptNumber(reductionForm.getReceiptNumber());
        reductionFormResDTO.setReceiptAmountPaise(reductionForm.getReceiptAmountPaise());
        reductionFormResDTO.setReceiptBillLineId(reductionForm.getReceiptBillLineId());
        reductionFormResDTO.setVerificationNote(reductionForm.getVerificationNote());
        reductionFormResDTO.setVerifiedBy(reductionForm.getVerifiedBy());
        reductionFormResDTO.setVerifiedAt(reductionForm.getVerifiedAt());
        return reductionFormResDTO;
    }

    public static ReductionFormResDTO mapToOfficeReportDTO(ReductionForm reductionForm, int adminN) {
        if (reductionForm == null) {
            return null;
        }
        ReductionFormResDTO dto = mapToReductionFormResDTO(reductionForm);
        // adminN only counts a request that records neither its deduction nor its days.
        applyReducedDays(dto, reductionForm, adminN);
        return dto;
    }

    private static void applyReducedDays(ReductionFormResDTO dto, ReductionForm form, Integer fallbackDeduction) {
        Long reduced = com.hostel.MessReduction.utils.ReducedDays.effective(form, fallbackDeduction);
        dto.setTotalHolidays(reduced);
        dto.setMonthWiseHolidays(com.hostel.MessReduction.utils.HolidayReportHelper.calculateMonthWiseHolidays(
                form.getLeaveDate(),
                com.hostel.MessReduction.utils.ReducedDays.lastAwayDay(form.getLeaveDate(), form.getToDate(), form.getArrivalDate()),
                reduced));
    }
}
