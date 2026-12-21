import { useState } from "react";
import ApprovalEditor from "./ApprovalEditor";
import { ArrowRight, Check, ChevronLeft, ChevronRight, X } from "lucide-react";
import { Sheet } from "../ui/Dialog";
import { Button, KeyValue, StatusPill, Notice } from "../ui/kit";
import StatusTimeline from "../ui/StatusTimeline";
import OfficeVerification from "./OfficeVerification";
import { daysBetween, formatDate, formatDateTime, formatTime, genderLabel, yearLabel, isPending } from "../lib/requests";

function Section({ title, children }) {
  return (
    <section className="border-b border-[var(--theme-border)] px-5 py-5 last:border-b-0 sm:px-6">
      <h3 className="section-label mb-3">{title}</h3>
      {children}
    </section>
  );
}

function DatePoint({ label, date, time }) {
  return (
    <div className="min-w-0 flex-1">
      <p className="text-[12px] font-medium text-[var(--theme-text-faint)]">{label}</p>
      <p className="mt-0.5 text-[15px] font-semibold text-[var(--theme-text-primary)]">{formatDate(date, { weekday: true })}</p>
      {time && <p className="tnum text-[12.5px] text-[var(--theme-text-secondary)]">{formatTime(time)}</p>}
    </div>
  );
}

/**
 * Full request details with the decision for the current role.
 * position: { index, total } within the filtered queue, for previous/next navigation.
 */
