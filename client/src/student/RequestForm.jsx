import { useMemo, useState } from "react";
import { ArrowRight, CalendarRange, Send } from "lucide-react";
import { Button, Field, Notice } from "../ui/kit";
import { daysBetween, formatDate, formatTime, todayIso } from "../lib/requests";
import { REASONS, OTHER } from "./formModel";

function validate(v) {
  const e = {};
  if (!v.year) e.year = "Choose your year of study.";
  if (!v.room || Number(v.room) < 1) e.room = "Enter your room number.";
  if (!v.leaveDate) e.leaveDate = "Choose the date you leave.";
  else if (v.leaveDate < todayIso()) e.leaveDate = "The leave date cannot be in the past.";
  if (!v.leaveTime) e.leaveTime = "Choose the time you leave.";
  if (!v.arrivalDate) e.arrivalDate = "Choose the date you return.";
  else if (v.leaveDate && v.arrivalDate < v.leaveDate) e.arrivalDate = "The return date must be after the leave date.";
  if (!v.arrivalTime) e.arrivalTime = "Choose the time you return.";
  if (!v.reason) e.reason = "Choose a reason.";
  if (v.reason === OTHER && !v.otherReason.trim()) e.otherReason = "Describe the reason.";
  return e;
}

/**
 * The mess reduction request form. Validation messages appear next to each field;
 * eligibility rules that live on the server (such as the minimum leave length)
 * come back as a message shown above the submit button.
 */
