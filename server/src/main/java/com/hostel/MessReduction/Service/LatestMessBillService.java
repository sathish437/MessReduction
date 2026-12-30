package com.hostel.MessReduction.Service;

import com.hostel.MessReduction.CustomException.ReductionFormNotFoundException;
import com.hostel.MessReduction.Entity.ReductionForm;
import com.hostel.MessReduction.Repo.ReductionFormRepo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The student's latest finalized monthly mess bill from GCESHostel's billing, for
 * the hostel office to compare with the payment receipt the student brings.
 *
 * Billing records what was charged, not what was paid: there is no payment record,
 * so this never says a bill is paid. The officer confirms that from the receipt.
 */
@Service
public class LatestMessBillService {

    private static final Logger log = LoggerFactory.getLogger(LatestMessBillService.class);

    private final ReductionFormRepo reductionFormRepo;
    private final HostelDbReadService hostelDbReadService;
    private final JdbcTemplate mainJdbc;

    public LatestMessBillService(ReductionFormRepo reductionFormRepo, HostelDbReadService hostelDbReadService, JdbcTemplate mainJdbc) {
        this.reductionFormRepo = reductionFormRepo;
        this.hostelDbReadService = hostelDbReadService;
        this.mainJdbc = mainJdbc;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> forForm(Long formId, String userName) {
        ReductionForm form = reductionFormRepo.findById(formId)
                .orElseThrow(() -> new ReductionFormNotFoundException("Form not found with id: " + formId));
        String registerNo = form.getStudentDetails() != null ? form.getStudentDetails().getRegisterNo() : null;
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("formId", formId);
        out.put("registerNo", registerNo);
        out.put("paymentRecorded", false);
        out.put("latestBill", registerNo == null ? null : latest(registerNo));
        return out;
    }

    public boolean matchesLatest(ReductionForm form, Long lineId) {
        if (lineId == null || form.getStudentDetails() == null) return false;
        String register = form.getStudentDetails().getRegisterNo();
        if (register == null || register.isBlank()) return false;
        Map<String, Object> row = latest(register);
        return row != null && lineId.equals(row.get("billLineId"));
    }

    private Map<String, Object> latest(String registerNo) {
        JdbcTemplate jdbc = hostelDbReadService.isConfigured() ? hostelDbReadService.getJdbcTemplate() : mainJdbc;
        try {
            List<Map<String, Object>> rows = jdbc.queryForList(
                    "SELECT l.id AS \"billLineId\", p.bill_year AS year, p.bill_month AS month, p.finalized_at AS \"finalizedAt\", " +
                    "l.current_amount AS \"currentAmount\", l.previous_dues AS \"previousDues\", l.total_amount AS \"totalAmount\", " +
                    "l.mess_days AS \"messDays\" " +
                    "FROM mess_bill_lines l JOIN mess_bill_periods p ON p.id = l.period_id AND l.revision = p.revision " +
                    "WHERE p.status = 'FINALIZED' AND TRIM(l.register_no) = ? " +
                    "ORDER BY p.bill_year DESC, p.bill_month DESC LIMIT 1",
                    registerNo.trim());
            return rows.isEmpty() ? null : rows.get(0);
        } catch (Exception e) {
            log.warn("Latest mess bill for {} could not be read: {}", registerNo, e.getMessage());
            return null;
        }
    }
}
