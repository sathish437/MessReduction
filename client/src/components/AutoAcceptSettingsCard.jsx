import { useCallback, useEffect, useMemo, useState } from "react";
import { AlertTriangle, CalendarClock, Check, History, Inbox, RotateCcw, Zap } from "lucide-react";
import apiClient from "../api/apiClient";
import { getActiveDepartments } from "../api/departmentService";
import { Dialog } from "../ui/Dialog";
import MonthFilter from "../ui/MonthFilter";
import { currentMonth, filterRange, monthLabel } from "../lib/months";
import { Badge, Button, Card, EmptyState, Field, Notice, Skeleton } from "../ui/kit";
import ConfirmModal from "./ConfirmModal";
import { addDaysIso, daysBetween, errorMessage, formatDate, formatDateTime, genderLabel, parseActor, yearLabel } from "../lib/requests";

const ENDPOINT = "/api/hostelStaff/staff/auto-accept";
const YEARS = ["1", "2", "3", "4"].map((y) => ({ value: y, label: yearLabel(y) }));
// 16px on phones: iOS zooms the page when a smaller field is tapped.
const FIELD = "w-full min-w-0 !text-[16px] sm:!text-[14px]";

const todayIST = () => new Date().toLocaleDateString("sv-SE", { timeZone: "Asia/Kolkata" });
const toList = (csv) => (!csv || csv === "ALL" ? [] : csv.split(",").map((s) => s.trim()).filter(Boolean));
const toCsv = (list) => (list.length ? list.join(",") : "ALL");
const plural = (n, word) => `${n} ${word}${n === 1 ? "" : "s"}`;

function formatRange(from, to) {
  if (from === to) return formatDate(from);
  return `${formatDate(from, { year: from.slice(0, 4) !== to.slice(0, 4) })} – ${formatDate(to)}`;
}

function toForm(data) {
  return {
    // A period that is over no longer approves anything, so the switch shows off.
    enabled: !!data.enabled && !!data.toDate && data.toDate >= todayIST(),
    fromDate: data.fromDate || "",
    toDate: data.toDate || "",
    departments: toList(data.department),
    years: toList(data.year),
    reason: data.reason || "",
  };
}

const sameForm = (a, b) =>
  a.enabled === b.enabled && a.fromDate === b.fromDate && a.toDate === b.toDate && a.reason.trim() === b.reason.trim() &&
  [...a.departments].sort().join() === [...b.departments].sort().join() && [...a.years].sort().join() === [...b.years].sort().join();

/** "CSE and ECE · 1st year", or what "no filter" means for this reviewer. */
function describeFilter(departments, years, scope) {
  const parts = [departments.length ? departments.join(", ") : "All departments"];
  if (years.length) parts.push(years.map(yearLabel).join(", "));
  else if (!scope) parts.push("All years");
  return parts.join(" · ");
}

function Switch({ checked, disabled, onChange, labelledBy }) {
  return (
    <button
      type="button"
      role="switch"
      aria-checked={checked}
      aria-labelledby={labelledBy}
      disabled={disabled}
      onClick={onChange}
      className="-m-2 shrink-0 rounded-full p-2 focus-visible:shadow-[var(--focus-ring)] focus-visible:outline-none disabled:cursor-not-allowed disabled:opacity-50"
    >
      <span
        className="flex h-7 w-12 items-center rounded-full p-0.5 transition-colors"
        style={{ background: checked ? "var(--theme-btn-primary)" : "var(--theme-border-strong)" }}
      >
        <span className={`h-6 w-6 rounded-full bg-white shadow-sm transition-transform duration-200 ${checked ? "translate-x-5" : ""}`} />
      </span>
    </button>
  );
}

