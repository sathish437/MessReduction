import React from "react";
import { AlertTriangle, CheckCircle2, Trash2 } from "lucide-react";
import { Dialog } from "../ui/Dialog";
import { Button } from "../ui/kit";

/**
 * Confirmation for consequential actions. Same API as before; built on Dialog
 * so it gets focus trapping, Escape handling and the mobile sheet layout.
 */
export default function ConfirmModal({
  isOpen,
  title = "Confirm action",
  message = "Are you sure you want to proceed? This cannot be undone.",
  confirmText = "Delete",
  cancelText = "Cancel",
  confirmVariant = "danger", // 'danger' | 'warning' | 'primary'
  onConfirm,
  onClose,
  loading = false,
  children,
}) {
  const tone = confirmVariant === "danger" ? "danger" : confirmVariant === "warning" ? "warning" : "accent";
  const icon = confirmVariant === "danger" ? Trash2 : confirmVariant === "warning" ? AlertTriangle : CheckCircle2;

  return (
    <Dialog
      open={!!isOpen}
      onClose={loading ? () => {} : onClose}
      dismissible={!loading}
      size="sm"
      title={title}
      description={message}
      icon={icon}
      tone={tone}
      footer={
        <>
          <Button variant="secondary" onClick={onClose} disabled={loading}>
            {cancelText}
          </Button>
          <Button
            variant={confirmVariant === "danger" ? "danger" : "primary"}
            onClick={onConfirm}
            loading={loading}
            data-autofocus={confirmVariant === "danger" ? undefined : true}
          >
            {confirmText}
          </Button>
        </>
      }
    >
      {children}
    </Dialog>
  );
}
