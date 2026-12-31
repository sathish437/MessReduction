import { isValidElement, useEffect, useId, useRef } from "react";
import { createPortal } from "react-dom";
import { motion, AnimatePresence } from "framer-motion";
import { X } from "lucide-react";
import { useMediaQuery } from "./useMediaQuery";

const FOCUSABLE =
  'a[href], button:not([disabled]), textarea:not([disabled]), input:not([disabled]):not([type="hidden"]), select:not([disabled]), [tabindex]:not([tabindex="-1"])';

/** The open panels, newest last. Only the newest one answers the keyboard. */
const openPanels = [];
let pageOverflow = "";

/** Locks page scroll, traps Tab inside the panel, closes on Escape and restores focus. */
function useModalBehaviour(open, panelRef, onClose, dismissible) {
  const closeRef = useRef(onClose);
  useEffect(() => {
    closeRef.current = onClose;
  }, [onClose]);

  useEffect(() => {
    if (!open) return undefined;
    const previouslyFocused = document.activeElement;
    const me = {};
    if (openPanels.length === 0) {
      pageOverflow = document.body.style.overflow;
      document.body.style.overflow = "hidden";
    }
    openPanels.push(me);

    const focusFirst = () => {
      const panel = panelRef.current;
      if (!panel) return;
      const preferred = panel.querySelector("[data-autofocus]") || panel.querySelector(FOCUSABLE);
      (preferred || panel).focus({ preventScroll: true });
    };
    const raf = requestAnimationFrame(focusFirst);

    const onKey = (e) => {
      if (openPanels[openPanels.length - 1] !== me) return;
      if (e.key === "Escape" && dismissible) {
        e.stopImmediatePropagation();
        closeRef.current?.();
        return;
      }
      if (e.key !== "Tab" || !panelRef.current) return;
      const nodes = Array.from(panelRef.current.querySelectorAll(FOCUSABLE)).filter((n) => n.offsetParent !== null);
      if (nodes.length === 0) return;
      const first = nodes[0];
      const last = nodes[nodes.length - 1];
      if (e.shiftKey && document.activeElement === first) {
        e.preventDefault();
        last.focus();
      } else if (!e.shiftKey && document.activeElement === last) {
        e.preventDefault();
        first.focus();
      }
    };
    document.addEventListener("keydown", onKey, true);

    return () => {
      cancelAnimationFrame(raf);
      document.removeEventListener("keydown", onKey, true);
      openPanels.splice(openPanels.indexOf(me), 1);
      if (openPanels.length === 0) document.body.style.overflow = pageOverflow;
      if (previouslyFocused && typeof previouslyFocused.focus === "function") {
        previouslyFocused.focus({ preventScroll: true });
      }
    };
  }, [open, panelRef, dismissible]);
}

function DialogIcon({ icon: Icon }) {
  return isValidElement(Icon) ? Icon : <Icon size={18} />;
}

function Header({ title, description, icon, tone, onClose, dismissible, titleId, descId }) {
  return (
    <div className="flex items-start gap-3 px-5 pt-5 pb-1 sm:px-6">
      {icon && (
        <span
          className="flex h-9 w-9 shrink-0 items-center justify-center rounded-[var(--radius-md)] border"
          style={{
            background: `var(--color-${tone}-soft, var(--color-accent-soft))`,
            borderColor: `var(--color-${tone}-border, var(--color-accent-border))`,
            color: `var(--color-${tone}, var(--color-accent))`,
          }}
          aria-hidden="true"
        >
          <DialogIcon icon={icon} />
        </span>
      )}
      <div className="min-w-0 flex-1 pt-0.5">
        <h2 id={titleId} className="text-[15px] font-semibold leading-snug text-[var(--theme-text-primary)]">
          {title}
        </h2>
        {description && (
          <p id={descId} className="mt-1 text-[13px] leading-relaxed text-[var(--theme-text-secondary)]">
            {description}
          </p>
        )}
      </div>
      {dismissible && (
        <button
          type="button"
          onClick={onClose}
          className="btn btn-ghost btn-sm btn-icon -mr-2 -mt-1 shrink-0"
          aria-label="Close"
        >
          <X size={16} />
        </button>
      )}
    </div>
  );
}

/**
 * Centred dialog for decisions and short forms.
 * Its height is a share of the full-screen layer, not of dvh: inside the GCES Hostel app vh and
 * dvh can be 0, and the dialog would then be a thin line at the bottom of the screen.
 * tone: accent | danger | success | warning | info (drives the icon chip)
 */