/** All choices visible as tappable chips; an empty selection means "all". */
function ChipGroup({ label, allLabel, options, value, onChange, disabled }) {
  const toggle = (v) => {
    const next = value.includes(v) ? value.filter((x) => x !== v) : [...value, v];
    onChange(next.length === options.length ? [] : next);
  };
  const chip = (key, text, on, onClick) => (
    <button
      key={key}
      type="button"
      aria-pressed={on}
      disabled={disabled}
      onClick={onClick}
      className={`inline-flex min-h-10 items-center gap-1.5 rounded-full border px-3.5 text-[13px] font-medium transition-colors focus-visible:shadow-[var(--focus-ring)] focus-visible:outline-none disabled:opacity-60 ${
        on
          ? "border-[var(--color-accent)] bg-[var(--color-accent-soft)] text-[var(--color-accent)]"
          : "border-[var(--theme-border-strong)] bg-[var(--theme-card)] text-[var(--theme-text-secondary)]"
      }`}
    >
      {on && <Check size={14} aria-hidden="true" />}
      {text}
    </button>
  );
  return (
    <fieldset className="min-w-0">
      <legend className="field-label">{label}</legend>
      <div className="flex flex-wrap gap-2">
        {chip("ALL", allLabel, value.length === 0, () => onChange([]))}
        {options.map((o) => chip(o.value, o.label, value.includes(o.value), () => toggle(o.value)))}
      </div>
    </fieldset>
  );
}

function periodState(p, today) {
  const closedOn = p.closedAt?.slice(0, 10);
  if (closedOn && closedOn < p.fromDate) return { label: "Cancelled", tone: "neutral", note: `Cancelled ${formatDateTime(p.closedAt)}` };
  // Closing also happens when new settings are saved after a period is over; that one simply ended.
  if (closedOn && closedOn <= p.toDate) return { label: "Stopped", tone: "neutral", note: `Stopped ${formatDateTime(p.closedAt)}` };
  if (closedOn || p.toDate < today) return { label: "Ended", tone: "neutral" };
  if (p.fromDate > today) return { label: "Scheduled", tone: "info", open: true };
  return { label: "Active", tone: "success", open: true };
}

function PeriodRow({ period: p, today, scope }) {
  const state = periodState(p, today);
  const queued = p.matched - p.approved - p.manual;
  const counts = [
    p.approved > 0 && `${p.approved} approved automatically`,
    p.manual > 0 && `${p.manual} left for you to review`,
    queued > 0 && (state.open ? `${queued} waiting for the start date` : `${queued} not approved automatically`),
  ].filter(Boolean);
  return (
    <li className="px-5 py-4">
      <div className="flex items-start justify-between gap-3">
        <p className="min-w-0 text-[14px] font-semibold text-[var(--theme-text-primary)]">{formatRange(p.fromDate, p.toDate)}</p>
        <Badge tone={state.tone} className="shrink-0">{state.label}</Badge>
      </div>
      <p className="mt-1 break-words text-[13px] text-[var(--theme-text-secondary)]">
        {describeFilter(toList(p.department), toList(p.year), scope)}
      </p>
      <p className={`mt-1.5 text-[13px] ${counts.length ? "font-medium text-[var(--theme-text-primary)]" : "text-[var(--theme-text-faint)]"}`}>
        {counts.length ? counts.join(" · ") : state.open ? "No requests yet" : "No requests in this period"}
      </p>
      <p className="mt-1.5 break-words text-[12px] text-[var(--theme-text-faint)]">
        {[p.updatedBy && `Set by ${parseActor(p.updatedBy).name}`, state.note].filter(Boolean).join(" · ")}
      </p>
    </li>
  );
}

function periodSummary(periods) {
  const approved = periods.reduce((n, p) => n + p.approved, 0);
  return `${plural(periods.length, "period")} · ${plural(approved, "request")} approved automatically`;
}

