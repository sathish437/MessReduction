import { Check, X, Clock3 } from "lucide-react";
import { STAGES, isApproved, isRejected, rejectedStageOf, statusMeta, parseActor, formatDateTime } from "../lib/requests";

const ORDER = STAGES.map((s) => s.id);

/**
 * Builds the step list for a request.
 * tracking: server tracking payload (names and times) when available.
 */
function buildSteps(form, tracking) {
  const status = tracking?.currentStatus || form?.currentStatus;
  const rejected = isRejected(status);
  const approved = isApproved(status);
  const rejectedAt = rejected ? rejectedStageOf({ ...form, currentStatus: status, rejectedBy: tracking?.rejectedBy }) : null;
  const currentStage = approved ? "COMPLETED" : rejected ? rejectedAt : statusMeta(status).stage;
  const currentIdx = currentStage === "COMPLETED" ? ORDER.length : ORDER.indexOf(currentStage);

  const actorFor = {
    DEPUTY_WARDEN: { who: tracking?.deputyWardenName, at: tracking?.deputyApprovalTime },
    WARDEN: { who: tracking?.wardenName, at: tracking?.wardenApprovalTime },
    OFFICE: { who: tracking?.officeName, at: tracking?.officeApprovalTime },
  };

  return STAGES.map((stage, idx) => {
    let state = "upcoming";
    if (stage.id === "SUBMITTED") state = "done";
    else if (rejected && stage.id === rejectedAt) state = "rejected";
    else if (idx < currentIdx) state = "done";
    else if (idx === currentIdx && !rejected) state = "current";

    let detail = null;
    let time = null;
    if (stage.id === "SUBMITTED") {
      time = tracking?.submittedTime || form?.submittedAt;
      detail = form?.resubmissionCount > 0 ? `Resubmitted ${form.resubmissionCount === 1 ? "once" : `${form.resubmissionCount} times`}` : null;
    } else if (state === "done") {
      const a = actorFor[stage.id];
      const actor = parseActor(a?.who);
      detail = stage.id === "OFFICE" && tracking?.autoAccepted ? "Confirmed automatically" : actor ? `Approved by ${actor.name}` : "Approved";
      time = a?.at;
    } else if (state === "rejected") {
      const a = actorFor[stage.id];
      const actor = parseActor(a?.who);
      detail = actor ? `Rejected by ${actor.name}` : "Rejected";
      time = tracking?.rejectedTime || form?.rejectedAt;
    } else if (state === "current") {
      detail = "Awaiting review";
    }
    return { ...stage, state, detail, time };
  });
}

const DOT = {
  done: { bg: "var(--color-success-solid)", fg: "#fff", border: "var(--color-success-solid)", Icon: Check },
  rejected: { bg: "var(--btn-danger-bg)", fg: "#fff", border: "var(--btn-danger-bg)", Icon: X },
  current: { bg: "var(--theme-card)", fg: "var(--color-accent)", border: "var(--color-accent)", Icon: Clock3 },
  upcoming: { bg: "var(--theme-card)", fg: "var(--theme-text-faint)", border: "var(--theme-border-strong)", Icon: null },
};

/** Vertical approval path. compact hides timestamps (used in dense staff panels). */
export default function StatusTimeline({ form, tracking, compact = false }) {
  const steps = buildSteps(form, tracking);
  return (
    <ol className="relative" aria-label="Approval progress">
      {steps.map((step, i) => {
        const dot = DOT[step.state];
        const last = i === steps.length - 1;
        const nextDone = !last && (steps[i + 1].state === "done" || steps[i + 1].state === "rejected" || steps[i + 1].state === "current");
        return (
          <li key={step.id} className={`relative flex gap-3 ${last ? "" : compact ? "pb-4" : "pb-5"}`}>
            {!last && (
              <span
                className="absolute left-[11px] top-6 bottom-0 w-px"
                style={{ background: step.state === "done" && nextDone ? "var(--color-success-border)" : "var(--theme-border)" }}
                aria-hidden="true"
              />
            )}
            <span
              className="relative z-[1] mt-0.5 flex h-[23px] w-[23px] shrink-0 items-center justify-center rounded-full border-[1.5px]"
              style={{ background: dot.bg, color: dot.fg, borderColor: dot.border }}
              aria-hidden="true"
            >
              {dot.Icon ? <dot.Icon size={12} strokeWidth={2.6} /> : <span className="h-1.5 w-1.5 rounded-full bg-[var(--theme-border-strong)]" />}
            </span>
            <div className="min-w-0 flex-1">
              <p
                className="text-[13.5px] font-medium leading-6"
                style={{
                  color:
                    step.state === "rejected"
                      ? "var(--color-danger)"
                      : step.state === "upcoming"
                        ? "var(--theme-text-faint)"
                        : "var(--theme-text-primary)",
                }}
              >
                {step.label}
                <span className="sr-only">
                  {step.state === "done" ? " — complete" : step.state === "current" ? " — in progress" : step.state === "rejected" ? " — rejected" : " — not started"}
                </span>
              </p>
              {(step.detail || (!compact && step.time)) && (
                <p className="text-[12.5px] leading-snug text-[var(--theme-text-secondary)]">
                  {step.detail}
                  {step.detail && !compact && step.time ? " · " : ""}
                  {!compact && step.time ? <span className="tnum">{formatDateTime(step.time)}</span> : null}
                </p>
              )}
            </div>
          </li>
        );
      })}
      {isApproved(tracking?.currentStatus || form?.currentStatus) && (
        <li className="mt-4 flex items-center gap-2 rounded-[var(--radius-md)] border border-[var(--color-success-border)] bg-[var(--color-success-soft)] px-3 py-2 text-[13px] font-medium text-[var(--color-success)]">
          <Check size={15} aria-hidden="true" /> Mess reduction approved
        </li>
      )}
    </ol>
  );
}
