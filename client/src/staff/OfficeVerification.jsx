import { useEffect, useState } from "react";
import { ShieldCheck } from "lucide-react";
import apiClient from "../api/apiClient";
import { Button, Field, Notice, Spinner } from "../ui/kit";
import { errorMessage, formatDateTime } from "../lib/requests";

const money = new Intl.NumberFormat("en-IN", { style: "currency", currency: "INR", minimumFractionDigits: 2 });
const monthName = (y, m) => new Date(y, m - 1, 1).toLocaleString("en-IN", { month: "long", year: "numeric" });

/**
 * The hostel office's in-person check before its final approval: the student came to the
 * office, earlier mess bill dues are cleared, and the payment receipt was seen. The latest
 * finalized bill is shown for comparison; billing does not record payments, so the officer
 * confirms payment from the receipt.
 */
export default function OfficeVerification({ request, onSaved }) {
  const r = request;
  const [bill, setBill] = useState({ loading: true, data: null, error: null });
  const [values, setValues] = useState(() => fromRequest(r));
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState(null);

  useEffect(() => {
    setValues(fromRequest(r));
    setError(null);
  }, [r.formId, r.verifiedAt]); // eslint-disable-line react-hooks/exhaustive-deps

  useEffect(() => {
    let live = true;
    setBill({ loading: true, data: null, error: null });
    apiClient
      .get(`/api/hostelStaff/staff/office/${r.formId}/latest-bill`)
      .then((res) => live && setBill({ loading: false, data: res.data?.latestBill || null, error: null }))
      .catch((err) => live && setBill({ loading: false, data: null, error: errorMessage(err, "The latest bill could not be loaded.") }));
    return () => {
      live = false;
    };
  }, [r.formId]);

  const set = (k) => (e) => setValues((v) => ({ ...v, [k]: e.target.type === "checkbox" ? e.target.checked : e.target.value }));
  const changed = JSON.stringify(values) !== JSON.stringify(fromRequest(r));

  const save = async (e) => {
    e.preventDefault();
    if (values.receiptVerified && !values.receiptNumber.trim()) {
      setError("Enter the number of the receipt you checked.");
      return;
    }
    const match = /^(\d{1,10})(?:\.(\d{1,2}))?$/.exec(values.amount.trim());
    const paise = match ? Number(match[1] + (match[2] || "").padEnd(2, "0")) : 0;
    if (values.receiptVerified && !paise) {
      setError("Enter the receipt amount in rupees, for example 307.50.");
      return;
    }
    if (values.receiptVerified && (!bill.data?.billLineId || (r.receiptBillLineId && r.receiptBillLineId !== bill.data.billLineId && values.receiptNumber.trim() === r.receiptNumber))) {
      setError("Check the latest finalized bill and its receipt before saving.");
      return;
    }
    setSaving(true);
    setError(null);
    try {
      const res = await apiClient.put(`/api/hostelStaff/staff/office/${r.formId}/verification`, {
        visitedInPerson: values.visitedInPerson,
        duesCleared: values.duesCleared,
        receiptVerified: values.receiptVerified,
        receiptNumber: values.receiptNumber.trim() || null,
        receiptAmountPaise: values.receiptVerified ? paise : null,
        receiptBillLineId: values.receiptVerified ? bill.data.billLineId : null,
        note: values.note.trim() || null,
      });
      onSaved?.(res.data);
    } catch (err) {
      setError(errorMessage(err, "The verification could not be saved."));
    } finally {
      setSaving(false);
    }
  };

  const b = bill.data;
  return (
    <form onSubmit={save} noValidate className="flex flex-col gap-4" aria-label="In-person verification">
      <div className="rounded-[var(--radius-lg)] border border-[var(--theme-border)] bg-[var(--theme-card-muted)] p-4 text-[13.5px]">
        <p className="text-[12px] font-medium text-[var(--theme-text-faint)]">Latest finalized mess bill</p>
        {bill.loading ? (
          <p className="mt-1 flex items-center gap-2 text-[var(--theme-text-secondary)]"><Spinner /> Loading</p>
        ) : bill.error ? (
          <p className="mt-1 text-[var(--theme-text-secondary)]">{bill.error}</p>
        ) : b ? (
          <>
            <p className="mt-0.5 text-[15px] font-semibold text-[var(--theme-text-primary)]">
              {monthName(b.year, b.month)}: <span className="tnum">{money.format(Number(b.totalAmount))}</span>
            </p>
            <p className="tnum text-[12.5px] text-[var(--theme-text-secondary)]">
              Month {money.format(Number(b.currentAmount))} + earlier dues {money.format(Number(b.previousDues))}
            </p>
          </>
        ) : (
          <p className="mt-1 text-[var(--theme-text-secondary)]">No finalized bill for this student yet.</p>
        )}
        <p className="mt-2 text-[12px] text-[var(--theme-text-faint)]">Payments are not recorded in the system. Check the receipt the student brings.</p>
      </div>

      <fieldset className="flex flex-col gap-2.5">
        <legend className="sr-only">Checks</legend>
        <Check checked={values.visitedInPerson} onChange={set("visitedInPerson")} label="The student came to the office in person" />
        <Check checked={values.duesCleared} onChange={set("duesCleared")} label="Earlier mess bill dues are cleared" />
        <Check checked={values.receiptVerified} onChange={set("receiptVerified")} label="I checked the latest mess bill payment receipt" />
      </fieldset>

      <div className="grid gap-3 sm:grid-cols-2">
        <Field label="Receipt number" required={values.receiptVerified} optional={!values.receiptVerified}>
          {(p) => <input {...p} value={values.receiptNumber} onChange={set("receiptNumber")} maxLength={60} autoComplete="off" className="w-full tnum" />}
        </Field>
        <Field label="Receipt amount (₹)" required={values.receiptVerified} optional={!values.receiptVerified}>
          {(p) => <input {...p} inputMode="decimal" value={values.amount} onChange={set("amount")} placeholder="307.50" className="w-full tnum" />}
        </Field>
        <Field label="Note" optional>
          {(p) => <input {...p} value={values.note} onChange={set("note")} maxLength={500} autoComplete="off" className="w-full" />}
        </Field>
      </div>

      {error && <Notice tone="danger">{error}</Notice>}
      {r.verifiedBy && (
        <p className="text-[12px] text-[var(--theme-text-faint)]">Last recorded by {r.verifiedBy}{r.verifiedAt ? `, ${formatDateTime(r.verifiedAt)}` : ""}.</p>
      )}
      <div>
        <Button type="submit" variant="secondary" icon={ShieldCheck} loading={saving} disabled={!changed || saving}>
          Save verification
        </Button>
      </div>
    </form>
  );
}

function Check({ checked, onChange, label }) {
  return (
    <label className="flex cursor-pointer items-start gap-2.5 text-[14px] text-[var(--theme-text-primary)]">
      <input type="checkbox" className="mt-0.5 h-4 w-4 shrink-0" checked={checked} onChange={onChange} />
      <span>{label}</span>
    </label>
  );
}

function fromRequest(r) {
  return {
    visitedInPerson: !!r.officeVisitConfirmed,
    duesCleared: !!r.duesCleared,
    receiptVerified: !!r.receiptVerified,
    receiptNumber: r.receiptNumber || "",
    amount: r.receiptAmountPaise == null ? "" : (r.receiptAmountPaise / 100).toFixed(2),
    note: r.verificationNote || "",
  };
}
