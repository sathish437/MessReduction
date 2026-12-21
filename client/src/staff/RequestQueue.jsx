import { useMemo } from "react";
import { Inbox, RotateCcw, SearchX, ChevronRight, Check, X } from "lucide-react";
import { Button, EmptyState, Pagination, SearchInput, Skeleton } from "../ui/kit";
import { daysBetween, formatDate, formatRelative, yearLabel } from "../lib/requests";

const YEAR_OPTIONS = [
  { value: "ALL", label: "All years" },
  { value: "1", label: "1st year" },
  { value: "2", label: "2nd year" },
  { value: "3", label: "3rd year" },
  { value: "4", label: "4th year" },
];
const GENDER_OPTIONS = [
  { value: "ALL", label: "All students" },
  { value: "MALE", label: "Male" },
  { value: "FEMALE", label: "Female" },
];
const SORTS = [
  { value: "oldest", label: "Oldest first" },
  { value: "newest", label: "Newest first" },
  { value: "leave", label: "Leave date" },
];

function Select({ label, value, onChange, options }) {
  return (
    <select aria-label={label} value={value} onChange={(e) => onChange(e.target.value)} className="!h-9 min-w-0 text-[13px]">
      {options.map((o) => (
        <option key={o.value} value={o.value}>
          {o.label}
        </option>
      ))}
    </select>
  );
}

function Checkbox({ checked, indeterminate, onChange, label }) {
  return (
    <input
      type="checkbox"
      aria-label={label}
      checked={checked}
      ref={(el) => {
        if (el) el.indeterminate = !!indeterminate;
      }}
      onChange={onChange}
      onClick={(e) => e.stopPropagation()}
      className="h-4 w-4 cursor-pointer accent-[var(--color-accent)]"
    />
  );
}

function LeaveCell({ r }) {
  const days = daysBetween(r.leaveDate, r.arrivalDate);
  return (
    <div className="min-w-0">
      <p className="tnum whitespace-nowrap text-[13px] text-[var(--theme-text-primary)]">
        {formatDate(r.leaveDate, { year: false })} – {formatDate(r.arrivalDate, { year: false })}
      </p>
      {days != null && <p className="tnum text-[12px] text-[var(--theme-text-faint)]">{days} {days === 1 ? "day" : "days"}</p>}
    </div>
  );
}

/**
 * Filterable, selectable list of requests waiting for this role.
 * Table on wide screens, cards on phones. Decisions happen in the detail panel
 * or through the bulk bar, never with a single unconfirmed click.
 */