function PeriodHistory({ revision, today, scope }) {
  const [periods, setPeriods] = useState(null);
  const [failed, setFailed] = useState(false);
  const [month, setMonth] = useState(currentMonth);
  useEffect(() => {
    const controller = new AbortController();
    const load = () => apiClient.get(`${ENDPOINT}/history`, { signal: controller.signal })
      .then((res) => { setPeriods(res.data); setFailed(false); })
      .catch(() => { if (!controller.signal.aborted) setFailed(true); });
    load();
    const timer = setInterval(load, 60000);
    return () => { controller.abort(); clearInterval(timer); };
  }, [revision]);

  const { from, to } = filterRange(month);
  // A period that runs over a month end is listed in both months.
  const shown = periods?.filter((p) => p.fromDate <= to && p.toDate >= from) || [];
  const when = month.month ? monthLabel(`${month.year}-${month.month}`) : month.year;
  const years = (periods || []).flatMap((p) => [p.fromDate, p.toDate]).map((d) => Number(d.slice(0, 4)));

  return (
    <Card title="History" description="Auto-approval periods. Choose the month and year.">
      {!periods && !failed && <div className="space-y-3 p-5"><Skeleton className="h-4 w-40" /><Skeleton className="h-4 w-56" /></div>}
      {/* A failed refresh keeps the list that is already on screen. */}
      {!periods && failed && <p role="alert" className="p-5 text-[13px] text-[var(--color-danger)]">Could not load the history. It is tried again every minute.</p>}
      {periods?.length === 0 && <EmptyState compact icon={History} title="No periods yet">When you turn on auto-approval, each period is listed here.</EmptyState>}
      {periods?.length > 0 && (
        <>
          <div className="flex flex-col gap-3 border-b border-[var(--theme-border)] px-5 py-4 sm:flex-row sm:items-end sm:justify-between">
            <MonthFilter value={month} onChange={setMonth} firstYear={Math.min(...years)} lastYear={Math.max(...years)} className="sm:w-[320px]" />
            {shown.length > 0 && <p className="tnum text-[12.5px] text-[var(--theme-text-secondary)]" aria-live="polite">{periodSummary(shown)}</p>}
          </div>
          {shown.length === 0 ? (
            <EmptyState compact icon={History} title={`No auto-approval in ${when}`}>Choose another month or year.</EmptyState>
          ) : (
            <ul className="divide-y divide-[var(--theme-border)]">
              {shown.map((p) => <PeriodRow key={p.id} period={p} today={today} scope={scope} />)}
            </ul>
          )}
        </>
      )}
    </Card>
  );
}

/**
 * Auto-approval settings for the warden and deputy warden workspaces.
 * The status at the top always describes what is saved on the server, never unsaved edits.
 * scope: the one hostel and year a deputy warden covers, or null.
 */
