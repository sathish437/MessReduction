import { X, ArrowUp, ArrowDown, ArrowUpDown } from "lucide-react";
import React, { useEffect, useState, useCallback } from 'react';
import { createPortal } from 'react-dom';
import { motion } from 'framer-motion';
import { MdSearch, MdPeople, MdVisibility } from 'react-icons/md';
import apiClient from './api/apiClient';
import { getActiveDepartments } from './api/departmentService';
import { useDebounce } from './hooks/useDebounce';
import Toast from './components/Toast';
import MonthGroups from './ui/MonthGroups';
import { errorMessage, formatDate, formatDateTime, hostelLabel, monthSummary, statusMeta, yearLabel } from './lib/requests';

const SORTABLE_COLUMNS = [
  { key: 'registerNo', label: 'Reg no' },
  { key: 'name', label: 'Name' },
  { key: 'department', label: 'Dept' },
  { key: 'currentYear', label: 'Year' }
];

const COLUMN_COUNT = 8;

/** One request with everyone who decided it, by name and role. */
function RequestRow({ request: r }) {
  const meta = statusMeta(r.currentStatus);
  const counted = r.currentStatus === 'Approved' && !r.deletedByStudent;
  return (
    <li className="px-5 py-4">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <p className="tnum text-[13.5px] font-semibold text-[var(--theme-text-primary)]">
          {formatDate(r.leaveDate)} – {formatDate(r.arrivalDate)}
        </p>
        <span className="flex flex-wrap gap-1.5">
          <span className={`badge badge-${meta.tone}`}>{meta.label}</span>
          {r.deletedByStudent && <span className="badge badge-neutral">Deleted by student</span>}
        </span>
      </div>
      <p className="mt-1 break-words text-[12.5px] text-[var(--theme-text-secondary)]">
        {[counted && `${r.totalHolidays ?? 0} reduced days${r.monthWiseHolidays ? ` (${r.monthWiseHolidays})` : ''}`, r.reason].filter(Boolean).join(' · ')}
      </p>
      {r.decisions?.length > 0 && (
        <ul className="mt-2 space-y-1 text-[12.5px] text-[var(--theme-text-primary)]">
          {r.decisions.map((d, i) => (
            <li key={i} className="break-words">
              <span className={d.action === 'Rejected' ? 'font-medium text-[var(--color-danger)]' : 'font-medium text-[var(--color-success)]'}>
                {d.auto ? 'Auto-approved, set by' : `${d.action} by`}
              </span>{' '}
              {d.by}
              <span className="tnum text-[var(--theme-text-faint)]"> · {formatDateTime(d.at)}</span>
              {d.reason && <span className="block text-[var(--theme-text-secondary)]">Reason: {d.reason}</span>}
            </li>
          ))}
        </ul>
      )}
    </li>
  );
}

