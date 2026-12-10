import { forwardRef, useId } from "react";
import { Search, X, ChevronLeft, ChevronRight } from "lucide-react";
import { statusMeta, initialsOf } from "../lib/requests";

export function Spinner({ size = 14, className = "" }) {
  return (
    <span
      role="status"
      aria-label="Loading"
      className={`inline-block shrink-0 animate-spin rounded-full border-2 border-current border-r-transparent ${className}`}
      style={{ width: size, height: size }}
    />
  );
}

/** Button with a built-in busy state. variant: primary | secondary | ghost | danger | danger-outline | success */
export const Button = forwardRef(function Button(
  { variant = "secondary", size, icon: Icon, iconRight: IconRight, loading = false, children, className = "", disabled, type = "button", ...rest },
  ref
) {
  const sizeClass = size === "sm" ? "btn-sm" : size === "lg" ? "btn-lg" : "";
  const iconOnly = !children && (Icon || IconRight);
  const iconSize = size === "sm" ? 14 : 16;
  return (
    <button
      ref={ref}
      type={type}
      disabled={disabled || loading}
      aria-busy={loading || undefined}
      className={`btn btn-${variant} ${sizeClass} ${iconOnly ? "btn-icon" : ""} ${className}`}
      {...rest}
    >
      {loading ? <Spinner size={iconSize - 2} /> : Icon ? <Icon size={iconSize} aria-hidden="true" /> : null}
      {children}
      {IconRight && !loading && <IconRight size={iconSize} aria-hidden="true" />}
    </button>
  );
});

export function Badge({ tone = "neutral", plain = false, children, className = "", ...rest }) {
  return (
    <span className={`badge badge-${tone} ${plain ? "badge-plain" : ""} ${className}`} {...rest}>
      {children}
    </span>
  );
}

/** Status pill for a request status enum (PendingWarden, Approved, ...). */
export function StatusPill({ status, short = false, className = "" }) {
  const meta = statusMeta(status);
  return (
    <Badge tone={meta.tone} className={className}>
      {short ? meta.short : meta.label}
    </Badge>
  );
}

export function Skeleton({ className = "", style }) {
  return <div className={`skeleton ${className}`} style={style} aria-hidden="true" />;
}

export function EmptyState({ icon: Icon, title, children, action, compact = false }) {
  return (
    <div className={`empty-state ${compact ? "!py-8" : ""}`}>
      {Icon && (
        <div className="empty-state-icon">
          <Icon size={20} aria-hidden="true" />
        </div>
      )}
      <p className="text-[14px] font-semibold text-[var(--theme-text-primary)]">{title}</p>
      {children && <div className="max-w-sm text-[13px] leading-relaxed text-[var(--theme-text-secondary)]">{children}</div>}
      {action && <div className="mt-3">{action}</div>}
    </div>
  );
}

export function PageHeader({ title, description, actions, eyebrow, className = "" }) {
  return (
    <div className={`flex flex-col gap-3 sm:flex-row sm:items-end sm:justify-between ${className}`}>
      <div className="min-w-0">
        {eyebrow && <p className="eyebrow mb-1.5">{eyebrow}</p>}
        <h1 className="page-title">{title}</h1>
        {description && <p className="page-subtitle max-w-2xl">{description}</p>}
      </div>
      {actions && <div className="flex shrink-0 flex-wrap items-center gap-2">{actions}</div>}
    </div>
  );
}

export function Card({ title, description, actions, children, className = "", bodyClassName = "", as: Tag = "section" }) {
  return (
    <Tag className={`panel ${className}`}>
      {(title || actions) && (
        <div className="panel-header">
          <div className="min-w-0">
            {title && <h2 className="panel-title">{title}</h2>}
            {description && <p className="panel-subtitle">{description}</p>}
          </div>
          {actions && <div className="flex shrink-0 items-center gap-2">{actions}</div>}
        </div>
      )}
      <div className={bodyClassName}>{children}</div>
    </Tag>
  );
}