export default function RequestForm({ initial, editing, submitting, serverError, onSubmit, onCancel }) {
  const [values, setValues] = useState(initial);
  const [errors, setErrors] = useState({});
  const [submitted, setSubmitted] = useState(false);

  const set = (name) => (e) => {
    const value = e.target.value;
    setValues((v) => {
      const next = { ...v, [name]: value };
      if (name === "leaveDate" && next.arrivalDate && next.arrivalDate < value) next.arrivalDate = "";
      return next;
    });
    if (submitted) setErrors((prev) => ({ ...prev, [name]: undefined }));
  };

  const days = useMemo(() => daysBetween(values.leaveDate, values.arrivalDate), [values.leaveDate, values.arrivalDate]);

  const handleSubmit = (e) => {
    e.preventDefault();
    setSubmitted(true);
    const found = validate(values);
    setErrors(found);
    if (Object.keys(found).length) {
      const first = document.querySelector("[aria-invalid='true']");
      first?.focus();
      return;
    }
    onSubmit({
      year: parseInt(values.year, 10),
      roomNo: parseInt(values.room, 10),
      leaveDate: values.leaveDate,
      leaveTime: values.leaveTime.slice(0, 5),
      arrivalDate: values.arrivalDate,
      arrivalTime: values.arrivalTime.slice(0, 5),
      reason: values.reason === OTHER ? values.otherReason.trim() : values.reason,
      additionalRemarks: values.additionalRemarks.trim(),
      isEmergency: false,
    });
  };

  return (
    <form onSubmit={handleSubmit} noValidate className="divide-y divide-[var(--theme-border)]">
      <fieldset className="grid grid-cols-1 gap-4 px-5 py-5 sm:grid-cols-2 sm:px-6">
        <legend className="sr-only">Hostel details</legend>
        <p className="section-label sm:col-span-2">Hostel details</p>
        <Field label="Year of study" required error={errors.year}>
          {(p) => (
            <select {...p} value={values.year} onChange={set("year")} className="w-full">
              <option value="">Select year</option>
              <option value="1">1st year</option>
              <option value="2">2nd year</option>
              <option value="3">3rd year</option>
              <option value="4">4th year</option>
            </select>
          )}
        </Field>
        <Field label="Room number" required error={errors.room}>
          {(p) => <input {...p} type="number" inputMode="numeric" min="1" value={values.room} onChange={set("room")} className="w-full tnum" />}
        </Field>
      </fieldset>

      <fieldset className="grid grid-cols-1 gap-4 px-5 py-5 sm:grid-cols-2 sm:px-6">
        <legend className="sr-only">Leave schedule</legend>
        <p className="section-label sm:col-span-2">Leave schedule</p>
        <Field label="Leave date" required error={errors.leaveDate}>
          {(p) => <input {...p} type="date" min={todayIso()} value={values.leaveDate} onChange={set("leaveDate")} className="w-full" />}
        </Field>
        <Field label="Leave time" required error={errors.leaveTime}>
          {(p) => <input {...p} type="time" value={values.leaveTime} onChange={set("leaveTime")} className="w-full" />}
        </Field>
        <Field label="Return date" required error={errors.arrivalDate}>
          {(p) => (
            <input {...p} type="date" min={values.leaveDate || todayIso()} value={values.arrivalDate} onChange={set("arrivalDate")} className="w-full" />
          )}
        </Field>
        <Field label="Return time" required error={errors.arrivalTime}>
          {(p) => <input {...p} type="time" value={values.arrivalTime} onChange={set("arrivalTime")} className="w-full" />}
        </Field>

        <div
          className="flex items-center gap-3 rounded-[var(--radius-lg)] border border-[var(--theme-border)] bg-[var(--theme-card-muted)] px-4 py-3 sm:col-span-2"
          aria-live="polite"
        >
          <CalendarRange size={18} className="shrink-0 text-[var(--theme-text-faint)]" aria-hidden="true" />
          {values.leaveDate && values.arrivalDate && days != null && days >= 0 ? (
            <p className="tnum text-[13.5px] text-[var(--theme-text-primary)]">
              Away for <strong>{days} {days === 1 ? "day" : "days"}</strong>
              <span className="text-[var(--theme-text-secondary)]">
                {" "}
                · {formatDate(values.leaveDate, { weekday: true })}
                {values.leaveTime ? `, ${formatTime(values.leaveTime)}` : ""} <ArrowRight size={12} className="inline" aria-hidden="true" />{" "}
                {formatDate(values.arrivalDate, { weekday: true })}
                {values.arrivalTime ? `, ${formatTime(values.arrivalTime)}` : ""}
              </span>
            </p>
          ) : (
            <p className="text-[13px] text-[var(--theme-text-secondary)]">Choose your dates to see how long you will be away.</p>
          )}
        </div>
      </fieldset>

      <fieldset className="grid grid-cols-1 gap-4 px-5 py-5 sm:px-6">
        <legend className="sr-only">Reason</legend>
        <p className="section-label">Reason</p>
        <Field label="Reason for leave" required error={errors.reason}>
          {(p) => (
            <select {...p} value={values.reason} onChange={set("reason")} className="w-full">
              <option value="">Select a reason</option>
              {REASONS.map((r) => (
                <option key={r} value={r}>
                  {r}
                </option>
              ))}
              <option value={OTHER}>Other</option>
            </select>
          )}
        </Field>
        {values.reason === OTHER && (
          <Field label="Describe the reason" required error={errors.otherReason}>
            {(p) => <input {...p} type="text" maxLength={200} value={values.otherReason} onChange={set("otherReason")} className="w-full" />}
          </Field>
        )}
        <Field label="Additional remarks" optional hint="Anything the reviewers should know.">
          {(p) => <textarea {...p} rows={3} maxLength={500} value={values.additionalRemarks} onChange={set("additionalRemarks")} className="w-full resize-y" />}
        </Field>
      </fieldset>

      <div className="space-y-3 px-5 py-4 sm:px-6">
        {serverError && (
          <Notice tone="danger" title={editing ? "Not resubmitted" : "Not submitted"}>
            {serverError}
          </Notice>
        )}
        <div className="flex flex-col-reverse gap-2 sm:flex-row sm:items-center sm:justify-between">
          <p className="text-[12.5px] text-[var(--theme-text-faint)]">
            Reviewed by your deputy warden, then the warden, then the hostel office.
          </p>
          <div className="flex flex-col-reverse gap-2 sm:flex-row">
            {onCancel && (
              <Button variant="secondary" onClick={onCancel} disabled={submitting}>
                Cancel
              </Button>
            )}
            <Button type="submit" variant="primary" icon={Send} loading={submitting}>
              {editing ? "Resubmit request" : "Submit request"}
            </Button>
          </div>
        </div>
      </div>
    </form>
  );
}
