import { currentMonth } from "../lib/months";

const MONTHS = Array.from({ length: 12 }, (_, i) => ({
  value: String(i + 1).padStart(2, "0"),
  label: new Date(2000, i, 1).toLocaleDateString("en-IN", { month: "long" }),
}));

/**
 * Month and year of a history. value: { year: "2026", month: "12" }, month "" is the whole year.
 * The years run from the first one with records to this one, so the list never needs an edit.
 */
export default function MonthFilter({ value, onChange, firstYear, lastYear, className = "" }) {
  const now = Number(currentMonth().year);
  const from = Math.min(Number(firstYear) || now, now, Number(value.year));
  const to = Math.max(Number(lastYear) || now, now, Number(value.year));
  const years = Array.from({ length: to - from + 1 }, (_, i) => String(to - i));
  const field = "!h-10 w-full min-w-0 !text-[16px] sm:!text-[13px]";
  return (
    <div className={`grid grid-cols-2 gap-2 ${className}`}>
      <label className="min-w-0">
        <span className="mb-1 block text-[12px] font-medium text-[var(--theme-text-secondary)]">Month</span>
        <select className={field} value={value.month} onChange={(e) => onChange({ ...value, month: e.target.value })}>
          <option value="">Whole year</option>
          {MONTHS.map((m) => <option key={m.value} value={m.value}>{m.label}</option>)}
        </select>
      </label>
      <label className="min-w-0">
        <span className="mb-1 block text-[12px] font-medium text-[var(--theme-text-secondary)]">Year</span>
        <select className={field} value={value.year} onChange={(e) => onChange({ ...value, year: e.target.value })}>
          {years.map((y) => <option key={y} value={y}>{y}</option>)}
        </select>
      </label>
    </div>
  );
}
