import { useState } from "react";
import { Button, Notice } from "../ui/kit";
import { addDaysIso, daysBetween, formatDate, formatTime } from "../lib/requests";

const ist = new Intl.DateTimeFormat("sv-SE", { timeZone: "Asia/Kolkata" });
const time = (v) => v?.length === 5 ? v + ":00" : v;

export default function ApprovalEditor({ request, onApprove, cancel, busy, office }) {
  const [r] = useState(request);
  const [values, setValues] = useState({
    leaveDate: r.leaveDate, leaveTime: r.leaveTime,
    arrivalDate: r.arrivalDate, arrivalTime: r.arrivalTime, reason: "",
  });
  const [error, setError] = useState("");
  const set = key => e => {
    setError("");
    setValues({ ...values, [key]: e.target.value });
  };
  const n = r.deductionDays ?? 3;
  const today = ist.format(new Date());
  const earliest = values.leaveDate ? addDaysIso(values.leaveDate, n + 2) : null;
  const eligible = daysBetween(values.leaveDate, values.arrivalDate) - 1 - n;
  const unchanged = values.leaveDate === r.leaveDate && values.arrivalDate === r.arrivalDate &&
    time(values.leaveTime) === time(r.leaveTime) && time(values.arrivalTime) === time(r.arrivalTime);
  let problem = "";
  if (!values.leaveDate || !values.arrivalDate || !values.leaveTime || !values.arrivalTime)
    problem = "Enter both dates and times.";
  else if (values.leaveDate < today)
    problem = "Leaving date cannot be before " + formatDate(today) + ".";
  else if (eligible < 1)
    problem = "No eligible days. Choose an arrival date on or after " + formatDate(earliest) + ".";
  else if (unchanged) problem = "Change a date or time to continue.";
  else if (!values.reason.trim()) problem = "Enter a reason for the student.";

  async function submit(e) {
    e.preventDefault();
    if (problem || busy) return;
    const res = await onApprove({
      ...values, reason: values.reason.trim(), leaveTime: time(values.leaveTime), arrivalTime: time(values.arrivalTime),
      originalLeaveDate: r.leaveDate, originalLeaveTime: r.leaveTime,
      originalArrivalDate: r.arrivalDate, originalArrivalTime: r.arrivalTime,
    });
    if (!res?.ok) setError(res?.message || "Could not approve. Refresh and review the request.");
  }

  return (
    <form className="space-y-4 p-5" onSubmit={submit} noValidate>
      <h3 className="font-semibold">Edit dates and approve</h3>
      <p className="text-sm">Current schedule · {formatDate(r.leaveDate)} {formatTime(r.leaveTime)} – {formatDate(r.arrivalDate)} {formatTime(r.arrivalTime)}</p>
      <div className="grid grid-cols-2 gap-3">
        {[["leaveDate", "Leaving date"], ["leaveTime", "Leaving time"], ["arrivalDate", "Arrival date"], ["arrivalTime", "Arrival time"]].map(([key,label]) =>
          <label key={key} className="text-sm">{label}
            <input className="mt-1 w-full" type={key.endsWith("Time") ? "time" : "date"}
              min={key === "leaveDate" ? today : key === "arrivalDate" ? earliest : undefined}
              value={values[key]} onChange={set(key)} required />
          </label>
        )}
      </div>
      <p className="text-sm">Leaving and arrival days are billed. Deduct {n} more days from the days in between. At least one reduction day is required.</p>
      <strong aria-live="polite">{Math.max(0, eligible)} reduction day{eligible === 1 ? "" : "s"}</strong>
      <label className="block text-sm">Reason for correction
        <textarea className="mt-1 w-full" value={values.reason} onChange={set("reason")} maxLength={300} required />
      </label>
      <p className="text-sm">The student and reviewers will see your name, both schedules and the reason.</p>
      {(problem || error) && <div role="alert"><Notice tone="danger">{problem || error}</Notice></div>}
      <div className="flex flex-wrap gap-2">
        <Button onClick={cancel} disabled={busy}>Cancel edit</Button>
        <Button type="submit" variant="primary" loading={busy} disabled={!!problem}>{office ? "Save and confirm reduction" : "Save and forward"}</Button>
      </div>
    </form>
  );
}