export default function AutoAcceptSettingsCard({ role, scope, onSaved, notify }) {
  const [saved, setSaved] = useState(null); // { form, setBy }
  const [form, setForm] = useState(null);
  const [loadError, setLoadError] = useState(false);
  const [departments, setDepartments] = useState([]);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState(null);
  const [review, setReview] = useState(null); // { settings, rows, confirming }
  const [turningOff, setTurningOff] = useState(false);
  const [revision, setRevision] = useState(0);
  const today = todayIST();

  const show = useCallback((data) => {
    const next = toForm(data);
    setSaved({ form: next, setBy: parseActor(data.updatedBy)?.name || null });
    setForm(next);
  }, []);

  const load = useCallback((signal) => {
    apiClient.get(ENDPOINT, { signal })
      .then((res) => { show(res.data); setLoadError(false); })
      .catch(() => { if (!signal?.aborted) setLoadError(true); });
  }, [show]);

  useEffect(() => {
    const controller = new AbortController();
    load(controller.signal);
    return () => controller.abort();
  }, [load]);

  useEffect(() => {
    getActiveDepartments().then((list) => { if (Array.isArray(list)) setDepartments(list.map((d) => d.departmentCode)); });
  }, []);

  // A department chosen earlier stays visible even if it is no longer in the active list.
  const departmentOptions = useMemo(
    () => [...new Set([...departments, ...(saved?.form.departments || [])])].map((d) => ({ value: d, label: d })),
    [departments, saved]
  );

  if (loadError) {
    return (
      <Notice tone="danger" icon={AlertTriangle} title="Could not load your auto-approval settings"
        action={<Button size="sm" icon={RotateCcw} onClick={() => { setLoadError(false); load(); }}>Try again</Button>}>
        Check your connection. Nothing was changed.
      </Notice>
    );
  }
  if (!form) {
    return <div className="panel space-y-3 p-5" role="status" aria-label="Loading"><Skeleton className="h-5 w-48" /><Skeleton className="h-4 w-64" /></div>;
  }

  const live = saved.form;
  const status = !live.enabled ? "off" : live.fromDate > today ? "scheduled" : "active";
  const dirty = !sameForm(form, live);
  const edit = (patch) => { setForm((f) => ({ ...f, ...patch })); setError(null); };

  const daysLeft = daysBetween(today, live.toDate);
  const statusText = {
    off: form.enabled ? "Not on yet. Choose the dates, then save." : "Every request waits for you to approve it.",
    scheduled: `For ${formatRange(live.fromDate, live.toDate)}`,
    active: daysLeft === 0 ? "Ends today" : `Until ${formatDate(live.toDate)} · ${plural(daysLeft, "day")} left`,
  }[status];

  const dateError = !form.fromDate || !form.toDate ? "Choose both dates."
    : form.toDate < form.fromDate ? "The end date must be on or after the start date."
      : form.toDate < today ? "The end date is already over." : null;
  // A running period that began earlier keeps its start date, so its end can still be moved.
  const minFrom = live.enabled && live.fromDate && live.fromDate < today ? live.fromDate : today;

  const toggle = () => {
    if (form.enabled) {
      if (live.enabled) setTurningOff(true);
      else { setForm(live); setError(null); }
      return;
    }
    const from = form.fromDate >= today ? form.fromDate : today;
    edit({ enabled: true, fromDate: from, toDate: form.toDate >= from ? form.toDate : from });
  };

  const payload = (f) => ({
    enabled: f.enabled, fromDate: f.fromDate, toDate: f.toDate,
    department: toCsv(f.departments), year: toCsv(f.years), reason: f.reason.trim(),
  });

  async function save(settings, rows, pendingChoice) {
    setSaving(true);
    setError(null);
    try {
      const { data } = await apiClient.post(ENDPOINT, { ...settings, pendingIds: rows.map((r) => r.id), pendingChoice });
      show(data);
      setRevision((n) => n + 1);
      notify?.(
        !settings.enabled ? "Auto-approval is off. New requests wait for you."
          : `Auto-approval is ${settings.fromDate > todayIST() ? "scheduled for" : "on for"} ${formatRange(settings.fromDate, settings.toDate)}.` +
            (pendingChoice === "MANUAL" ? ` ${plural(rows.length, "request")} left in your queue.` : ""),
        "success"
      );
      onSaved?.();
    } catch (err) {
      setError(errorMessage(err, "Could not save. Check your connection and try again."));
    } finally {
      setReview(null);
      setTurningOff(false);
      setSaving(false);
    }
  }

  async function submit(e) {
    e.preventDefault();
    if (saving || !dirty || dateError) return;
    const settings = payload(form);
    setSaving(true);
    setError(null);
    let rows;
    try {
      ({ data: rows } = await apiClient.post(`${ENDPOINT}/preview`, settings));
    } catch (err) {
      setError(errorMessage(err, "Could not check the waiting requests. Try again."));
      setSaving(false);
      return;
    }
    if (rows.length) {
      setReview({ settings, rows, confirming: false });
      setSaving(false);
    } else await save(settings, [], null);
  }

  const next = role?.nextStage || "next stage";
  const startsLater = review && review.settings.fromDate > today;
  const waiting = review && plural(review.rows.length, "request");
  const one = review?.rows.length === 1;
  const scopeText = scope ? `${genderLabel(scope.gender).toLowerCase()} students, ${yearLabel(scope.year)}` : null;

  return (
    <div className="space-y-5">
      <section className="panel">
        <div className="flex items-center gap-3 p-5">
          <span
            className="flex h-10 w-10 shrink-0 items-center justify-center rounded-[var(--radius-lg)]"
            style={status === "active" ? { background: "var(--color-success-soft)", color: "var(--color-success)" }
              : status === "scheduled" ? { background: "var(--color-info-soft)", color: "var(--color-info)" }
                : { background: "var(--theme-bg-soft)", color: "var(--theme-text-faint)" }}
            aria-hidden="true"
          >
            {status === "scheduled" ? <CalendarClock size={19} /> : <Zap size={19} />}
          </span>
          <div className="min-w-0 flex-1" aria-live="polite">
            <h2 id="auto-approval-status" className="text-[15px] font-semibold text-[var(--theme-text-primary)]">
              {status === "off" && form.enabled ? "Turn on auto-approval" : `Auto-approval is ${status}`}
            </h2>
            <p className="mt-0.5 text-[13px] leading-snug text-[var(--theme-text-secondary)]">{statusText}</p>
          </div>
          <Switch checked={form.enabled} disabled={saving} onChange={toggle} labelledBy="auto-approval-status" />
        </div>

        {status !== "off" && (
          <p className="break-words border-t border-[var(--theme-border)] px-5 py-3 text-[12.5px] text-[var(--theme-text-secondary)]">
            {[describeFilter(live.departments, live.years, scope), live.reason, saved.setBy && `Set by ${saved.setBy}`].filter(Boolean).join(" · ")}
          </p>
        )}

        {form.enabled && (
          <form onSubmit={submit} noValidate className="space-y-5 border-t border-[var(--theme-border)] p-5">
            <div>
              <div className="grid grid-cols-1 gap-3 min-[440px]:grid-cols-2">
                <Field label="From">
                  {(props) => (
                    <input {...props} type="date" className={FIELD} disabled={saving} min={minFrom} value={form.fromDate}
                      onChange={(e) => { const v = e.target.value; edit({ fromDate: v, toDate: form.toDate && form.toDate < v ? v : form.toDate }); }} />
                  )}
                </Field>
                <Field label="To">
                  {(props) => (
                    <input {...props} type="date" className={FIELD} disabled={saving} min={form.fromDate > today ? form.fromDate : today} value={form.toDate}
                      onChange={(e) => edit({ toDate: e.target.value })} />
                  )}
                </Field>
              </div>
              {dateError && <p className="field-error" role="alert">{dateError}</p>}
              <div className="mt-3 flex flex-wrap gap-2">
                {[["Today only", 0], ["3 days", 2], ["7 days", 6]].map(([label, days]) => (
                  <Button key={label} size="sm" className="!h-9" disabled={saving}
                    onClick={() => edit({ fromDate: today, toDate: addDaysIso(today, days) })}>{label}</Button>
                ))}
              </div>
            </div>

            <ChipGroup label="Departments" allLabel="All departments" options={departmentOptions} value={form.departments}
              onChange={(v) => edit({ departments: v })} disabled={saving} />

            {/* A deputy warden covers one year only, so a year choice would do nothing. */}
            {(!scope || form.years.length > 0) && (
              <ChipGroup label="Years" allLabel="All years" options={YEARS} value={form.years}
                onChange={(v) => edit({ years: v })} disabled={saving} />
            )}

            <Field label="Reason" optional>
              {(props) => (
                <input {...props} type="text" className={FIELD} disabled={saving} maxLength={200} value={form.reason}
                  placeholder="Official duty, leave…" onChange={(e) => edit({ reason: e.target.value })} />
              )}
            </Field>

            {!dateError && (
              <div className="rounded-[var(--radius-md)] bg-[var(--theme-card-muted)] px-3.5 py-3 text-[13px] leading-relaxed text-[var(--theme-text-secondary)]">
                Requests from <strong className="font-semibold text-[var(--theme-text-primary)]">{form.departments.length ? form.departments.join(", ") : "all departments"}</strong>
                {scopeText && ` (${scopeText})`}
                {!scope && ` (${form.years.length ? form.years.map(yearLabel).join(", ") : "all years"})`}{" "}
                are approved and sent to the {next} without your review,{" "}
                {form.fromDate === form.toDate ? "on " : "from "}
                <strong className="font-semibold text-[var(--theme-text-primary)]">
                  {formatDate(form.fromDate)}{form.fromDate !== form.toDate && ` to ${formatDate(form.toDate)}`}
                </strong>.
              </div>
            )}

            {error && <Notice tone="danger" icon={AlertTriangle}>{error}</Notice>}

            <div className="flex flex-col-reverse gap-2 sm:flex-row sm:items-center sm:justify-end">
              {dirty && live.enabled && (
                <Button size="lg" disabled={saving} onClick={() => { setForm(live); setError(null); }}>Undo changes</Button>
              )}
              <Button type="submit" variant="primary" size="lg" loading={saving && !review && !turningOff} disabled={!dirty || !!dateError || saving}>
                {!dirty ? "Saved" : live.enabled ? "Save changes" : form.fromDate > today ? "Schedule auto-approval" : "Turn on auto-approval"}
              </Button>
            </div>
          </form>
        )}
        {!form.enabled && error && <div className="p-5 pt-0"><Notice tone="danger" icon={AlertTriangle}>{error}</Notice></div>}
      </section>

      <PeriodHistory revision={revision} today={today} scope={scope} />

      <ConfirmModal
        isOpen={turningOff}
        title={status === "scheduled" ? "Cancel the scheduled auto-approval?" : "Turn off auto-approval?"}
        message="It stops now. New requests will wait for you to approve them."
        confirmText="Turn off"
        cancelText="Keep it on"
        confirmVariant="warning"
        loading={saving}
        onConfirm={() => save({ ...payload(live), enabled: false }, [], null)}
        onClose={() => setTurningOff(false)}
      />

      <Dialog
        open={!!review}
        onClose={() => setReview(null)}
        dismissible={!saving}
        icon={Inbox}
        title={!review ? "" : review.confirming ? `Approve ${waiting}?` : `${waiting} already waiting`}
        description={!review ? "" : review.confirming
          ? startsLater
            ? `On ${formatDate(review.settings.fromDate)}, ${one ? "it is" : "they are"} approved if still waiting, and sent to the ${next}.`
            : `${one ? "It is" : "They are"} approved now and sent to the ${next}.`
          : `${one ? "It matches your choice. Approve it too, or review it" : "They match your choice. Approve them too, or review them"} yourself? New requests are approved automatically either way.`}
        footer={review && (review.confirming ? (
          <>
            <Button size="lg" disabled={saving} onClick={() => setReview((r) => ({ ...r, confirming: false }))}>Back</Button>
            <Button size="lg" variant="primary" loading={saving} onClick={() => save(review.settings, review.rows, "APPROVE")}>Yes, approve</Button>
          </>
        ) : (
          <>
            <Button size="lg" loading={saving} onClick={() => save(review.settings, review.rows, "MANUAL")}>I will review {one ? "it" : "them"}</Button>
            <Button size="lg" variant="primary" disabled={saving} onClick={() => setReview((r) => ({ ...r, confirming: true }))}>Approve {one ? "it" : `all ${review.rows.length}`}</Button>
          </>
        ))}
      >
        {review && (
          <ul className="divide-y divide-[var(--theme-border)]">
            {review.rows.map((r) => (
              <li key={r.id} className="py-3 first:pt-1">
                <p className="text-[14px] font-semibold text-[var(--theme-text-primary)]">{r.name}</p>
                <p className="tnum mt-0.5 text-[13px] text-[var(--theme-text-secondary)]">{r.registerNo} · {r.department} · {yearLabel(r.year)}</p>
                <p className="mt-0.5 text-[13px] text-[var(--theme-text-secondary)]">Away {formatRange(r.leaveDate, r.arrivalDate)}</p>
              </li>
            ))}
          </ul>
        )}
      </Dialog>
    </div>
  );
}
