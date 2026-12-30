// Shared meaning of a mess reduction request: status labels, stages and formatting.
// One source of truth so every role sees a request described the same way.

export const STAGES = [
  { id: "SUBMITTED", label: "Submitted", role: "Student" },
  { id: "DEPUTY_WARDEN", label: "Deputy warden", role: "Deputy warden review" },
  { id: "WARDEN", label: "Warden", role: "Warden review" },
  { id: "OFFICE", label: "Hostel office", role: "Final confirmation" },
];

const STATUS = {
  PendingDeputyWarden: { label: "With deputy warden", short: "Deputy warden", tone: "warning", stage: "DEPUTY_WARDEN" },
  PendingWarden: { label: "With warden", short: "Warden", tone: "warning", stage: "WARDEN" },
  PendingOffice: { label: "With hostel office", short: "Hostel office", tone: "info", stage: "OFFICE" },
  Approved: { label: "Approved", short: "Approved", tone: "success", stage: "COMPLETED" },
  RejectedDeputyWarden: { label: "Rejected by deputy warden", short: "Rejected", tone: "danger", stage: "DEPUTY_WARDEN" },
  RejectedWarden: { label: "Rejected by warden", short: "Rejected", tone: "danger", stage: "WARDEN" },
  RejectedOffice: { label: "Rejected by hostel office", short: "Rejected", tone: "danger", stage: "OFFICE" },
  Expired: { label: "Expired: not approved by the leaving day", short: "Expired", tone: "neutral", stage: null },
};

export function statusMeta(status) {
  return STATUS[status] || { label: status || "Unknown", short: status || "Unknown", tone: "neutral", stage: null };
}

export const isPending = (status) => typeof status === "string" && status.startsWith("Pending");
export const isRejected = (status) => typeof status === "string" && status.startsWith("Rejected");
export const isApproved = (status) => status === "Approved";

/** Which stage rejected a request, from rejectedStage or the status itself. */
export function rejectedStageOf(form) {
  // The current status is authoritative; rejectedStage can describe an earlier rejection.
  const s = form?.currentStatus || "";
  if (s === "RejectedDeputyWarden") return "DEPUTY_WARDEN";
  if (s === "RejectedWarden") return "WARDEN";
  if (s === "RejectedOffice") return "OFFICE";
  const raw = String(form?.rejectedStage || form?.rejectedBy || "");
  if (/deputy/i.test(raw)) return "DEPUTY_WARDEN";
  if (/office/i.test(raw)) return "OFFICE";
  if (/warden/i.test(raw)) return "WARDEN";
  return null;
}

export function stageLabel(stageId) {
  return STAGES.find((s) => s.id === stageId)?.label || "Staff";
}

/**
 * The server records actors as "position (Person Name, STAFFID)".
 * Returns { name, staffId, position } with the person first.
 */
export function parseActor(raw) {
  if (!raw) return null;
  const text = String(raw).trim();
  const m = /^(.*?)\s*\((.+?),\s*([^,()]+)\)\s*$/.exec(text);
  if (m) return { position: m[1] || null, name: m[2].trim(), staffId: m[3].trim() };
  return { position: null, name: text, staffId: null };
}

/** "3 requests · 5 reduced days" for the requests of one month. Only approved ones reduce. */
export function monthSummary(forms) {
  const days = forms.reduce((t, f) => t + (isApproved(f.currentStatus) && !f.deletedByStudent ? Number(f.totalHolidays) || 0 : 0), 0);
  return `${forms.length} ${forms.length === 1 ? "request" : "requests"} · ${days} reduced ${days === 1 ? "day" : "days"}`;
}

const pad = (n) => String(n).padStart(2, "0");

/** Parse 'YYYY-MM-DD' (or ISO datetime) as a local calendar date. */
export function toLocalDate(value) {
  if (!value) return null;
  if (value instanceof Date) return value;
  const str = String(value);
  const m = /^(\d{4})-(\d{2})-(\d{2})$/.exec(str);
  if (m) return new Date(Number(m[1]), Number(m[2]) - 1, Number(m[3]));
  const d = new Date(str);
  return Number.isNaN(d.getTime()) ? null : d;
}