/** A number with a label. tone tints only the small indicator, never the whole tile. */
export function StatTile({ label, value, hint, tone, icon: Icon, onClick, active = false, loading = false }) {
  const Tag = onClick ? "button" : "div";
  return (
    <Tag
      type={onClick ? "button" : undefined}
      onClick={onClick}
      className={`stat-card flex w-full flex-col items-start gap-2 text-left transition-colors ${
        onClick ? "cursor-pointer hover:border-[var(--theme-border-strong)] focus-visible:outline-none focus-visible:shadow-[var(--focus-ring)]" : ""
      } ${active ? "!border-[var(--color-accent-border)] !bg-[var(--color-accent-soft)]" : ""}`}
    >
      <div className="flex w-full items-center gap-2">
        {tone && <span className="h-2 w-2 shrink-0 rounded-full" style={{ background: `var(--color-${tone}-dot, var(--color-accent))` }} aria-hidden="true" />}
        <span className="text-[13px] font-medium text-[var(--theme-text-secondary)]">{label}</span>
        {Icon && <Icon size={15} className="ml-auto text-[var(--theme-text-faint)]" aria-hidden="true" />}
      </div>
      {loading ? (
        <Skeleton className="h-7 w-14" />
      ) : (
        <span className="tnum text-[26px] font-semibold leading-none tracking-tight text-[var(--theme-text-primary)]">{value}</span>
      )}
      {hint && <span className="text-[12px] leading-snug text-[var(--theme-text-faint)]">{hint}</span>}
    </Tag>
  );
}

/** Definition list of label/value pairs, laid out in a responsive grid. */
export function KeyValue({ items, columns = 2, className = "" }) {
  const cols = columns === 3 ? "sm:grid-cols-3" : columns === 1 ? "" : "sm:grid-cols-2";
  return (
    <dl className={`grid grid-cols-1 gap-x-6 gap-y-3.5 ${cols} ${className}`}>
      {items
        .filter(Boolean)
        .map((item) => (
          <div key={item.label} className={`min-w-0 ${item.span ? "sm:col-span-full" : ""}`}>
            <dt className="text-[12px] font-medium text-[var(--theme-text-faint)]">{item.label}</dt>
            <dd className={`mt-0.5 break-words text-[14px] text-[var(--theme-text-primary)] ${item.mono ? "tnum" : ""}`}>
              {item.value === null || item.value === undefined || item.value === "" ? "—" : item.value}
            </dd>
          </div>
        ))}
    </dl>
  );
}

export function Avatar({ name, size = 32, className = "" }) {
  return (
    <span
      className={`inline-flex shrink-0 items-center justify-center rounded-full border border-[var(--color-accent-border)] bg-[var(--color-accent-soft)] font-semibold text-[var(--color-accent)] ${className}`}
      style={{ width: size, height: size, fontSize: Math.max(10, Math.round(size * 0.36)) }}
      aria-hidden="true"
    >
      {initialsOf(name)}
    </span>
  );
}

/** Label + control + hint/error, wired for screen readers. Render-prop receives the control id. */
export function Field({ label, hint, error, required, children, className = "", optional = false }) {
  const id = useId();
  const hintId = `${id}-hint`;
  const errorId = `${id}-error`;
  const describedBy = [hint ? hintId : null, error ? errorId : null].filter(Boolean).join(" ") || undefined;
  return (
    <div className={`min-w-0 ${className}`}>
      {label && (
        <label htmlFor={id} className="field-label">
          {label}
          {required && <span className="ml-0.5 text-[var(--color-danger)]" aria-hidden="true">*</span>}
          {optional && <span className="ml-1 font-normal text-[var(--theme-text-faint)]">(optional)</span>}
        </label>
      )}
      {children({ id, "aria-describedby": describedBy, "aria-invalid": error ? true : undefined, required })}
      {error ? (
        <p id={errorId} className="field-error">{error}</p>
      ) : hint ? (
        <p id={hintId} className="field-hint">{hint}</p>
      ) : null}
    </div>
  );
}

export function SearchInput({ value, onChange, placeholder = "Search", className = "", inputRef, label = "Search" }) {
  return (
    <div className={`field-shell ${className}`}>
      <Search size={15} className="shrink-0 text-[var(--theme-text-faint)]" aria-hidden="true" />
      <input
        ref={inputRef}
        type="search"
        aria-label={label}
        value={value}
        onChange={(e) => onChange(e.target.value)}
        placeholder={placeholder}
        className="h-full w-full min-w-0 flex-1 bg-transparent text-[13.5px]"
      />
      {value && (
        <button type="button" onClick={() => onChange("")} className="shrink-0 rounded p-0.5 text-[var(--theme-text-faint)] hover:text-[var(--theme-text-primary)]" aria-label="Clear search">
          <X size={14} />
        </button>
      )}
    </div>
  );
}

