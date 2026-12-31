import { useState, useEffect, useRef, useCallback } from "react";
import { motion, AnimatePresence } from "framer-motion";
import { Bell, CheckCheck, Trash2, Info, AlertCircle, CheckCircle2, XCircle, Clock3 } from "lucide-react";
import apiClient from "./api/apiClient";
import { formatRelative } from "./lib/requests";

const ICONS = {
  EMERGENCY_REQUEST: { Icon: AlertCircle, tone: "danger" },
  NORMAL_REQUEST: { Icon: Info, tone: "info" },
  BATCH_REQUEST: { Icon: Info, tone: "info" },
  APPROVED: { Icon: CheckCircle2, tone: "success" },
  REJECTED: { Icon: XCircle, tone: "danger" },
  REMINDER: { Icon: Clock3, tone: "warning" },
  BATCH_REMINDER: { Icon: Clock3, tone: "warning" },
};

export default function NotificationBell() {
  const [notifications, setNotifications] = useState([]);
  const [unreadCount, setUnreadCount] = useState(0);
  const [isOpen, setIsOpen] = useState(false);
  const [clearing, setClearing] = useState("no"); // no | ask | busy | failed
  const rootRef = useRef(null);
  const buttonRef = useRef(null);

  const fetchNotifications = useCallback(async () => {
    try {
      const res = await apiClient.get("/api/notifications");
      setNotifications(res.data.notifications || []);
      setUnreadCount(res.data.unreadCount || 0);
    } catch {
      /* the bell simply stays as it was */
    }
  }, []);

  useEffect(() => {
    fetchNotifications();
    const intervalId = setInterval(() => {
      if (typeof document !== "undefined" && document.hidden) return;
      fetchNotifications();
    }, 30000);
    window.addEventListener("app-notification-refresh", fetchNotifications);
    return () => {
      clearInterval(intervalId);
      window.removeEventListener("app-notification-refresh", fetchNotifications);
    };
  }, [fetchNotifications]);

  useEffect(() => {
    if (!isOpen) return undefined;
    const onPointer = (e) => {
      if (rootRef.current && !rootRef.current.contains(e.target)) setIsOpen(false);
    };
    const onKey = (e) => {
      if (e.key === "Escape") {
        setIsOpen(false);
        buttonRef.current?.focus();
      }
    };
    document.addEventListener("mousedown", onPointer);
    document.addEventListener("touchstart", onPointer);
    document.addEventListener("keydown", onKey);
    return () => {
      document.removeEventListener("mousedown", onPointer);
      document.removeEventListener("touchstart", onPointer);
      document.removeEventListener("keydown", onKey);
    };
  }, [isOpen]);

  const markAsRead = async (id) => {
    try {
      await apiClient.patch(`/api/notifications/${id}/read`);
      setNotifications((prev) => prev.map((n) => (n.id === id ? { ...n, read: true } : n)));
      setUnreadCount((prev) => Math.max(0, prev - 1));
    } catch {
      /* keep unread */
    }
  };

  // Up to the newest one on screen: a notice that has just arrived is kept.
  const clearAll = async () => {
    setClearing("busy");
    try {
      const upTo = Math.max(...notifications.map((n) => n.id));
      await apiClient.delete("/api/notifications", { params: { upTo } });
      setNotifications([]);
      setUnreadCount(0);
      setClearing("no");
      fetchNotifications();
    } catch {
      setClearing("failed");
    }
  };

  const markAllAsRead = async () => {
    try {
      await apiClient.patch("/api/notifications/read-all");
      setNotifications((prev) => prev.map((n) => ({ ...n, read: true })));
      setUnreadCount(0);
    } catch {
      /* keep unread */
    }
  };

  return (
    <div ref={rootRef} className="relative">
      <button
        ref={buttonRef}
        type="button"
        onClick={() => { setIsOpen((o) => !o); setClearing("no"); }}
        aria-label={unreadCount > 0 ? `Notifications, ${unreadCount} unread` : "Notifications"}
        aria-expanded={isOpen}
        aria-haspopup="dialog"
        className="btn btn-ghost btn-icon relative"
      >
        <Bell size={18} aria-hidden="true" />
        {unreadCount > 0 && (
          <span className="tnum absolute right-1.5 top-1.5 flex h-4 min-w-4 items-center justify-center rounded-full bg-[var(--btn-danger-bg)] px-1 text-[10px] font-semibold leading-none text-white ring-2 ring-[var(--theme-card)]">
            {unreadCount > 99 ? "99+" : unreadCount}
          </span>
        )}
      </button>

      <AnimatePresence>
        {isOpen && (
          <motion.div
            role="dialog"
            aria-label="Notifications"
            initial={{ opacity: 0, y: -4 }}
            animate={{ opacity: 1, y: 0 }}
            exit={{ opacity: 0, y: -4 }}
            transition={{ duration: 0.14 }}
            className="fixed inset-x-3 top-[60px] z-[800] overflow-hidden rounded-[var(--radius-xl)] border border-[var(--theme-border)] bg-[var(--theme-card)] sm:absolute sm:inset-x-auto sm:right-0 sm:top-full sm:mt-2 sm:w-[380px]"
            style={{ boxShadow: "var(--shadow-popover)" }}
          >
            <div className="flex items-center justify-between border-b border-[var(--theme-border)] px-4 py-3">
              <p className="text-[13.5px] font-semibold text-[var(--theme-text-primary)]">Notifications</p>
              <span className="flex items-center gap-1">
                {unreadCount > 0 && (
                  <button type="button" onClick={markAllAsRead} className="link inline-flex min-h-8 items-center gap-1 px-1.5 text-[12.5px]">
                    <CheckCheck size={14} aria-hidden="true" /> Mark all read
                  </button>
                )}
                {notifications.length > 0 && (
                  <button type="button" onClick={() => setClearing("ask")} className="inline-flex min-h-8 items-center gap-1 px-1.5 text-[12.5px] font-medium text-[var(--color-danger)] hover:underline">
                    <Trash2 size={14} aria-hidden="true" /> Clear all
                  </button>
                )}
              </span>
            </div>
            {clearing !== "no" && (
              <div role="alert" className="flex flex-wrap items-center gap-2 border-b border-[var(--theme-border)] bg-[var(--color-danger-soft)] px-4 py-2.5">
                <p className="min-w-0 flex-1 text-[13px] text-[var(--theme-text-primary)]">
                  {clearing === "failed" ? "Could not clear. Check your connection." : "Remove all notifications?"}
                </p>
                <button type="button" className="btn btn-secondary btn-sm" disabled={clearing === "busy"} onClick={() => setClearing("no")}>Cancel</button>
                <button type="button" className="btn btn-danger btn-sm" disabled={clearing === "busy"} onClick={clearAll}>{clearing === "failed" ? "Try again" : "Clear all"}</button>
              </div>
            )}
            <div className="max-h-[max(260px,min(420px,70dvh))] overflow-y-auto">
              {notifications.length === 0 ? (
                <div className="flex flex-col items-center gap-2 px-6 py-10 text-center">
                  <Bell size={22} className="text-[var(--theme-text-faint)]" aria-hidden="true" />
                  <p className="text-[13px] text-[var(--theme-text-secondary)]">You are all caught up.</p>
                </div>
              ) : (
                <ul className="divide-y divide-[var(--theme-border)]">
                  {notifications.map((n) => {
                    const meta = ICONS[n.type] || { Icon: Bell, tone: "neutral" };
                    return (
                      <li key={n.id}>
                        <button
                          type="button"
                          onClick={() => !n.read && markAsRead(n.id)}
                          className={`flex w-full gap-3 px-4 py-3 text-left transition-colors hover:bg-[var(--theme-card-muted)] ${n.read ? "" : "bg-[var(--color-accent-soft)]/50"}`}
                        >
                          <meta.Icon size={16} className="mt-0.5 shrink-0" style={{ color: `var(--color-${meta.tone}, var(--theme-text-faint))` }} aria-hidden="true" />
                          <span className="min-w-0 flex-1">
                            <span className={`block whitespace-pre-line break-words text-[13px] leading-snug ${n.read ? "text-[var(--theme-text-secondary)]" : "font-medium text-[var(--theme-text-primary)]"}`}>
                              {n.message}
                            </span>
                            <span className="mt-1 block text-[12px] text-[var(--theme-text-faint)]">{formatRelative(n.createdAt)}</span>
                          </span>
                          {!n.read && <span className="mt-1.5 h-2 w-2 shrink-0 rounded-full bg-[var(--color-accent)]" aria-label="Unread" />}
                        </button>
                      </li>
                    );
                  })}
                </ul>
              )}
            </div>
          </motion.div>
        )}
      </AnimatePresence>
    </div>
  );
}
