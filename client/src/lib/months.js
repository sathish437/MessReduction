// Months for histories and filters.

import { isoDate, toLocalDate } from "./requests";

const NO_DATE = "none";

/** "2026-12" for a date or date-time. */
const monthKey = (value) => /^\d{4}-\d{2}/.exec(String(value || ""))?.[0] || NO_DATE;

export function monthLabel(key) {
  const d = key === NO_DATE ? null : toLocalDate(`${key}-01`);
  return d ? d.toLocaleDateString("en-IN", { month: "long", year: "numeric" }) : "No date";
}

/** [[month, items]], newest month first; the order inside a month is kept. */
export function groupByMonth(items, dateOf) {
  const groups = new Map();
  for (const item of items) {
    const key = monthKey(dateOf(item));
    if (!groups.has(key)) groups.set(key, []);
    groups.get(key).push(item);
  }
  return [...groups].sort(([a], [b]) => (a === NO_DATE ? 1 : b === NO_DATE ? -1 : b.localeCompare(a)));
}

/** This month at the hostel: { year: "2026", month: "12" }. */
export function currentMonth() {
  const [year, month] = new Date().toLocaleDateString("sv-SE", { timeZone: "Asia/Kolkata" }).split("-");
  return { year, month };
}

/** First and last day of a MonthFilter choice; the whole year when no month is chosen. */
export function filterRange({ year, month }) {
  return month ? monthRange(`${year}-${month}`) : { from: `${year}-01-01`, to: `${year}-12-31` };
}

/** This month and the 11 before it, newest first. */
export const RECENT_MONTHS = Array.from({ length: 12 }, (_, i) => {
  const d = new Date();
  return isoDate(new Date(d.getFullYear(), d.getMonth() - i, 1)).slice(0, 7);
});

/** First and last day of a month: { from, to }. */
export function monthRange(month) {
  return { from: `${month}-01`, to: isoDate(new Date(Number(month.slice(0, 4)), Number(month.slice(5)), 0)) };
}