/** Small segmented control for 2–5 exclusive options. */
export function Segmented({ value, onChange, options, label, size = "md", className = "" }) {
  return (
    <div
      role="radiogroup"
      aria-label={label}
      className={`inline-flex rounded-[var(--radius-md)] border border-[var(--theme-border)] bg-[var(--theme-bg-soft)] p-0.5 ${className}`}
    >
      {options.map((opt) => {
        const active = opt.value === value;
        return (
          <button
            key={String(opt.value)}
            type="button"
            role="radio"
            aria-checked={active}
            onClick={() => onChange(opt.value)}
            className={`inline-flex items-center gap-1.5 whitespace-nowrap rounded-[6px] font-medium transition-colors focus-visible:outline-none focus-visible:shadow-[var(--focus-ring)] ${
              size === "sm" ? "h-7 px-2.5 text-[12px]" : "h-8 px-3 text-[13px]"
            } ${
              active
                ? "bg-[var(--theme-card)] text-[var(--theme-text-primary)] shadow-[0_1px_2px_rgba(16,24,40,0.08)]"
                : "text-[var(--theme-text-secondary)] hover:text-[var(--theme-text-primary)]"
            }`}
          >
            {opt.label}
            {opt.count != null && (
              <span className={`tnum text-[11px] ${active ? "text-[var(--theme-text-faint)]" : "text-[var(--theme-text-faint)]"}`}>{opt.count}</span>
            )}
          </button>
        );
      })}
    </div>
  );
}

export function Pagination({ page, pageCount, total, pageSize, onPage, onPageSize, sizes = [20, 50, 100], noun = "requests" }) {
  if (total === 0) return null;
  const from = (page - 1) * pageSize + 1;
  const to = Math.min(page * pageSize, total);
  return (
    <div className="flex flex-col items-center justify-between gap-3 border-t border-[var(--theme-border)] px-4 py-3 sm:flex-row">
      <p className="tnum text-[12.5px] text-[var(--theme-text-secondary)]">
        {from}–{to} of {total} {noun}
      </p>
      <div className="flex items-center gap-2">
        {onPageSize && (
          <select
            aria-label="Rows per page"
            value={pageSize}
            onChange={(e) => onPageSize(Number(e.target.value))}
            className="!h-8 !min-h-0 !py-0 text-[12.5px]"
          >
            {sizes.map((s) => (
              <option key={s} value={s}>
                {s} per page
              </option>
            ))}
          </select>
        )}
        <Button size="sm" icon={ChevronLeft} aria-label="Previous page" disabled={page <= 1} onClick={() => onPage(page - 1)} />
        <span className="tnum min-w-[4.5rem] text-center text-[12.5px] text-[var(--theme-text-secondary)]">
          Page {page} of {Math.max(1, pageCount)}
        </span>
        <Button size="sm" icon={ChevronRight} aria-label="Next page" disabled={page >= pageCount} onClick={() => onPage(page + 1)} />
      </div>
    </div>
  );
}

/** Inline notice for guidance, blocking conditions and outcomes. */
export function Notice({ tone = "info", icon: Icon, title, children, action, className = "" }) {
  return (
    <div
      className={`flex items-start gap-3 rounded-[var(--radius-lg)] border px-4 py-3 ${className}`}
      style={{
        background: `var(--color-${tone}-soft)`,
        borderColor: `var(--color-${tone}-border)`,
      }}
      role={tone === "danger" ? "alert" : undefined}
    >
      {Icon && <Icon size={17} className="mt-0.5 shrink-0" style={{ color: `var(--color-${tone})` }} aria-hidden="true" />}
      <div className="min-w-0 flex-1 text-[13px] leading-relaxed text-[var(--theme-text-secondary)]">
        {title && <p className="font-semibold" style={{ color: `var(--color-${tone})` }}>{title}</p>}
        {children && <div className={title ? "mt-0.5" : ""}>{children}</div>}
      </div>
      {action && <div className="shrink-0 self-center">{action}</div>}
    </div>
  );
}