export default function RequestQueue({
  role,
  rows,
  totalInQueue,
  loading,
  loadError,
  onRetry,
  filters,
  setFilters,
  departments,
  selectedIds,
  setSelectedIds,
  onOpen,
  page,
  setPage,
  pageSize,
  setPageSize,
  onBulkApprove,
  onBulkReject,
  bulkBusy,
}) {
  const pageCount = Math.max(1, Math.ceil(rows.length / pageSize));
  const pageRows = rows.slice((page - 1) * pageSize, page * pageSize);
  const selected = useMemo(() => new Set(selectedIds), [selectedIds]);
  const allIds = rows.map((r) => r.id);
  const allSelected = allIds.length > 0 && allIds.every((id) => selected.has(id));
  const someSelected = !allSelected && allIds.some((id) => selected.has(id));
  const filtersActive =
    filters.search || filters.dept !== "ALL" || filters.gender !== "ALL" || filters.year !== "ALL";

  const toggle = (id) => setSelectedIds((prev) => (prev.includes(id) ? prev.filter((x) => x !== id) : [...prev, id]));
  const toggleAll = () =>
    setSelectedIds((prev) => (allSelected ? prev.filter((id) => !allIds.includes(id)) : Array.from(new Set([...prev, ...allIds]))));
  const set = (key) => (value) => setFilters((f) => ({ ...f, [key]: value }));
  const clearFilters = () => setFilters((f) => ({ ...f, search: "", dept: "ALL", gender: "ALL", year: "ALL" }));

  const deptOptions = [{ value: "ALL", label: "All departments" }, ...departments.map((d) => ({ value: d, label: d }))];

  return (
    <div className="panel overflow-clip">
      <div className="flex flex-col gap-3 border-b border-[var(--theme-border)] p-3 sm:p-4 lg:flex-row lg:items-center">
        <SearchInput
          value={filters.search}
          onChange={set("search")}
          placeholder="Search name, register number or phone"
          label="Search requests"
          className="w-full lg:max-w-[340px]"
        />
        <div className="grid grid-cols-2 gap-2 sm:flex sm:flex-wrap sm:items-center">
          <Select label="Department" value={filters.dept} onChange={set("dept")} options={deptOptions} />
          {role.filters.gender && <Select label="Gender" value={filters.gender} onChange={set("gender")} options={GENDER_OPTIONS} />}
          {role.filters.year && <Select label="Year" value={filters.year} onChange={set("year")} options={YEAR_OPTIONS} />}
          <Select label="Sort" value={filters.sort} onChange={set("sort")} options={SORTS} />
        </div>
        <div className="flex items-center gap-2 lg:ml-auto">
          {filtersActive && (
            <Button size="sm" variant="ghost" icon={RotateCcw} onClick={clearFilters}>
              Clear filters
            </Button>
          )}
          <span className="tnum whitespace-nowrap text-[12.5px] text-[var(--theme-text-faint)]">
            {rows.length === totalInQueue ? `${totalInQueue} waiting` : `${rows.length} of ${totalInQueue}`}
          </span>
        </div>
      </div>

      {selectedIds.length > 0 && (
        <div
          className="sticky top-14 z-20 flex flex-wrap items-center gap-2 border-b border-[var(--color-accent-border)] bg-[var(--color-accent-soft)] px-4 py-2.5 lg:top-16"
          role="region"
          aria-label="Bulk actions"
        >
          <span className="tnum text-[13px] font-semibold text-[var(--color-accent-strong)]">{selectedIds.length} selected</span>
          <Button size="sm" variant="ghost" onClick={() => setSelectedIds([])}>
            Clear
          </Button>
          <div className="ml-auto flex gap-2">
            <Button size="sm" variant="danger-outline" icon={X} onClick={onBulkReject} disabled={bulkBusy}>
              Reject
            </Button>
            <Button size="sm" variant="primary" icon={Check} onClick={onBulkApprove} disabled={bulkBusy}>
              {role.nextStage ? "Approve and forward" : "Confirm"}
            </Button>
          </div>
        </div>
      )}

      {loading ? (
        <div className="space-y-3 p-4" aria-busy="true" aria-label="Loading requests">
          {Array.from({ length: 6 }).map((_, i) => (
            <Skeleton key={i} className="h-12 w-full" />
          ))}
        </div>
      ) : loadError ? (
        <EmptyState icon={RotateCcw} title="The queue could not be loaded" action={<Button onClick={onRetry}>Try again</Button>}>
          {loadError}
        </EmptyState>
      ) : rows.length === 0 ? (
        totalInQueue === 0 ? (
          <EmptyState icon={Inbox} title="Nothing waiting for you">
            New requests appear here as soon as they reach the {role.title.toLowerCase()} stage.
          </EmptyState>
        ) : (
          <EmptyState icon={SearchX} title="No requests match these filters" action={<Button onClick={clearFilters}>Clear filters</Button>} />
        )
      ) : (
        <>
          {/* Wide screens */}
          <div className="hidden overflow-x-auto md:block">
            <table className="data-table">
              <thead>
                <tr>
                  <th className="w-10">
                    <Checkbox checked={allSelected} indeterminate={someSelected} onChange={toggleAll} label="Select all matching requests" />
                  </th>
                  <th>Student</th>
                  <th>Department</th>
                  <th>Leave period</th>
                  <th className="hidden xl:table-cell">Reason</th>
                  <th>Submitted</th>
                  <th className="w-24 text-right">
                    <span className="sr-only">Open</span>
                  </th>
                </tr>
              </thead>
              <tbody>
                {pageRows.map((r) => (
                  <tr
                    key={r.id}
                    onClick={() => onOpen(r.id)}
                    className={`cursor-pointer ${selected.has(r.id) ? "!bg-[var(--color-accent-soft)]" : ""}`}
                  >
                    <td>
                      <Checkbox checked={selected.has(r.id)} onChange={() => toggle(r.id)} label={`Select ${r.name}`} />
                    </td>
                    <td>
                      <p className="text-[13.5px] font-semibold text-[var(--theme-text-primary)]">{r.name || "—"}</p>
                      <p className="tnum text-[12px] text-[var(--theme-text-faint)]">{r.registerNo}</p>
                      {r.autoApprovedBy?.length > 0 && <span className="block text-xs font-semibold text-emerald-700 dark:text-emerald-400">Auto-approved by {r.autoApprovedBy.join(" and ")}</span>}
                    </td>
                    <td>
                      <p className="text-[13px] text-[var(--theme-text-primary)]">{r.department || "—"}</p>
                      <p className="text-[12px] text-[var(--theme-text-faint)]">
                        {yearLabel(r.yearNum)}
                        {r.gender ? ` · ${r.gender === "MALE" ? "M" : r.gender === "FEMALE" ? "F" : r.gender}` : ""}
                      </p>
                    </td>
                    <td>
                      <LeaveCell r={r} />
                    </td>
                    <td className="hidden max-w-[280px] xl:table-cell">
                      <p className="truncate text-[13px] text-[var(--theme-text-secondary)]" title={r.reason}>
                        {r.reason || "—"}
                      </p>
                    </td>
                    <td>
                      <span className="whitespace-nowrap text-[12.5px] text-[var(--theme-text-secondary)]">{formatRelative(r.submittedAt) || "—"}</span>
                    </td>
                    <td className="text-right">
                      <button
                        type="button"
                        onClick={(e) => {
                          e.stopPropagation();
                          onOpen(r.id);
                        }}
                        className="btn btn-secondary btn-sm"
                      >
                        Review
                      </button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>

          {/* Phones */}
          <div className="md:hidden">
            <div className="flex items-center gap-3 border-b border-[var(--theme-border)] px-4 py-2.5">
              <Checkbox checked={allSelected} indeterminate={someSelected} onChange={toggleAll} label="Select all matching requests" />
              <span className="text-[12.5px] text-[var(--theme-text-secondary)]">Select all</span>
            </div>
            <ul className="divide-y divide-[var(--theme-border)]">
              {pageRows.map((r) => {
                const days = daysBetween(r.leaveDate, r.arrivalDate);
                return (
                  <li key={r.id} className={`flex items-start gap-3 px-4 py-3.5 ${selected.has(r.id) ? "bg-[var(--color-accent-soft)]" : ""}`}>
                    <div className="pt-0.5">
                      <Checkbox checked={selected.has(r.id)} onChange={() => toggle(r.id)} label={`Select ${r.name}`} />
                    </div>
                    <button type="button" onClick={() => onOpen(r.id)} className="flex min-w-0 flex-1 items-start gap-2 text-left">
                      <span className="min-w-0 flex-1">
                        <span className="flex items-baseline justify-between gap-2">
                          <span className="truncate text-[14px] font-semibold text-[var(--theme-text-primary)]">{r.name || "—"}</span>
                          <span className="shrink-0 text-[12px] text-[var(--theme-text-faint)]">{formatRelative(r.submittedAt)}</span>
                        </span>
                        <span className="tnum block text-[12.5px] text-[var(--theme-text-secondary)]">
                          {r.registerNo} · {r.department} · {yearLabel(r.yearNum)}
                      {r.autoApprovedBy?.length > 0 && <span className="block text-xs font-semibold text-emerald-700 dark:text-emerald-400">Auto-approved by {r.autoApprovedBy.join(" and ")}</span>}
                        </span>
                        <span className="tnum mt-1.5 block text-[13px] text-[var(--theme-text-primary)]">
                          {formatDate(r.leaveDate, { year: false })} – {formatDate(r.arrivalDate, { year: false })}
                          {days != null && <span className="text-[var(--theme-text-faint)]"> · {days} {days === 1 ? "day" : "days"}</span>}
                        </span>
                        {r.reason && <span className="mt-1 line-clamp-2 block text-[12.5px] text-[var(--theme-text-secondary)]">{r.reason}</span>}
                      </span>
                      <ChevronRight size={16} className="mt-1 shrink-0 text-[var(--theme-text-faint)]" aria-hidden="true" />
                    </button>
                  </li>
                );
              })}
            </ul>
          </div>

          <Pagination page={page} pageCount={pageCount} total={rows.length} pageSize={pageSize} onPage={setPage} onPageSize={setPageSize} />
        </>
      )}
    </div>
  );
}
