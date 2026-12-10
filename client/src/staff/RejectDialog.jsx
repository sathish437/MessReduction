import { useState } from "react";
import { XCircle } from "lucide-react";
import { Dialog } from "../ui/Dialog";
import { Button, Field } from "../ui/kit";

const MAX = 500;

/** Collects the rejection reason the student will see. count > 1 means a bulk rejection. */
export default function RejectDialog({ open, onClose, onSubmit, count = 1, studentName, busy = false }) {
  const [reason, setReason] = useState("");
  const [touched, setTouched] = useState(false);

  const trimmed = reason.trim();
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
      ? "Every selected request is returned to its student with the same reason."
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
        <Field label="Reason for rejection" required error={error} hint={`${trimmed.length}/${MAX} characters`}>
          {(p) => (
            <textarea
              {...p}
              data-autofocus
              rows={4}
              maxLength={MAX}
              value={reason}
              onChange={(e) => setReason(e.target.value)}
              onBlur={() => setTouched(true)}
              placeholder="Explain what is wrong or what the student should change."
              className="w-full resize-y text-[13.5px]"
            />
          )}
        </Field>
      </form>
    </Dialog>
  );
}
