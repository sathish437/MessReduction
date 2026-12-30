import { useEffect, useMemo, useRef, useState } from "react";
import { Download, Eye, FileSpreadsheet, Printer, RotateCcw } from "lucide-react";
import apiClient from "../api/apiClient";
import MultiSelect from "../MultiSelect";
import { Button, Card, EmptyState, Field, Notice, Segmented, Skeleton } from "../ui/kit";
import { RECENT_MONTHS, monthLabel, monthRange } from "../lib/months";
import { errorMessage, formatDate, hostelLabel, yearLabel } from "../lib/requests";

const YEAR_OPTIONS = [
  { value: "1", label: "1st year" },
  { value: "2", label: "2nd year" },
  { value: "3", label: "3rd year" },
  { value: "4", label: "4th year" },
];

const HOSTEL_OPTIONS = [
  { value: "", label: "Both" },
  { value: "MALE", label: "Boys" },
  { value: "FEMALE", label: "Girls" },
];

const chosen = (list) => (list.includes("ALL") ? [] : list);

/** Both the preview and the Excel file are asked for with these, so they always match. */
function toParams({ from, to, hostel, depts, years }) {
  const p = new URLSearchParams();
  if (from) p.set("from", from);
  if (to) p.set("to", to);
  if (hostel) p.set("hostel", hostel);
  if (chosen(depts).length) p.set("departments", chosen(depts).join(","));
  if (chosen(years).length) p.set("years", chosen(years).join(","));
  return p.toString();
}

function describe({ hostel, depts, years }) {
  return [
    hostelLabel(hostel) || "Both hostels",
    chosen(depts).length ? chosen(depts).join(", ") : "All departments",
    chosen(years).length ? chosen(years).map(yearLabel).join(", ") : "All years",
  ].join(" · ");
}

/** Who approved a stage last: name with role. */
function approver(r, stage) {
  const d = r.decisions?.findLast((x) => x.stage === stage && x.action === "Approved");
  return d ? `${d.by}${d.auto ? " (auto-approval)" : ""}` : null;
}

