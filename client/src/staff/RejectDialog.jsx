import { useState } from "react";
import { XCircle } from "lucide-react";
import { Dialog } from "../ui/Dialog";
import { Button, Field, Notice } from "../ui/kit";

// The server has the same limit (ReductionFormService.REJECT_REASON_MAX).
const MAX = 500;
const SHOWN = 6;

/** Collects the rejection reason the student will see. count > 1 means a bulk rejection. */
export default function RejectDialog({ open, onClose, onSubmit, count = 1, studentName, names = [], busy = false }) {
  const [reason, setReason] = useState("");
  const [touched, setTouched] = useState(false);

  const trimmed = reason.trim();
  const left = MAX - reason.length;
  const error = touched && !trimmed ? "Enter a reason. The student sees it with the decision." : null;

  const submit = (e) => {
    e?.preventDefault();
    setTouched(true);
    if (!trimmed || busy) return;
    onSubmit(trimmed);
  };

  const title = count > 1 ? `Reject ${count} requests` : "Reject request";
  const description =
    count > 1
      ? "Write one reason. It is sent to every student you selected."
      : `${studentName ? `${studentName}'s request` : "The request"} is returned to the student, who can correct it and resubmit.`;

  return (
    <Dialog
      open={open}
      onClose={busy ? () => {} : onClose}
      dismissible={!busy}
      title={title}
      description={description}
      icon={XCircle}
      tone="danger"
      footer={
        <>
          <Button variant="secondary" onClick={onClose} disabled={busy}>
            Cancel
          </Button>
          <Button variant="danger" onClick={submit} loading={busy}>
            {count > 1 ? `Reject ${count} requests` : "Reject request"}
          </Button>
        </>
      }
    >
      <form onSubmit={submit}>
        {count > 1 && (
          <Notice tone="warning" title={`All ${count} students get this same reason`} className="mb-4">
            <span className="break-words">
              {names.slice(0, SHOWN).join(", ")}
              {names.length > SHOWN && ` and ${names.length - SHOWN} more`}. To give a student a different reason, cancel and reject that request alone.
            </span>
          </Notice>
        )}
        <Field label="Reason for rejection" required error={error} hint="The student gets the full reason.">
          {(p) => (
            <>
            <textarea
              {...p}
              aria-describedby={[p["aria-describedby"], "reject-letters"].filter(Boolean).join(" ")}
              data-autofocus
              rows={4}
              maxLength={MAX}
              value={reason}
              onChange={(e) => setReason(e.target.value)}
              onBlur={() => setTouched(true)}
              placeholder="Explain what is wrong or what the student should change."
              className="w-full resize-y text-[13.5px]"
            />
            <p id="reject-letters" className={`tnum mt-1 text-[12.5px] ${left <= 50 ? "font-medium text-[var(--color-danger)]" : "text-[var(--theme-text-secondary)]"}`}>
              {left === 0 ? `You have used all ${MAX} letters.` : `You can write up to ${MAX} letters. ${left} left.`}
            </p>
            </>
          )}
        </Field>
      </form>
    </Dialog>
  );
}