export function Dialog({
  open,
  onClose,
  title,
  description,
  icon,
  tone = "accent",
  size = "md",
  dismissible = true,
  footer,
  children,
}) {
  const panelRef = useRef(null);
  const titleId = useId();
  const descId = useId();
  useModalBehaviour(open, panelRef, onClose, dismissible);
  const width = size === "sm" ? "max-w-[400px]" : size === "lg" ? "max-w-[640px]" : "max-w-[480px]";

  if (typeof document === "undefined") return null;
  return createPortal(
    <AnimatePresence>
      {open && (
        <div className="fixed inset-0 z-[1000] flex items-end justify-center p-0 sm:items-center sm:p-6">
          <motion.div
            className="absolute inset-0"
            style={{ background: "var(--theme-overlay)" }}
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            transition={{ duration: 0.16 }}
            onClick={dismissible ? onClose : undefined}
            aria-hidden="true"
          />
          <motion.div
            ref={panelRef}
            role="dialog"
            aria-modal="true"
            aria-labelledby={titleId}
            aria-describedby={description ? descId : undefined}
            tabIndex={-1}
            className={`relative z-10 flex max-h-[92%] w-full ${width} flex-col overflow-hidden rounded-t-[var(--radius-xl)] border border-[var(--theme-border)] bg-[var(--theme-card)] outline-none sm:rounded-[var(--radius-xl)]`}
            style={{ boxShadow: "var(--shadow-modal)" }}
            initial={{ opacity: 0, y: 16, scale: 0.985 }}
            animate={{ opacity: 1, y: 0, scale: 1 }}
            exit={{ opacity: 0, y: 10, scale: 0.99 }}
            transition={{ duration: 0.2, ease: [0.22, 1, 0.36, 1] }}
          >
            <Header
              title={title}
              description={description}
              icon={icon}
              tone={tone}
              onClose={onClose}
              dismissible={dismissible}
              titleId={titleId}
              descId={descId}
            />
            {children ? <div className="min-h-0 flex-1 overflow-y-auto px-5 pt-3 pb-5 sm:px-6">{children}</div> : <div className="pb-4" />}
            {footer && (
              <div className="flex flex-col-reverse gap-2 border-t border-[var(--theme-border)] bg-[var(--theme-card-muted)] px-5 py-3.5 pb-[max(0.875rem,env(safe-area-inset-bottom))] sm:flex-row sm:justify-end sm:px-6">
                {footer}
              </div>
            )}
          </motion.div>
        </div>
      )}
    </AnimatePresence>,
    document.body
  );
}

/**
 * Side panel on wide screens, full-height sheet on phones.
 * Used for request details so the queue stays visible behind it.
 */
export function Sheet({ open, onClose, title, subtitle, headerExtra, footer, width = 560, children, labelledBy }) {
  const panelRef = useRef(null);
  const titleId = useId();
  const isWide = useMediaQuery("(min-width: 768px)");
  useModalBehaviour(open, panelRef, onClose, true);

  if (typeof document === "undefined") return null;
  return createPortal(
    <AnimatePresence>
      {open && (
        <div className="fixed inset-0 z-[900] flex justify-end">
          <motion.div
            className="absolute inset-0"
            style={{ background: "var(--theme-overlay)" }}
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            transition={{ duration: 0.18 }}
            onClick={onClose}
            aria-hidden="true"
          />
          <motion.aside
            ref={panelRef}
            role="dialog"
            aria-modal="true"
            aria-labelledby={labelledBy || titleId}
            tabIndex={-1}
            className="relative z-10 flex h-full w-full flex-col border-l border-[var(--theme-border)] bg-[var(--theme-card)] outline-none"
            style={{ maxWidth: isWide ? width : "100%", boxShadow: "var(--shadow-modal)" }}
            initial={isWide ? { x: 40, opacity: 0 } : { y: 40, opacity: 0 }}
            animate={{ x: 0, y: 0, opacity: 1 }}
            exit={isWide ? { x: 40, opacity: 0 } : { y: 40, opacity: 0 }}
            transition={{ duration: 0.22, ease: [0.22, 1, 0.36, 1] }}
          >
            <div className="flex items-start gap-3 border-b border-[var(--theme-border)] px-5 py-4 sm:px-6">
              <div className="min-w-0 flex-1">
                <h2 id={titleId} className="truncate text-[15px] font-semibold text-[var(--theme-text-primary)]">
                  {title}
                </h2>
                {subtitle && <div className="mt-0.5 text-[13px] text-[var(--theme-text-secondary)]">{subtitle}</div>}
              </div>
              {headerExtra}
              <button type="button" onClick={onClose} className="btn btn-ghost btn-sm btn-icon -mr-2 shrink-0" aria-label="Close panel">
                <X size={17} />
              </button>
            </div>
            <div className="min-h-0 flex-1 overflow-y-auto overscroll-contain">{children}</div>
            {footer && (
              <div className="border-t border-[var(--theme-border)] bg-[var(--theme-card)] px-5 py-3.5 pb-[max(0.875rem,env(safe-area-inset-bottom))] sm:px-6">
                {footer}
              </div>
            )}
          </motion.aside>
        </div>
      )}
    </AnimatePresence>,
    document.body
  );
}
