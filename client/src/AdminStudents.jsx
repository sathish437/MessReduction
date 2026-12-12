import { X, ArrowUp, ArrowDown, ArrowUpDown } from "lucide-react";
import React, { useEffect, useState, useCallback, useRef } from 'react';
import { motion, AnimatePresence } from 'framer-motion';
import {
  MdSearch, MdPeople, MdVisibility
} from 'react-icons/md';
import apiClient from './api/apiClient';
import { getActiveDepartments } from './api/departmentService';
import { useDebounce } from './hooks/useDebounce';
import Toast from './components/Toast';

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
  const [activeDepts, setActiveDepts] = useState([]);


  useEffect(() => {
    getActiveDepartments().then(depts => {
      if (Array.isArray(depts)) {
        setActiveDepts(depts);
      }
    });
  }, []);

  const [sortDir, setSortDir] = useState('desc');

  // Student Details Modal
  const [selectedStudent, setSelectedStudent] = useState(null);
  const [showDetails, setShowDetails] = useState(false);



  // Toast Notification State
  const [toast, setToast] = useState(null);
  const showToast = (message, type = 'success') => {
    setToast({ message, type });
    setTimeout(() => setToast(null), 4000);
  };


  const fetchStudents = useCallback(async () => {
    setLoading(true);
    try {
      const params = new URLSearchParams({
        page,
        size,
        sortBy,
        sortDir
      });
      if (debouncedSearch) params.append('search', debouncedSearch);
      if (selectedDept) params.append('department', selectedDept);
      if (selectedGender) params.append('gender', selectedGender);
      if (selectedYear) params.append('year', selectedYear);

      const res = await apiClient.get(`/api/admin/students?${params.toString()}`);
      setStudents(res.data.content || []);
      setTotalPages(res.data.totalPages || 0);
    } catch (error) {
      showToast('Error fetching students', 'error');
    } finally {
      setLoading(false);
    }
  }, [page, size, debouncedSearch, selectedDept, selectedGender, selectedYear, sortBy, sortDir]);

  useEffect(() => {
    fetchStudents();
  }, [fetchStudents]);

  return (
    <div className="flex flex-col h-full space-y-4 min-w-0 w-full relative">
      {/* Toast Notification Panel */}
      <Toast toast={toast} onClose={() => setToast(null)} />

      {/* Header Actions */}
      <div className="flex flex-col gap-3 sm:flex-row sm:items-end sm:justify-between">
        <div>
          <h1 className="page-title">Students</h1>
          <p className="page-subtitle">Students as Mess Reduction knows them. Students are added, changed and removed in GCES Office; their details here are refreshed from there when they sign in.</p>
        </div>
      </div>

      {/* Filters */}
      <div className="panel p-4">
        <div className="flex flex-col gap-3 lg:flex-row lg:items-center">
          <div className="field-shell flex-1 lg:max-w-sm">
            <MdSearch size={16} style={{ color: 'var(--theme-text-faint)' }} />
            <input
              type="text"
              placeholder="Search name, register no, roll no or phone"
              className="w-full flex-1 bg-transparent text-[13px] font-medium focus:outline-none"
              value={search}
              onChange={(e) => setSearch(e.target.value)}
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

            <label className="sr-only" htmlFor="student-gender-filter">Gender</label>
            <select
              id="student-gender-filter"
              value={selectedGender}
              onChange={(e) => { setSelectedGender(e.target.value); setPage(0); }}
              className="h-9 min-h-0 py-0 text-[12px] font-medium"
            >
              <option value="">All genders</option>
              <option value="MALE">Male</option>
              <option value="FEMALE">Female</option>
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


      {/* Data Table Container */}
      <div className="panel overflow-hidden">
        {!loading && students.length === 0 && (
          <div className="empty-state">
            <div className="empty-state-icon">
              <MdPeople size={20} style={{ color: 'var(--color-accent)' }} />
            </div>
            <h3 className="text-[14px] font-semibold text-[var(--theme-text-primary)]">No students found</h3>
            <p className="max-w-xs text-xs text-[var(--theme-text-secondary)]">
              No records match the current filters. Try a different department, year or search term.
            </p>
          </div>
        )}
        <div className={`select-none overflow-x-auto ${!loading && students.length === 0 ? 'hidden' : ''}`}>
          <table className="data-table min-w-[820px]">
            <thead>
              <tr>
                {[
                  { key: 'registerNo', label: 'Reg No' },
                  { key: 'name', label: 'Name' },
                  { key: 'department', label: 'Dept' },
                  { key: 'year', label: 'Year' }
                ].map(col => (
                  <th
                    key={col.key}
                    className="cursor-pointer select-none transition-colors hover:text-[var(--theme-text-primary)]"
                    onClick={() => handleSort(col.key)}
                  >
                    {col.label}{' '}
                    <span className="text-[10px] text-[var(--theme-text-faint)]">
                      {sortBy === col.key ? (sortDir === 'asc' ? <ArrowUp size={12} className="inline" aria-label="sorted ascending" /> : <ArrowDown size={12} className="inline" aria-label="sorted descending" />) : <ArrowUpDown size={12} className="inline" aria-hidden="true" />}
                    </span>
                  </th>
                ))}
                <th>Phone</th>
                <th className="text-center">Actions</th>
              </tr>
            </thead>
            <tbody>
              {loading ? (
                Array.from({ length: 6 }).map((_, i) => (
                  <tr key={i}>
                    <td colSpan="6">
                      <div className="skeleton my-1.5 h-9 w-full" />
                    </td>
                  </tr>
                ))
              ) : students.length === 0 ? (
                <tr>
                  <td colSpan="6">
                    <div className="empty-state">
                      <div className="empty-state-icon">
                        <MdPeople size={20} style={{ color: 'var(--color-accent)' }} />
                      </div>
                      <h3 className="text-[14px] font-semibold text-[var(--theme-text-primary)]">No students found</h3>
                      <p className="max-w-xs text-xs text-[var(--theme-text-secondary)]">
                        No records match the current filters. Try a different department, year or search term.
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
                      <div className="flex items-center gap-2.5">
                        <div
                          className="flex h-8 w-8 shrink-0 items-center justify-center rounded-full text-[11.5px] font-semibold"
                          style={{ background: 'var(--color-accent-soft)', color: 'var(--color-accent)' }}
                        >
                          {student.name.charAt(0)}
                        </div>
                        <div className="min-w-0">
                          <p className="truncate text-[13px] font-semibold text-[var(--theme-text-primary)]">{student.name}</p>
                          <p className="truncate text-[11px] text-[var(--theme-text-secondary)]">{student.emailId}</p>
                        </div>
                      </div>
                    </td>
                    <td>
                      <span className="badge badge-neutral">{student.department}</span>
                    </td>
                    <td className="whitespace-nowrap text-[12px] font-medium text-[var(--theme-text-secondary)]">
                      {student.currentYear ? `${student.currentYear}${student.currentYear === 1 ? 'st' : student.currentYear === 2 ? 'nd' : student.currentYear === 3 ? 'rd' : 'th'} year` : '—'}
                    </td>
                    <td className="whitespace-nowrap">
                      <span className="font-mono text-[11.5px] font-medium text-[var(--theme-text-secondary)]">{student.phoneNo}</span>
                    </td>
                    <td>
                      <div className="flex items-center justify-center gap-1.5">
                        <button
                          onClick={() => { setSelectedStudent(student); setShowDetails(true); }}
                          className="flex h-7 w-7 items-center justify-center rounded-[6px] border transition-colors"
                          style={{ background: 'var(--color-accent-soft)', borderColor: 'var(--color-accent-border)', color: 'var(--color-accent)' }}
                          title="View details"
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


      {/* Student Details Dialog */}
      {showDetails && (
        <div className="fixed inset-0 z-50 flex items-center justify-center p-4">
          <div
            className="absolute inset-0 backdrop-blur-[2px]"
            style={{ background: 'rgba(11, 23, 40, 0.55)' }}
            onClick={() => setShowDetails(false)}
          />
          <motion.div
            initial={{ opacity: 0, scale: 0.97, y: 10 }}
            animate={{ opacity: 1, scale: 1, y: 0 }}
            transition={{ duration: 0.2, ease: [0.22, 1, 0.36, 1] }}
            role="dialog"
            aria-modal="true"
            className="relative flex max-h-[90vh] w-full max-w-3xl flex-col overflow-hidden rounded-[var(--radius-lg)]"
            style={{
              background: 'var(--theme-card)',
              border: '1px solid var(--theme-border)',
              boxShadow: 'var(--shadow-modal)'
            }}
          >
            {/* Modal Header */}
            <div className="flex items-start justify-between gap-3 border-b border-[var(--theme-border)] px-6 py-4">
              <div>
                <h3 className="text-[15px] font-semibold text-[var(--theme-text-primary)]">Student details</h3>
                <p className="mt-0.5 text-xs text-[var(--theme-text-secondary)]">
                  {selectedStudent?.name || 'Student record'}
                </p>
              </div>
              <button
                onClick={() => setShowDetails(false)}
                aria-label="Close"
                className="rounded-[var(--radius-sm)] p-1.5 text-[var(--theme-text-faint)] transition-colors hover:bg-[var(--theme-bg-soft)] hover:text-[var(--theme-text-primary)]"
              >
                <X size={16} aria-hidden="true" />
              </button>
            </div>

            {/* Modal Body */}
            <div className="flex-1 space-y-6 overflow-y-auto px-6 py-5">
              <div className="grid grid-cols-1 gap-6 md:grid-cols-2">
                {/* Personal Information */}
                <div className="space-y-3">
                  <h4 className="section-label" style={{ color: 'var(--color-accent)' }}>
                    Personal information
                  </h4>
                  <div className="space-y-2.5">
                    <div className="flex flex-col justify-between gap-1 border-b border-[var(--theme-border)] pb-2 sm:flex-row sm:items-baseline">
                      <span className="min-w-[100px] text-[10.5px] font-medium uppercase tracking-wide text-[var(--theme-text-faint)]">Name</span>
                      <span className="text-[13px] font-semibold text-[var(--theme-text-primary)]">{selectedStudent?.name || '—'}</span>
                    </div>
                    <div className="flex flex-col justify-between gap-1 border-b border-[var(--theme-border)] pb-2 sm:flex-row sm:items-baseline">
                      <span className="min-w-[100px] text-[10.5px] font-medium uppercase tracking-wide text-[var(--theme-text-faint)]">Email</span>
                      <span className="break-all text-[13px] font-medium text-[var(--theme-text-primary)]">{selectedStudent?.emailId || '—'}</span>
                    </div>
                    <div className="flex flex-col justify-between gap-1 border-b border-[var(--theme-border)] pb-2 sm:flex-row sm:items-baseline">
                      <span className="min-w-[100px] text-[10.5px] font-medium uppercase tracking-wide text-[var(--theme-text-faint)]">Phone</span>
                      <span className="font-mono text-[12.5px] font-medium text-[var(--theme-text-primary)]">{selectedStudent?.phoneNo || '—'}</span>
                    </div>
                    <div className="flex flex-col justify-between gap-1 border-b border-[var(--theme-border)] pb-2 sm:flex-row sm:items-baseline">
                      <span className="min-w-[100px] text-[10.5px] font-medium uppercase tracking-wide text-[var(--theme-text-faint)]">Date of birth</span>
                      <span className="text-[13px] font-medium text-[var(--theme-text-primary)]">{selectedStudent?.dob || '—'}</span>
                    </div>
                    <div className="flex flex-col justify-between gap-1 sm:flex-row sm:items-baseline">
                      <span className="min-w-[100px] text-[10.5px] font-medium uppercase tracking-wide text-[var(--theme-text-faint)]">Gender</span>
                      <span className="text-[13px] font-medium text-[var(--theme-text-primary)]">{selectedStudent?.gender || '—'}</span>
                    </div>
                  </div>
                </div>

                {/* Academic Information */}
                <div className="space-y-3">
                  <h4 className="section-label" style={{ color: 'var(--color-accent)' }}>
                    Academic information
                  </h4>
                  <div className="space-y-2.5">
                    <div className="flex flex-col justify-between gap-1 border-b border-[var(--theme-border)] pb-2 sm:flex-row sm:items-baseline">
                      <span className="min-w-[110px] text-[10.5px] font-medium uppercase tracking-wide text-[var(--theme-text-faint)]">Register no</span>
                      <span className="font-mono text-[12.5px] font-medium text-[var(--theme-text-primary)]">{selectedStudent?.registerNo || '—'}</span>
                    </div>
                    <div className="flex flex-col justify-between gap-1 border-b border-[var(--theme-border)] pb-2 sm:flex-row sm:items-baseline">
                      <span className="min-w-[110px] text-[10.5px] font-medium uppercase tracking-wide text-[var(--theme-text-faint)]">Roll no</span>
                      <span className="font-mono text-[12.5px] font-medium text-[var(--theme-text-primary)]">{selectedStudent?.rollNo || '—'}</span>
                    </div>
                    <div className="flex flex-col justify-between gap-1 border-b border-[var(--theme-border)] pb-2 sm:flex-row sm:items-baseline">
                      <span className="min-w-[110px] text-[10.5px] font-medium uppercase tracking-wide text-[var(--theme-text-faint)]">Department</span>
                      <span className="text-[13px] font-medium text-[var(--theme-text-primary)]">{selectedStudent?.department || '—'}</span>
                    </div>
                    <div className="flex flex-col justify-between gap-1 sm:flex-row sm:items-baseline">
                      <span className="min-w-[110px] text-[10.5px] font-medium uppercase tracking-wide text-[var(--theme-text-faint)]">Year</span>
                      <span className="text-[13px] font-medium text-[var(--theme-text-primary)]">{selectedStudent?.currentYear || '—'}</span>
                    </div>
                  </div>
                </div>
              </div>
            </div>

            {/* Modal Footer */}
            <div
              className="flex justify-end px-6 py-3.5"
              style={{ borderTop: '1px solid var(--theme-border)', background: 'var(--theme-card-muted)' }}
            >
              <button onClick={() => setShowDetails(false)} className="btn btn-secondary">
                Close
              </button>
            </div>
          </motion.div>
        </div>
      )}

    </div>
  );
};

export default AdminStudents;
