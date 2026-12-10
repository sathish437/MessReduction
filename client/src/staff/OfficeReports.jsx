import { useMemo, useState } from "react";
import { Download, FileSpreadsheet, Printer, RotateCcw } from "lucide-react";
import apiClient from "../api/apiClient";
import MultiSelect from "../MultiSelect";
import { Button, Card, EmptyState, Field, Notice, Skeleton } from "../ui/kit";
import { isoDate, errorMessage, formatDate, genderLabel, parseActor, todayIso, yearLabel, yearNumber } from "../lib/requests";

const YEAR_OPTIONS = [
  { value: "1", label: "1st year" },
  { value: "2", label: "2nd year" },
  { value: "3", label: "3rd year" },
  { value: "4", label: "4th year" },
];

function monthAgoIso() {
  const d = new Date();
  d.setMonth(d.getMonth() - 1);
  return isoDate(d);
}

/** Approved reductions for a period, with print and Excel export. */
export default function OfficeReports({ departments, notify }) {
  const [from, setFrom] = useState(monthAgoIso);
  const [to, setTo] = useState(todayIso);
  const [depts, setDepts] = useState([]);
  const [years, setYears] = useState([]);
  const [rows, setRows] = useState(null);
  const [loading, setLoading] = useState(false);
  const [downloading, setDownloading] = useState(false);
  const [error, setError] = useState(null);
  const rangeInvalid = from && to && from > to;

  const generate = async () => {
    if (loading || rangeInvalid) return;
    setLoading(true);
    setError(null);
    try {
      const res = await apiClient.get(`/api/hostelStaff/staff/office/report-data?t=${Date.now()}`);
      const data = (Array.isArray(res.data) ? res.data : []).filter((r) => {
        const okDate = (!from || r.leaveDate >= from) && (!to || r.leaveDate <= to);
        const okDept = depts.length === 0 || depts.includes("ALL") || depts.includes(r.department);
        const okYear = years.length === 0 || years.includes("ALL") || years.includes(String(yearNumber(r.year)));
        return okDate && okDept && okYear;
      });
      setRows(data);
    } catch (err) {
      setError(errorMessage(err, "The report could not be generated."));
    } finally {
      setLoading(false);
    }
  };

  const download = async () => {
    setDownloading(true);
    try {
      const response = await apiClient.get("/api/hostelStaff/staff/office/download-report", { responseType: "blob" });
      const blob = new Blob([response.data], { type: "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" });
      const url = window.URL.createObjectURL(blob);
      const link = document.createElement("a");
      link.href = url;
      link.setAttribute("download", `mess_reduction_report_${from || "start"}_to_${to || "end"}.xlsx`);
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
      <Card title="Report criteria" description="Approved reductions whose leave starts within the period." className="no-print">
        <div className="grid grid-cols-1 gap-4 p-4 sm:grid-cols-2 sm:p-5 xl:grid-cols-[1fr_1fr_1.3fr_1.3fr_auto] xl:items-end">
          <Field label="From" error={rangeInvalid ? "Must be on or before the end date." : null}>
            {(p) => <input {...p} type="date" value={from} max={to || undefined} onChange={(e) => setFrom(e.target.value)} className="w-full" />}
          </Field>
          <Field label="To">
            {(p) => <input {...p} type="date" value={to} min={from || undefined} onChange={(e) => setTo(e.target.value)} className="w-full" />}
          </Field>
          <div>
            <span className="field-label">Departments</span>
            <MultiSelect
              options={departments.map((d) => ({ value: d, label: d }))}
              value={depts}
              onChange={setDepts}
              placeholder="All departments"
              allOptionLabel="All departments"
            />
          </div>
          <div>
            <span className="field-label">Years</span>
            <MultiSelect options={YEAR_OPTIONS} value={years} onChange={setYears} placeholder="All years" allOptionLabel="All years" />
          </div>
          <Button variant="primary" onClick={generate} loading={loading} disabled={rangeInvalid} className="sm:col-span-2 xl:col-span-1">
            Generate report
          </Button>
        </div>
      </Card>

      {error && (
        <Notice tone="danger" title="Report failed" action={<Button size="sm" onClick={generate}>Try again</Button>}>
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
          <EmptyState icon={FileSpreadsheet} title="Choose a period and generate the report">
            The report lists every approved reduction with the days counted for each student.
          </EmptyState>
        </div>
      ) : (
        <section className="panel print-area overflow-clip">
          <div className="hidden px-2 pb-4 pt-2 text-center text-black print:block">
            <p className="text-lg font-bold">Mess Reduction Report</p>
            <p className="text-sm">
              {formatDate(from)} to {formatDate(to)}
            </p>
          </div>
          <div className="panel-header no-print">
            <div>
              <h2 className="panel-title">
                {rows.length} approved {rows.length === 1 ? "reduction" : "reductions"}
              </h2>
              <p className="panel-subtitle tnum">
                {formatDate(from)} – {formatDate(to)} · {totalDays} reduction days in total
              </p>
            </div>
            <div className="flex flex-wrap gap-2">
              <Button size="sm" icon={Printer} onClick={() => window.print()} disabled={rows.length === 0}>
                Print
              </Button>
              <Button size="sm" icon={Download} onClick={download} loading={downloading}>
                Download Excel
              </Button>
            </div>
          </div>
          <p className="no-print border-b border-[var(--theme-border)] px-5 py-2 text-[12px] text-[var(--theme-text-faint)]">
            The Excel file is produced by the server and contains every approved record, not only this selection.
          </p>
          {rows.length === 0 ? (
            <EmptyState icon={RotateCcw} title="No approved reductions in this period" action={<Button onClick={generate}>Refresh</Button>}>
              Try a wider date range or fewer filters.
            </EmptyState>
          ) : (
            <div className="overflow-x-auto">
              <table className="data-table min-w-[960px]">
                <thead>
                  <tr>
                    <th>Student</th>
                    <th>Department</th>
                    <th>Gender</th>
                    <th>Leave</th>
                    <th>Return</th>
                    <th className="text-right">Days</th>
                    <th>By month</th>
                    <th>Deputy warden</th>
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
                      <td>{genderLabel(r.gender)}</td>
                      <td className="tnum whitespace-nowrap">{formatDate(r.leaveDate)}</td>
                      <td className="tnum whitespace-nowrap">{formatDate(r.arrivalDate)}</td>
                      <td className="tnum text-right font-semibold text-[var(--theme-text-primary)]">{r.totalHolidays ?? "—"}</td>
                      <td className="whitespace-nowrap text-[12.5px]">{r.monthWiseHolidays || "—"}</td>
                      <td className="text-[12.5px]">{parseActor(r.assignedDeputyWarden)?.name || r.assignedDeputyWarden || "—"}</td>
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