export default function RequestSheet({ request, role, open, onClose, onApprove, onReject, busy, position, onStep, onUpdated }) {
  const [editing, setEditing] = useState(false);
  const r = request;
  const days = r ? daysBetween(r.leaveDate, r.arrivalDate) : null;
  const actionable = r && isPending(r.currentStatus) && r.currentStatus === role.pendingStatus;
  // The hostel office approves only after recording the student's in-person verification.
  const needsVerification = actionable && role.key === "office";
  const blocked = needsVerification && !r.officeVerified;

  return (
    <Sheet
      open={open && !!r}
      onClose={onClose}
      title={r?.name || "Request"}
      subtitle={
        r ? (
          <span className="tnum">
            {r.registerNo || "No register number"} · {r.department || "—"} · {yearLabel(r.yearNum)}
                      {r.autoApprovedBy?.length > 0 && <span className="block text-xs font-semibold text-emerald-700 dark:text-emerald-400">Auto-approved by {r.autoApprovedBy.join(" and ")}</span>}
          </span>
        ) : null
      }
      headerExtra={
        position && position.total > 1 ? (
          <div className="hidden items-center gap-1 sm:flex">
            <Button size="sm" variant="ghost" icon={ChevronLeft} aria-label="Previous request" disabled={position.index <= 0} onClick={() => onStep(-1)} />
            <span className="tnum text-[12px] text-[var(--theme-text-faint)]">
              {position.index + 1}/{position.total}
            </span>
            <Button size="sm" variant="ghost" icon={ChevronRight} aria-label="Next request" disabled={position.index >= position.total - 1} onClick={() => onStep(1)} />
          </div>
        ) : null
      }
      footer={
        r && actionable && !editing ? (
          <div className="flex flex-col gap-2">
            <p className={`text-[12.5px] text-[var(--theme-text-faint)] ${blocked ? "" : "hidden sm:block"}`}>
              {blocked ? "Record the in-person verification above before confirming." : role.approveHint}
            </p>
            <div className="flex flex-wrap gap-2">
              <Button onClick={() => setEditing(true)} disabled={busy || blocked}>Edit &amp; approve</Button>
              <Button variant="danger-outline" icon={X} onClick={onReject} disabled={busy} className="flex-1 sm:flex-none">
                Reject
              </Button>
              <Button variant="primary" icon={role.nextStage ? ArrowRight : Check} onClick={() => onApprove()} loading={busy} disabled={blocked} className="flex-1">
                {role.approveLabel}
              </Button>
            </div>
          </div>
        ) : null
      }
    >
      {editing && actionable && !blocked && <ApprovalEditor request={r} busy={busy} office={needsVerification} onApprove={onApprove} cancel={() => setEditing(false)} />}
      {r && !editing && (
        <>
          {r.dateChanges?.length > 0 && <Section title="Date corrections">
            {r.dateChanges.map((change, i) => <p className="mb-2 text-sm break-words whitespace-pre-line" key={i}>{change}</p>)}
          </Section>}
          <div className="flex flex-wrap items-center gap-2 px-5 pt-4 sm:px-6">
            <StatusPill status={r.currentStatus} />
            {r.resubmissionCount > 0 && (
              <span className="badge badge-neutral">Resubmitted {r.resubmissionCount === 1 ? "once" : `${r.resubmissionCount} times`}</span>
            )}
            {r.submittedAt && <span className="text-[12.5px] text-[var(--theme-text-faint)]">Submitted {formatDateTime(r.submittedAt)}</span>}
          </div>

          {needsVerification && (
            <Section title="In-person verification">
              <OfficeVerification request={r} onSaved={onUpdated} />
            </Section>
          )}
          {!needsVerification && r.verifiedBy && (
            <Section title="In-person verification">
              <p className="text-[13.5px] text-[var(--theme-text-secondary)]">
                Verified by {r.verifiedBy}{r.receiptNumber ? `, receipt ${r.receiptNumber}` : ""}{r.verificationNote ? `. ${r.verificationNote}` : ""}
              </p>
            </Section>
          )}

          <Section title="Leave period">
            <div className="flex items-stretch gap-3 rounded-[var(--radius-lg)] border border-[var(--theme-border)] bg-[var(--theme-card-muted)] p-4">
              <DatePoint label="Leaves hostel" date={r.leaveDate} time={r.leaveTime} />
              <div className="flex flex-col items-center justify-center px-1 text-[var(--theme-text-faint)]">
                <ArrowRight size={16} aria-hidden="true" />
                {days != null && <span className="tnum mt-1 whitespace-nowrap text-[12px] font-medium text-[var(--theme-text-secondary)]">{days} {days === 1 ? "day" : "days"}</span>}
              </div>
              <DatePoint label="Returns" date={r.arrivalDate} time={r.arrivalTime} />
            </div>
            {(r.totalHolidays != null || r.monthWiseHolidays) && (
              <KeyValue
                className="mt-4"
                items={[
                  r.totalHolidays != null && { label: "Reduction days counted", value: r.totalHolidays, mono: true },
                  r.monthWiseHolidays && { label: "By month", value: r.monthWiseHolidays },
                ]}
              />
            )}
          </Section>

          <Section title="Reason">
            <p className="whitespace-pre-wrap break-words text-[14px] leading-relaxed text-[var(--theme-text-primary)]">{r.reason || "No reason given."}</p>
            {r.additionalRemarks && (
              <div className="mt-3">
                <p className="text-[12px] font-medium text-[var(--theme-text-faint)]">Additional remarks</p>
                <p className="mt-0.5 whitespace-pre-wrap break-words text-[13.5px] leading-relaxed text-[var(--theme-text-secondary)]">{r.additionalRemarks}</p>
              </div>
            )}
          </Section>

          <Section title="Student">
            <KeyValue
              items={[
                { label: "Register number", value: r.registerNo, mono: true },
                { label: "Roll number", value: r.rollNo, mono: true },
                { label: "Department", value: r.department },
                { label: "Year", value: yearLabel(r.yearNum) },
                { label: "Gender", value: genderLabel(r.gender) },
                { label: "Room", value: r.roomNo, mono: true },
                {
                  label: "Phone",
                  value: r.phone ? (
                    <a className="link tnum" href={`tel:${r.phone}`}>
                      {r.phone}
                    </a>
                  ) : null,
                },
              ]}
            />
          </Section>

          <Section title="Approval path">
            <StatusTimeline form={r} compact />
            {r.rejectReason && (
              <Notice tone="danger" title="Earlier rejection" className="mt-4">
                {r.rejectReason}
              </Notice>
            )}
          </Section>
        </>
      )}
    </Sheet>
  );
}