export function isoDate(d) {
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
}

export function todayIso() {
  return isoDate(new Date());
}

export function addDaysIso(iso, days) {
  const d = toLocalDate(iso) || new Date();
  d.setDate(d.getDate() + days);
  return isoDate(d);
}

export function formatDate(value, { weekday = false, year = true } = {}) {
  const d = toLocalDate(value);
  if (!d) return "—";
  return d.toLocaleDateString("en-IN", {
    day: "numeric",
    month: "short",
    ...(year ? { year: "numeric" } : {}),
    ...(weekday ? { weekday: "short" } : {}),
  });
}

export function formatTime(value) {
  if (!value) return "";
  const str = String(value);
  const m = /^(\d{1,2}):(\d{2})/.exec(str);
  if (m && !str.includes("T")) {
    const h = Number(m[1]);
    const suffix = h >= 12 ? "PM" : "AM";
    const hh = h % 12 === 0 ? 12 : h % 12;
    return `${hh}:${m[2]} ${suffix}`;
  }
  const d = new Date(str);
  if (Number.isNaN(d.getTime())) return str;
  return d.toLocaleTimeString("en-IN", { hour: "numeric", minute: "2-digit", hour12: true }).toUpperCase();
}

export function formatDateTime(value) {
  const d = value ? new Date(value) : null;
  if (!d || Number.isNaN(d.getTime())) return "—";
  const time = d.toLocaleTimeString("en-IN", { hour: "numeric", minute: "2-digit", hour12: true }).toUpperCase();
  return `${formatDate(d)}, ${time}`;
}

export function formatRelative(value) {
  const d = value ? new Date(value) : null;
  if (!d || Number.isNaN(d.getTime())) return "";
  const diffMs = Date.now() - d.getTime();
  const min = Math.round(diffMs / 60000);
  if (min < 1) return "just now";
  if (min < 60) return `${min} min ago`;
  const hrs = Math.round(min / 60);
  if (hrs < 24) return `${hrs} h ago`;
  const days = Math.round(hrs / 24);
  if (days < 7) return `${days} d ago`;
  return formatDate(d);
}

/** Whole calendar days between leave and arrival dates. */
export function daysBetween(fromIso, toIso) {
  const a = toLocalDate(fromIso);
  const b = toLocalDate(toIso);
  if (!a || !b) return null;
  return Math.round((b - a) / 86400000);
}

export function yearLabel(year) {
  const n = Number(String(year ?? "").replace(/\D/g, ""));
  if (!n) return year ? String(year) : "—";
  const suffix = n === 1 ? "st" : n === 2 ? "nd" : n === 3 ? "rd" : "th";
  return `${n}${suffix} year`;
}

export function yearNumber(year) {
  const n = Number(String(year ?? "").replace(/\D/g, ""));
  return n || null;
}

export function genderLabel(gender) {
  if (!gender) return "—";
  const g = String(gender).toUpperCase();
  if (g === "MALE") return "Male";
  if (g === "FEMALE") return "Female";
  return gender;
}

export function hostelLabel(gender) {
  const g = String(gender || "").toUpperCase();
  if (g === "MALE") return "Boys hostel";
  if (g === "FEMALE") return "Girls hostel";
  return null;
}

export function initialsOf(name) {
  const parts = String(name || "").trim().split(/\s+/).filter(Boolean);
  if (parts.length === 0) return "?";
  if (parts.length === 1) return parts[0].slice(0, 2).toUpperCase();
  return (parts[0][0] + parts[parts.length - 1][0]).toUpperCase();
}

/** Server error message for a failed request, with a readable fallback. */
export function errorMessage(err, fallback = "Something went wrong. Please try again.") {
  if (err?.noReply) return err.message;
  const data = err?.response?.data;
  if (typeof data === "string" && data.trim() && data.length < 300) return data;
  return data?.message || data?.error || fallback;
}
