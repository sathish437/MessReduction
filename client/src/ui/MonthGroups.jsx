import { useState } from "react";
import { ChevronDown } from "lucide-react";
import { groupByMonth, monthLabel } from "../lib/months";

/**
 * A history in months. Each month opens and closes with a tap; the newest starts open.
 * summary(items): the short text beside the month. children(items): its content.
 */
export default function MonthGroups({ items, dateOf, summary, children }) {
  const groups = groupByMonth(items, dateOf);
  const [toggled, setToggled] = useState({});
  return groups.map(([key, list], i) => {
    const open = toggled[key] ?? i === 0;
    return (
      <section key={key} className="border-b border-[var(--theme-border)] last:border-b-0" data-month={key}>
        <h3>
          <button
            type="button"
            aria-expanded={open}
            onClick={() => setToggled((t) => ({ ...t, [key]: !open }))}
            className="flex min-h-12 w-full items-center gap-3 bg-[var(--theme-card-muted)] px-5 py-2.5 text-left focus-visible:shadow-[var(--focus-ring)] focus-visible:outline-none"
          >
            <span className="min-w-0 flex-1">
              <span className="block text-[13.5px] font-semibold text-[var(--theme-text-primary)]">{monthLabel(key)}</span>
              <span className="tnum block text-[12px] font-normal text-[var(--theme-text-secondary)]">{summary(list)}</span>
            </span>
            <ChevronDown size={17} aria-hidden="true" className={`shrink-0 text-[var(--theme-text-faint)] transition-transform ${open ? "rotate-180" : ""}`} />
          </button>
        </h3>
        {open && <div className="border-t border-[var(--theme-border)]">{children(list)}</div>}
      </section>
    );
  });
}