/** Approved reductions: choose what to list, check the preview, then download or print it. */
export default function OfficeReports({ departments, notify }) {
  const [filters, setFilters] = useState(() => ({ ...monthRange(RECENT_MONTHS[0]), hostel: "", depts: [], years: [] }));
  const [preview, setPreview] = useState(null); // { rows, filters }
  const [loading, setLoading] = useState(false);
  const [downloading, setDownloading] = useState(false);
  const [error, setError] = useState(null);
  const { from, to, hostel, depts, years } = filters;
  const edit = (patch) => setFilters((f) => ({ ...f, ...patch }));
  const rangeInvalid = from && to && from > to;
  const month = RECENT_MONTHS.find((m) => monthRange(m).from === from && monthRange(m).to === to) || "";
  const rows = preview?.rows ?? null;
  const list = useRef(null);
  // On a phone the list is below the choices, out of sight.
  useEffect(() => { if (preview) list.current?.scrollIntoView({ behavior: "smooth", block: "nearest" }); }, [preview]);
  const shown = preview?.filters;
  const changed = preview && toParams(filters) !== toParams(shown);

  const showPreview = async () => {
    if (loading || rangeInvalid) return;
    setLoading(true);
    setError(null);
    try {
      const res = await apiClient.get(`/api/hostelStaff/staff/office/report-data?${toParams(filters)}`);
      setPreview({ rows: Array.isArray(res.data) ? res.data : [], filters });
    } catch (err) {
      setError(errorMessage(err, "The preview could not be loaded."));
    } finally {
      setLoading(false);
    }
  };

  const download = async () => {
    setDownloading(true);
    try {
      const response = await apiClient.get(`/api/hostelStaff/staff/office/download-report?${toParams(shown)}`, { responseType: "blob" });
      const blob = new Blob([response.data], { type: "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" });
      const url = window.URL.createObjectURL(blob);
      const link = document.createElement("a");
      link.href = url;
      const which = { MALE: "boys_", FEMALE: "girls_" }[shown.hostel] || "";
      link.setAttribute("download", `mess_reduction_report_${which}${shown.from || "start"}_to_${shown.to || "end"}.xlsx`);
      document.body.appendChild(link);
      link.click();
      link.remove();
      window.URL.revokeObjectURL(url);
      notify("Excel report downloaded.", "success");
    } catch (err) {
      notify(errorMessage(err, "The Excel report could not be downloaded."), "error");
    } finally {
      setDownloading(false);
    }
  };

  const totalDays = useMemo(() => (rows || []).reduce((sum, r) => sum + (Number(r.totalHolidays) || 0), 0), [rows]);

  return (
    <div className="space-y-5">
      <Card title="1. Choose" description="Approved reductions whose leave starts within the dates." className="no-print">
        <div className="grid grid-cols-1 gap-4 p-4 sm:grid-cols-2 sm:p-5 lg:grid-cols-3">
          <div>
            <span className="field-label">Hostel</span>
            <Segmented label="Hostel" value={hostel} onChange={(v) => edit({ hostel: v })} options={HOSTEL_OPTIONS} />
          </div>
          <Field label="Month">
            {(p) => (
              <select {...p} value={month} onChange={(e) => e.target.value && edit(monthRange(e.target.value))} className="w-full">
                <option value="">Other dates</option>
                {RECENT_MONTHS.map((m) => <option key={m} value={m}>{monthLabel(m)}</option>)}
              </select>
            )}
          </Field>
          <div className="grid grid-cols-2 gap-3">
            <Field label="From" error={rangeInvalid ? "Must be on or before the end date." : null}>
              {(p) => <input {...p} type="date" value={from} max={to || undefined} onChange={(e) => edit({ from: e.target.value })} className="w-full min-w-0" />}
            </Field>
            <Field label="To">
              {(p) => <input {...p} type="date" value={to} min={from || undefined} onChange={(e) => edit({ to: e.target.value })} className="w-full min-w-0" />}
            </Field>
          </div>
          <div>
            <span className="field-label">Departments</span>
            <MultiSelect
              options={departments.map((d) => ({ value: d, label: d }))}
              value={depts}
              onChange={(v) => edit({ depts: v })}
              placeholder="All departments"
              allOptionLabel="All departments"
            />
          </div>
          <div>
            <span className="field-label">Years</span>
            <MultiSelect options={YEAR_OPTIONS} value={years} onChange={(v) => edit({ years: v })} placeholder="All years" allOptionLabel="All years" />
          </div>
          <div className="flex items-end">
            <Button variant="primary" icon={Eye} onClick={showPreview} loading={loading} disabled={rangeInvalid} className="w-full">
              Preview
            </Button>
          </div>
        </div>
      </Card>

      {error && (
        <Notice tone="danger" title="Preview failed" action={<Button size="sm" onClick={showPreview}>Try again</Button>}>
          {error}
        </Notice>
      )}

      {loading && rows === null ? (
        <div className="panel space-y-3 p-5">
          {Array.from({ length: 5 }).map((_, i) => (
            <Skeleton key={i} className="h-10 w-full" />
          ))}
        </div>
      ) : rows === null ? (
        <div className="panel">
          <EmptyState icon={FileSpreadsheet} title="2. Preview, then download">
            Choose the hostel and the month and press Preview. When the list is right, download it as Excel or print it.
          </EmptyState>
        </div>
      ) : (
        <section ref={list} className="panel print-area scroll-mb-24 scroll-mt-20 overflow-clip">
          <div className="hidden px-2 pb-4 pt-2 text-center text-black print:block">
            <p className="text-lg font-bold">Mess Reduction Report</p>
            <p className="text-sm">
              {formatDate(shown.from)} to {formatDate(shown.to)}. {describe(shown)}
            </p>
          </div>
          <div className="panel-header no-print">
            <div>
              <h2 className="panel-title">
                {rows.length} approved {rows.length === 1 ? "reduction" : "reductions"}
              </h2>
              <p className="panel-subtitle tnum">
                {describe(shown)} · {formatDate(shown.from)} – {formatDate(shown.to)} · {totalDays} reduction days in total
              </p>
            </div>
            <div className="flex flex-wrap gap-2">
              <Button size="sm" icon={Printer} onClick={() => window.print()} disabled={rows.length === 0 || changed}>
                Print
              </Button>
              <Button size="sm" variant="primary" icon={Download} onClick={download} loading={downloading} disabled={rows.length === 0 || changed}>
                Download Excel
              </Button>
            </div>
          </div>
          {changed && (
            <p role="status" className="no-print border-b border-[var(--theme-border)] bg-[var(--color-warning-soft)] px-5 py-2.5 text-[13px] text-[var(--color-warning)]">
              You changed the choices above. Press Preview to update this list.
            </p>
          )}
          {rows.length === 0 ? (
            <EmptyState icon={RotateCcw} title="No approved reductions in this period" action={<Button onClick={showPreview}>Refresh</Button>}>
              Try a wider date range or fewer filters.
            </EmptyState>
          ) : (
            <div className="overflow-x-auto">
              <table className="data-table min-w-[960px]">
                <thead>
                  <tr>
                    <th>Student</th>
                    <th>Department</th>
                    <th>Hostel</th>
                    <th>Leave</th>
                    <th>Return</th>
                    <th className="text-right">Days</th>
                    <th>By month</th>
                    <th>Approved by</th>
                  </tr>
                </thead>
                <tbody>
                  {rows.map((r) => (
                    <tr key={r.formId}>
                      <td>
                        <p className="text-[13.5px] font-semibold text-[var(--theme-text-primary)]">{r.name}</p>
                        <p className="tnum text-[12px] text-[var(--theme-text-faint)]">{r.registerNo}</p>
                      </td>
                      <td>
                        {r.department || "—"}
                        <span className="block text-[12px] text-[var(--theme-text-faint)]">{yearLabel(r.year)}</span>
                      </td>
                      <td className="whitespace-nowrap">{hostelLabel(r.gender) || "—"}</td>
                      <td className="tnum whitespace-nowrap">{formatDate(r.leaveDate)}</td>
                      <td className="tnum whitespace-nowrap">{formatDate(r.arrivalDate)}</td>
                      <td className="tnum text-right font-semibold text-[var(--theme-text-primary)]">{r.totalHolidays ?? "—"}</td>
                      <td className="whitespace-nowrap text-[12.5px]">{r.monthWiseHolidays || "—"}</td>
                      <td className="min-w-[220px] text-[12.5px]">
                        {["DeputyWarden", "Warden", "Office"].map((s) => approver(r, s)).filter(Boolean).map((who, i) => <span key={i} className="block">{who}</span>)}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </section>
      )}
    </div>
  );
}
