import React, { useEffect, useRef, useState } from "react";
import { motion, AnimatePresence } from "framer-motion";
import { ChevronRight, LogOut, Moon, Sun, ChevronsUpDown } from "lucide-react";
import { useTheme } from "../context/ThemeContext";
import NotificationBell from "../NotificationBell";
import { Avatar } from "../ui/kit";
import { useMediaQuery } from "../ui/useMediaQuery";
import logo from "../assets/1000088399.png";

/**
 * Application shell shared by the student and staff workspaces.
 *
 * Desktop (>= 1024px): fixed sidebar with navigation and the signed-in person,
 * slim sticky top bar with the page title.
 * Smaller screens: compact top bar and a bottom tab bar built from navItems.
 */
export default function AppLayout({
  roleTag = "Hostel portal",
  pageTitle = "Dashboard",
  breadcrumbs = [],
  navItems = [],
  activeNav,
  onNavChange,
  userInfo = null,
  onLogout,
  quickAction = null,
  headerExtras = null,
  onMobileDrawerChange = null,
  children,
}) {
  const isDesktop = useMediaQuery("(min-width: 1024px)");

  // Kept for API compatibility: the shell no longer has a drawer.
  useEffect(() => {
    if (onMobileDrawerChange) onMobileDrawerChange(false);
  }, [onMobileDrawerChange]);

  const select = (item) => {
    if (item.onClick) item.onClick();
    else if (onNavChange) onNavChange(item.key);
  };

  const displayName = userInfo?.name || userInfo?.userName || "Signed in";
  const displayRole = userInfo?.role || roleTag;

  return (
    <div className="flex min-h-[100dvh] w-full items-stretch bg-[var(--theme-bg)] text-[var(--theme-text-primary)]">
      <a
        href="#main"
        className="sr-only focus:not-sr-only focus:fixed focus:left-3 focus:top-3 focus:z-[1000] focus:rounded-md focus:bg-[var(--theme-card)] focus:px-3 focus:py-2 focus:text-sm focus:shadow"
      >
        Skip to content
      </a>

      {isDesktop && (
        // The column runs the full page height; the panel inside stays pinned to the viewport.
        <div className="relative z-40 w-[248px] shrink-0 border-r border-[var(--sidebar-border)] bg-[var(--sidebar-bg)]">
        <aside className="sticky top-0 flex h-[100dvh] w-full flex-col">
          <div className="flex h-16 shrink-0 items-center gap-3 px-5">
            <span className="flex h-9 w-9 items-center justify-center rounded-[var(--radius-md)] border border-[var(--theme-border)] bg-[var(--theme-card)]">
              <img src={logo} alt="" className="h-6 w-6 object-contain" />
            </span>
            <span className="min-w-0 leading-tight">
              <span className="block truncate text-[14px] font-semibold tracking-[-0.01em] text-[var(--theme-text-primary)]">
                Mess Reduction
              </span>
              <span className="block truncate text-[11.5px] text-[var(--theme-text-faint)]">{roleTag}</span>
            </span>
          </div>

          <nav aria-label="Primary" className="flex-1 overflow-y-auto px-3 pb-4 pt-2">
            <ul className="space-y-0.5">
              {navItems.map((item) => {
                const Icon = item.icon;
                const active = activeNav === item.key;
                return (
                  <li key={item.key}>
                    <button
                      type="button"
                      onClick={() => select(item)}
                      aria-current={active ? "page" : undefined}
                      className={`group relative flex h-9 w-full items-center gap-2.5 rounded-[var(--radius-md)] px-2.5 text-left text-[13.5px] transition-colors ${
                        active
                          ? "bg-[var(--sidebar-active)] font-semibold text-[var(--sidebar-text-active)]"
                          : "font-medium text-[var(--sidebar-text)] hover:bg-[var(--sidebar-hover)] hover:text-[var(--theme-text-primary)]"
                      }`}
                    >
                      {Icon && <Icon size={17} aria-hidden="true" className="shrink-0" />}
                      <span className="flex-1 truncate">{item.label}</span>
                      {item.badge != null && item.badge !== "" && item.badge !== 0 && (
                        <span
                          className={`tnum rounded-full px-1.5 py-px text-[11.5px] font-semibold ${
                            active
                              ? "bg-[var(--theme-card)] text-[var(--sidebar-text-active)]"
                              : "bg-[var(--theme-card-muted)] text-[var(--theme-text-secondary)]"
                          }`}
                        >
                          {item.badge}
                        </span>
                      )}
                    </button>
                  </li>
                );
              })}
            </ul>
          </nav>

          <div className="shrink-0 border-t border-[var(--sidebar-border)] p-3">
            <AccountMenu name={displayName} role={displayRole} onLogout={onLogout} placement="up" />
          </div>
        </aside>
        </div>
      )}

      <div className="flex min-h-[100dvh] min-w-0 flex-1 flex-col">
        <header
          className="sticky top-0 z-30 border-b border-[var(--theme-border)] bg-[var(--theme-card)]/92 backdrop-blur supports-[backdrop-filter]:bg-[var(--theme-card)]/80"
          style={{ paddingTop: "env(safe-area-inset-top)" }}
        >
          <div className="mx-auto flex h-14 w-full max-w-[1440px] items-center gap-3 px-4 sm:px-6 lg:h-16 lg:px-8">
            {!isDesktop && (
              <span className="flex h-8 w-8 shrink-0 items-center justify-center rounded-[var(--radius-md)] border border-[var(--theme-border)] bg-[var(--theme-card)]">
                <img src={logo} alt="" className="h-5 w-5 object-contain" />
              </span>
            )}
            <div className="min-w-0 flex-1">
              {isDesktop && breadcrumbs?.length > 1 && (
                <nav aria-label="Breadcrumb" className="mb-0.5 flex items-center gap-1 text-[12px] text-[var(--theme-text-faint)]">
                  {breadcrumbs.slice(0, -1).map((crumb, idx) => (
                    <React.Fragment key={idx}>
                      {idx > 0 && <ChevronRight size={12} aria-hidden="true" className="opacity-60" />}
                      <span>{crumb}</span>
                    </React.Fragment>
                  ))}
                </nav>
              )}
              <h1 className="truncate text-[15px] font-semibold tracking-[-0.01em] text-[var(--theme-text-primary)] lg:text-[16px]">
                {pageTitle}
              </h1>
            </div>
            <div className="flex shrink-0 items-center gap-1 sm:gap-2">
              {quickAction && <div className="hidden sm:block">{quickAction}</div>}
              {headerExtras}
              <NotificationBell />
              {!isDesktop && <AccountMenu name={displayName} role={displayRole} onLogout={onLogout} compact />}
            </div>
          </div>
        </header>

        <main
          id="main"
          tabIndex={-1}
          className={`mx-auto w-full max-w-[1440px] flex-1 px-4 py-5 outline-none sm:px-6 sm:py-6 lg:px-8 lg:py-8 ${
            !isDesktop && navItems.length > 1 ? "pb-[calc(84px+env(safe-area-inset-bottom))]" : ""
          }`}
        >
          {children}
        </main>
      </div>

      {!isDesktop && navItems.length > 1 && (
        <nav
          aria-label="Primary"
          className="fixed inset-x-0 bottom-0 z-40 border-t border-[var(--theme-border)] bg-[var(--theme-card)]/95 backdrop-blur"
          style={{ paddingBottom: "env(safe-area-inset-bottom)" }}
        >
          <ul className="mx-auto flex max-w-[560px]">
            {navItems.slice(0, 5).map((item) => {
              const Icon = item.icon;
              const active = activeNav === item.key;
              return (
                <li key={item.key} className="flex-1">
                  <button
                    type="button"
                    onClick={() => select(item)}
                    aria-current={active ? "page" : undefined}
                    className={`relative flex h-[60px] w-full flex-col items-center justify-center gap-1 text-[11px] font-medium transition-colors ${
                      active ? "text-[var(--color-accent)]" : "text-[var(--theme-text-faint)] hover:text-[var(--theme-text-primary)]"
                    }`}
                  >
                    {active && <span className="absolute inset-x-6 top-0 h-[2px] rounded-b-full bg-[var(--color-accent)]" aria-hidden="true" />}
                    <span className="relative">
                      {Icon && <Icon size={20} aria-hidden="true" />}
                      {item.badge != null && item.badge !== "" && item.badge !== 0 && (
                        <span className="tnum absolute -right-2.5 -top-1.5 min-w-4 rounded-full bg-[var(--color-accent)] px-1 text-center text-[10px] font-semibold leading-4 text-white">
                          {item.badge}
                        </span>
                      )}
                    </span>
                    <span className="max-w-full truncate px-1">{item.mobileLabel || item.label}</span>
                  </button>
                </li>
              );
            })}
          </ul>
        </nav>
      )}
    </div>
  );
}