const AdminStudents = () => {
  const [students, setStudents] = useState([]);
  const [loading, setLoading] = useState(true);
  const [page, setPage] = useState(0);
  const [size, setSize] = useState(10);
  const [search, setSearch] = useState('');
  const debouncedSearch = useDebounce(search, 300);
  const [selectedDept, setSelectedDept] = useState('');
  const [selectedGender, setSelectedGender] = useState('');
  const [selectedYear, setSelectedYear] = useState('');
  const [totalPages, setTotalPages] = useState(0);
  const [sortBy, setSortBy] = useState('studentId');
  const [sortDir, setSortDir] = useState('desc');
  const [activeDepts, setActiveDepts] = useState([]);

  // Details: one student's requests
  const [selectedStudent, setSelectedStudent] = useState(null);
  const [history, setHistory] = useState([]);
  const [historyLoading, setHistoryLoading] = useState(false);
  const [historyError, setHistoryError] = useState('');

  const [toast, setToast] = useState(null);
  const showToast = (message, type = 'success') => {
    setToast({ message, type });
    setTimeout(() => setToast(null), 4000);
  };

  useEffect(() => {
    getActiveDepartments().then(depts => {
      if (Array.isArray(depts)) {
        setActiveDepts(depts);
      }
    });
  }, []);

  const handleSort = (key) => {
    if (sortBy === key) {
      setSortDir(sortDir === 'asc' ? 'desc' : 'asc');
    } else {
      setSortBy(key);
      setSortDir('asc');
    }
    setPage(0);
  };

  const fetchStudents = useCallback(async () => {
    setLoading(true);
    try {
      const params = new URLSearchParams({ page, size, sortBy, sortDir });
      if (debouncedSearch) params.append('search', debouncedSearch);
      if (selectedDept) params.append('department', selectedDept);
      if (selectedGender) params.append('gender', selectedGender);
      if (selectedYear) params.append('year', selectedYear);

      const res = await apiClient.get(`/api/admin/students?${params.toString()}`);
      setStudents(res.data.content || []);
      setTotalPages(res.data.totalPages || 0);
    } catch (error) {
      showToast(errorMessage(error, 'Students could not be loaded.'), 'error');
    } finally {
      setLoading(false);
    }
  }, [page, size, debouncedSearch, selectedDept, selectedGender, selectedYear, sortBy, sortDir]);

  useEffect(() => {
    fetchStudents();
  }, [fetchStudents]);

  const openDetails = async (student) => {
    setSelectedStudent(student);
    setHistory([]);
    setHistoryError('');
    setHistoryLoading(true);
    try {
      const res = await apiClient.get(`/api/admin/students/${student.studentId}/reductions`);
      setHistory(Array.isArray(res.data) ? res.data : []);
    } catch (error) {
      setHistoryError(errorMessage(error, 'Requests could not be loaded.'));
    } finally {
      setHistoryLoading(false);
    }
  };

  const closeDetails = () => setSelectedStudent(null);

  return (
    <div className="flex flex-col h-full space-y-4 min-w-0 w-full relative">
      <Toast toast={toast} onClose={() => setToast(null)} />

      <div className="flex flex-col gap-3 sm:flex-row sm:items-end sm:justify-between">
        <div>
          <h1 className="page-title">Student reductions</h1>
          <p className="page-subtitle">
            Each student's mess reductions. Counts and days include approved requests only. This page is read-only; changes are made in GCES Office.
          </p>
        </div>
      </div>

      {/* Filters */}
      <div className="panel p-4">
        <div className="flex flex-col gap-3 lg:flex-row lg:items-center">
          <div className="field-shell flex-1 lg:max-w-sm">
            <MdSearch size={16} style={{ color: 'var(--theme-text-faint)' }} />
            <input
              type="text"
              placeholder="Search name or register no"
              aria-label="Search students"
              className="w-full flex-1 bg-transparent text-[13px] font-medium focus:outline-none"
              value={search}
              onChange={(e) => { setSearch(e.target.value); setPage(0); }}
            />
          </div>

          <div className="grid grid-cols-1 gap-2 sm:grid-cols-2 lg:ml-auto lg:grid-cols-3">
            <label className="sr-only" htmlFor="student-dept-filter">Department</label>
            <select
              id="student-dept-filter"
              value={selectedDept}
              onChange={(e) => { setSelectedDept(e.target.value); setPage(0); }}
              className="h-9 min-h-0 py-0 text-[12px] font-medium"
            >
              <option value="">All departments</option>
              {activeDepts.map(d => (
                <option key={d.id} value={d.departmentCode}>{d.departmentCode}</option>
              ))}
            </select>

            <label className="sr-only" htmlFor="student-gender-filter">Hostel</label>
            <select
              id="student-gender-filter"
              value={selectedGender}
              onChange={(e) => { setSelectedGender(e.target.value); setPage(0); }}
              className="h-9 min-h-0 py-0 text-[12px] font-medium"
            >
              <option value="">Both hostels</option>
              <option value="MALE">Boys hostel</option>
              <option value="FEMALE">Girls hostel</option>
            </select>

            <label className="sr-only" htmlFor="student-year-filter">Year</label>
            <select
              id="student-year-filter"
              value={selectedYear}
              onChange={(e) => { setSelectedYear(e.target.value); setPage(0); }}
              className="h-9 min-h-0 py-0 text-[12px] font-medium"
            >
              <option value="">All years</option>
              <option value="1">1st year</option>
              <option value="2">2nd year</option>
              <option value="3">3rd year</option>
              <option value="4">4th year</option>
            </select>
          </div>
        </div>
      </div>

      {/* Table */}
      <div className="panel overflow-hidden">
        <div className="select-none overflow-x-auto">
          <table className="data-table min-w-[900px]">
            <thead>
              <tr>
                {SORTABLE_COLUMNS.map(col => (
                  <th
                    key={col.key}
                    className="cursor-pointer select-none transition-colors hover:text-[var(--theme-text-primary)]"
                    onClick={() => handleSort(col.key)}
                    aria-sort={sortBy === col.key ? (sortDir === 'asc' ? 'ascending' : 'descending') : 'none'}
                  >
                    {col.label}{' '}
                    <span className="text-[10px] text-[var(--theme-text-faint)]">
                      {sortBy === col.key
                        ? (sortDir === 'asc' ? <ArrowUp size={12} className="inline" aria-hidden="true" /> : <ArrowDown size={12} className="inline" aria-hidden="true" />)
                        : <ArrowUpDown size={12} className="inline" aria-hidden="true" />}
                    </span>
                  </th>
                ))}
                <th>Hostel</th>
                <th className="text-right">Reductions</th>
                <th className="text-right">Reduced days</th>
                <th className="text-center">Details</th>
              </tr>
            </thead>
            <tbody>
              {loading ? (
                Array.from({ length: 6 }).map((_, i) => (
                  <tr key={i}>
                    <td colSpan={COLUMN_COUNT}>
                      <div className="skeleton my-1.5 h-9 w-full" />
                    </td>
                  </tr>
                ))
              ) : students.length === 0 ? (
                <tr>
                  <td colSpan={COLUMN_COUNT}>
                    <div className="empty-state">
                      <div className="empty-state-icon">
                        <MdPeople size={20} style={{ color: 'var(--color-accent)' }} />
                      </div>
                      <h3 className="text-[14px] font-semibold text-[var(--theme-text-primary)]">No students found</h3>
                      <p className="max-w-xs text-xs text-[var(--theme-text-secondary)]">
                        No students match these filters. Try a different department, year or search.
                      </p>
                    </div>
                  </td>
                </tr>
              ) : (
                students.map((student) => (
                  <tr key={student.studentId}>
                    <td className="whitespace-nowrap">
                      <span className="font-mono text-[11.5px] font-medium text-[var(--theme-text-secondary)]">{student.registerNo}</span>
                    </td>
                    <td>
                      <p className="truncate text-[13px] font-semibold text-[var(--theme-text-primary)]">{student.name}</p>
                    </td>
                    <td>
                      <span className="badge badge-neutral">{student.department || '—'}</span>
                    </td>
                    <td className="whitespace-nowrap text-[12px] font-medium text-[var(--theme-text-secondary)]">
                      {yearLabel(student.currentYear)}
                    </td>
                    <td className="whitespace-nowrap text-[12px] text-[var(--theme-text-secondary)]">
                      {hostelLabel(student.gender) || '—'}
                    </td>
                    <td className="tnum text-right text-[13px] font-semibold text-[var(--theme-text-primary)]">
                      {student.approvedReductions ?? 0}
                    </td>
                    <td className="tnum text-right text-[13px] font-semibold text-[var(--theme-text-primary)]">
                      {student.reducedDays ?? 0}
                    </td>
                    <td>
                      <div className="flex items-center justify-center">
                        <button
                          onClick={() => openDetails(student)}
                          className="flex h-7 w-7 items-center justify-center rounded-[6px] border transition-colors"
                          style={{ background: 'var(--color-accent-soft)', borderColor: 'var(--color-accent-border)', color: 'var(--color-accent)' }}
                          title="View requests"
                          aria-label={`View requests of ${student.name}`}
                        >
                          <MdVisibility size={15} />
                        </button>
                      </div>
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>

        {/* Pagination */}
        <div className="flex flex-col items-center justify-between gap-3 border-t border-[var(--theme-border)] bg-[var(--theme-card)] px-4 py-3 sm:flex-row">
          <div className="flex items-center gap-2 text-[11.5px] text-[var(--theme-text-secondary)]">
            <span>Rows per page</span>
            <select
              className="h-8 min-h-0 py-0 text-[12px] font-medium"
              style={{ width: 'auto' }}
              value={size}
              onChange={(e) => { setSize(Number(e.target.value)); setPage(0); }}
              aria-label="Rows per page"
            >
              <option value={10}>10</option>
              <option value={25}>25</option>
              <option value={50}>50</option>
              <option value={100}>100</option>
            </select>
          </div>
          <div className="flex items-center gap-2">
            <button className="btn btn-secondary h-8 px-3 text-[12px]" onClick={() => setPage(Math.max(0, page - 1))} disabled={page === 0}>
              Previous
            </button>
            <span className="text-[11.5px] font-medium text-[var(--theme-text-secondary)]">
              Page <span className="font-semibold text-[var(--theme-text-primary)]">{page + 1}</span> of {Math.max(1, totalPages)}
            </span>
            <button className="btn btn-secondary h-8 px-3 text-[12px]" onClick={() => setPage(page + 1)} disabled={page >= totalPages - 1}>
              Next
            </button>
          </div>
        </div>
      </div>

      {/* Details: the student's requests. In the body, above the side menu and the top bar. */}
      {selectedStudent && createPortal(
        <div className="fixed inset-0 z-50 flex items-center justify-center p-4">
          <div
            className="absolute inset-0 backdrop-blur-[2px]"
            style={{ background: 'rgba(11, 23, 40, 0.55)' }}
            onClick={closeDetails}
          />
          <motion.div
            initial={{ opacity: 0, scale: 0.97, y: 10 }}
            animate={{ opacity: 1, scale: 1, y: 0 }}
            transition={{ duration: 0.2, ease: [0.22, 1, 0.36, 1] }}
            role="dialog"
            aria-modal="true"
            aria-labelledby="student-history-title"
            className="relative flex max-h-[90vh] w-full max-w-4xl flex-col overflow-hidden rounded-[var(--radius-lg)]"
            style={{
              background: 'var(--theme-card)',
              border: '1px solid var(--theme-border)',
              boxShadow: 'var(--shadow-modal)'
            }}
          >
            <div className="flex items-start justify-between gap-3 border-b border-[var(--theme-border)] px-6 py-4">
              <div className="min-w-0">
                <h3 id="student-history-title" className="text-[15px] font-semibold text-[var(--theme-text-primary)]">
                  {selectedStudent.name}
                </h3>
                <p className="mt-0.5 text-xs text-[var(--theme-text-secondary)]">
                  {[selectedStudent.registerNo, selectedStudent.department, yearLabel(selectedStudent.currentYear), hostelLabel(selectedStudent.gender)]
                    .filter(Boolean).join(' · ')}
                </p>
                <p className="mt-1 text-xs font-medium text-[var(--theme-text-primary)]">
                  {selectedStudent.approvedReductions ?? 0} approved {(selectedStudent.approvedReductions ?? 0) === 1 ? 'reduction' : 'reductions'}, {selectedStudent.reducedDays ?? 0} reduced days
                </p>
              </div>
              <button
                onClick={closeDetails}
                aria-label="Close"
                className="rounded-[var(--radius-sm)] p-1.5 text-[var(--theme-text-faint)] transition-colors hover:bg-[var(--theme-bg-soft)] hover:text-[var(--theme-text-primary)]"
              >
                <X size={16} aria-hidden="true" />
              </button>
            </div>

            <div className="flex-1 overflow-y-auto px-6 py-5">
              {historyLoading ? (
                <div className="space-y-2" aria-busy="true">
                  <div className="skeleton h-9 w-full" />
                  <div className="skeleton h-9 w-full" />
                </div>
              ) : historyError ? (
                <p role="alert" className="text-[13px] text-[var(--color-danger)]">{historyError}</p>
              ) : history.length === 0 ? (
                <p className="text-[13px] text-[var(--theme-text-secondary)]">This student has no mess reduction requests.</p>
              ) : (
                <div className="overflow-hidden rounded-[var(--radius-md)] border border-[var(--theme-border)]">
                  <MonthGroups items={history} dateOf={(r) => r.leaveDate} summary={monthSummary}>
                    {(list) => (
                      <ul className="divide-y divide-[var(--theme-border)]">
                        {list.map((r) => <RequestRow key={r.formId} request={r} />)}
                      </ul>
                    )}
                  </MonthGroups>
                </div>
              )}
              {history.length > 0 && (
                <p className="mt-3 text-[11.5px] text-[var(--theme-text-secondary)]">
                  A leave is listed in the month it starts. Reduced days are shown for approved requests only. The leaving day and the arrival day are always billed.
                </p>
              )}
            </div>

            <div
              className="flex justify-end px-6 py-3.5"
              style={{ borderTop: '1px solid var(--theme-border)', background: 'var(--theme-card-muted)' }}
            >
              <button onClick={closeDetails} className="btn btn-secondary">
                Close
              </button>
            </div>
          </motion.div>
        </div>,
        document.body
      )}
    </div>
  );
};

export default AdminStudents;