function AccountMenu({ name, role, onLogout, placement = "down", compact = false }) {
  const { isDark, toggleTheme } = useTheme();
  const [open, setOpen] = useState(false);
  const rootRef = useRef(null);
  const triggerRef = useRef(null);

  useEffect(() => {
    if (!open) return undefined;
    const onPointer = (e) => {
      if (rootRef.current && !rootRef.current.contains(e.target)) setOpen(false);
    };
    const onKey = (e) => {
      if (e.key === "Escape") {
        setOpen(false);
        triggerRef.current?.focus();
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
  }, [open]);

  const itemClass =
    "flex h-9 w-full items-center gap-2.5 rounded-[var(--radius-sm)] px-2.5 text-left text-[13px] font-medium text-[var(--theme-text-secondary)] hover:bg-[var(--theme-card-muted)] hover:text-[var(--theme-text-primary)]";

  return (
    <div ref={rootRef} className="relative">
      <button
        ref={triggerRef}
        type="button"
        onClick={() => setOpen((o) => !o)}
        aria-haspopup="menu"
        aria-expanded={open}
        aria-label={`Account: ${name}`}
        className={
          compact
            ? "flex h-9 w-9 items-center justify-center rounded-full"
            : "flex w-full items-center gap-2.5 rounded-[var(--radius-md)] p-2 text-left transition-colors hover:bg-[var(--sidebar-hover)]"
        }
      >
        <Avatar name={name} size={compact ? 30 : 32} />
        {!compact && (
          <>
            <span className="min-w-0 flex-1 leading-tight">
              <span className="block truncate text-[13px] font-semibold text-[var(--theme-text-primary)]">{name}</span>
              <span className="block truncate text-[12px] text-[var(--theme-text-faint)]">{role}</span>
            </span>
            <ChevronsUpDown size={15} aria-hidden="true" className="shrink-0 text-[var(--theme-text-faint)]" />
          </>
        )}
      </button>

      <AnimatePresence>
        {open && (
          <motion.div
            role="menu"
            initial={{ opacity: 0, y: placement === "up" ? 4 : -4 }}
            animate={{ opacity: 1, y: 0 }}
            exit={{ opacity: 0, y: placement === "up" ? 4 : -4 }}
            transition={{ duration: 0.12 }}
            className={`absolute z-[820] w-[240px] rounded-[var(--radius-lg)] border border-[var(--theme-border)] bg-[var(--theme-card)] p-1.5 ${
              placement === "up" ? "bottom-full left-0 mb-2" : "right-0 top-full mt-2"
            }`}
            style={{ boxShadow: "var(--shadow-popover)" }}
          >
            <div className="border-b border-[var(--theme-border)] px-2.5 pb-2.5 pt-1.5">
              <p className="truncate text-[13px] font-semibold text-[var(--theme-text-primary)]">{name}</p>
              <p className="truncate text-[12px] text-[var(--theme-text-faint)]">{role}</p>
            </div>
            <div className="pt-1.5">
              <button
                type="button"
                role="menuitem"
                className={itemClass}
                onClick={() => {
                  toggleTheme();
                }}
              >
                {isDark ? <Sun size={16} aria-hidden="true" /> : <Moon size={16} aria-hidden="true" />}
                {isDark ? "Light appearance" : "Dark appearance"}
              </button>
              {onLogout && (
                <button
                  type="button"
                  role="menuitem"
                  className={`${itemClass} hover:!text-[var(--color-danger)]`}
                  onClick={() => {
                    setOpen(false);
                    onLogout();
                  }}
                >
                  <LogOut size={16} aria-hidden="true" />
                  Sign out
                </button>
              )}
            </div>
          </motion.div>
        )}
      </AnimatePresence>
    </div>
  );
}
