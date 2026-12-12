import { X, ArrowUp, ArrowDown, ArrowUpDown } from "lucide-react";
import React, { useEffect, useState, useCallback } from 'react';
import { motion, AnimatePresence } from 'framer-motion';
import {
  MdSearch, MdVisibility, MdPendingActions
} from 'react-icons/md';
import apiClient from './api/apiClient';
import { getActiveDepartments } from './api/departmentService';
import Toast from './components/Toast';

const AdminExtraSubmissions = () => {
  const [requests, setRequests] = useState([]);
  const [loading, setLoading] = useState(true);
  const [activeDepts, setActiveDepts] = useState([]);
  const [dailyLimit, setDailyLimit] = useState(null);


  useEffect(() => {
    apiClient.get('/api/admin/settings')
      .then((res) => setDailyLimit(res.data?.dailySubmissionLimit ?? null))
      .catch(() => setDailyLimit(null));
  }, []);

  useEffect(() => {
    getActiveDepartments().then(depts => {
      if (Array.isArray(depts)) {
        setActiveDepts(depts);
      }
    });
  }, []);

  // Client-side pagination and filtering
  const [page, setPage] = useState(0);
  const [size, setSize] = useState(10);
  const [search, setSearch] = useState('');
  const [selectedDept, setSelectedDept] = useState('');
  const [sortBy, setSortBy] = useState('createdAt');
  const [sortDir, setSortDir] = useState('desc');

  // Modal States
  const [selectedRequest, setSelectedRequest] = useState(null);
  const [showDetails, setShowDetails] = useState(false);

  // Toast State
  const [toast, setToast] = useState(null);
  const showToast = (message, type = 'success') => {
    setToast({ message, type });
    setTimeout(() => setToast(null), 4000);
  };


  const fetchRequests = useCallback(async () => {
    setLoading(true);
    try {
      const res = await apiClient.get('/api/admin/extra-submissions');
      setRequests(res.data || []);
    } catch (error) {
      showToast('Error fetching extra submission requests', 'error');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    fetchRequests();
  }, [fetchRequests]);

  const handleSort = (column) => {
    if (sortBy === column) {
      setSortDir(sortDir === 'asc' ? 'desc' : 'asc');
    } else {
      setSortBy(column);
      setSortDir('asc');
    }
  };

  // Client-side filtering
  const filteredRequests = requests.filter(req => {
    const s = search.toLowerCase();
    const matchesSearch = !search || (
      req.studentDetails?.name?.toLowerCase().includes(s) ||
      req.studentDetails?.registerNo?.toLowerCase().includes(s) ||
      req.studentDetails?.rollNo?.toLowerCase().includes(s) ||
      req.studentDetails?.department?.toLowerCase().includes(s)
    );
    const matchesDept = !selectedDept || req.studentDetails?.department === selectedDept;

    return matchesSearch && matchesDept;
  });

  // Client-side sorting
  const sortedRequests = [...filteredRequests].sort((a, b) => {
    let valA, valB;

    switch (sortBy) {
      case 'name': valA = a.studentDetails?.name; valB = b.studentDetails?.name; break;
      case 'registerNo': valA = a.studentDetails?.registerNo; valB = b.studentDetails?.registerNo; break;
      case 'department': valA = a.studentDetails?.department; valB = b.studentDetails?.department; break;
      case 'count': valA = a.studentDetails?.dailySubmissionCount; valB = b.studentDetails?.dailySubmissionCount; break;
      case 'status': valA = a.status; valB = b.status; break;
      case 'createdAt': default: valA = new Date(a.createdAt).getTime(); valB = new Date(b.createdAt).getTime(); break;
    }

    if (valA < valB) return sortDir === 'asc' ? -1 : 1;
    if (valA > valB) return sortDir === 'asc' ? 1 : -1;
    return 0;
  });

  // Client-side pagination
  const totalPages = Math.ceil(sortedRequests.length / size);
  const currentRequests = sortedRequests.slice(page * size, (page + 1) * size);

  const getStatusBadge = (status) => {
    switch (status) {
      case 'PENDING': return <span className="badge badge-warning">Pending</span>;
      case 'APPROVED': return <span className="badge badge-success">Approved</span>;
      case 'REJECTED': return <span className="badge badge-danger">Rejected</span>;
      default: return <span className="badge badge-neutral">{status}</span>;
    }
  };

  const formatDate = (dateStr) => {
    if (!dateStr) return '-';
    const d = new Date(dateStr);
    return d.toLocaleDateString() + ' ' + d.toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' });
  };

  return (
    <div className="flex flex-col h-full space-y-4 min-w-0 w-full relative">
      {/* Toast Notification Panel */}
      <Toast toast={toast} onClose={() => setToast(null)} />

      {/* Page Header */}
      <div className="flex flex-col gap-3 sm:flex-row sm:items-end sm:justify-between">
        <div>
          <h1 className="page-title">Extra submissions</h1>
          <p className="page-subtitle">Student requests for an additional submission beyond the daily limit.</p>
        </div>
        <span className="badge badge-warning self-start sm:self-auto">
          {requests.filter(r => r.status === 'PENDING').length} pending
        </span>
      </div>

      {/* Filters */}
      <div className="panel p-4">
        <div className="flex flex-col gap-3 lg:flex-row lg:items-center">
          <div className="field-shell flex-1">
            <MdSearch size={16} style={{ color: 'var(--theme-text-faint)' }} />
            <input
              type="text"
              placeholder="Search name, register no or department"
              className="w-full flex-1 bg-transparent text-[13px] font-medium focus:outline-none"
              value={search}
              onChange={(e) => { setSearch(e.target.value); setPage(0); }}
            />
          </div>

          <label className="sr-only" htmlFor="extra-dept-filter">Department</label>
          <select
            id="extra-dept-filter"
            value={selectedDept}
            onChange={(e) => { setSelectedDept(e.target.value); setPage(0); }}
            className="h-9 min-h-0 py-0 text-[12px] font-medium lg:w-60"
          >
            <option value="">All departments</option>
            {activeDepts.map(d => (
              <option key={d.id} value={d.departmentCode}>{d.departmentCode}</option>
            ))}
          </select>
        </div>
      </div>

      <div className="panel p-3.5 text-[12.5px] text-[var(--theme-text-secondary)]" role="note">
        Extra requests are approved or rejected in GCES Office, under Mess Reduction requests, by the
        Mess Reduction administrator. Each decision there records who made it. This list is for reference.
      </div>

      {/* Data Table Container */}
      <div className="panel overflow-hidden">
        {!loading && currentRequests.length === 0 && (
          <div className="empty-state">
            <div className="empty-state-icon">
              <MdPendingActions size={20} style={{ color: 'var(--color-accent)' }} />
            </div>
            <h3 className="text-[14px] font-semibold text-[var(--theme-text-primary)]">No requests found</h3>
            <p className="max-w-xs text-xs text-[var(--theme-text-secondary)]">
              No extra submission request matches the current filters.
            </p>
          </div>
        )}
        <div className={`select-none overflow-x-auto ${!loading && currentRequests.length === 0 ? 'hidden' : ''}`}>
          <table className="data-table min-w-[820px]">
            <thead>
              <tr>
                {[
                  { key: 'registerNo', label: 'Reg no' },
                  { key: 'name', label: 'Student' },
                  { key: 'department', label: 'Dept' },
                  { key: 'count', label: 'Submissions today' },
                  { key: 'createdAt', label: 'Requested at' },
                  { key: 'status', label: 'Status' }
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
                <th className="text-center">Actions</th>
              </tr>
            </thead>
            <tbody>
              {loading ? (
                Array.from({ length: 6 }).map((_, i) => (
                  <tr key={i}>
                    <td colSpan="7">
                      <div className="skeleton my-1.5 h-9 w-full" />
                    </td>
                  </tr>
                ))
              ) : currentRequests.length === 0 ? (
                <tr>
                  <td colSpan="7">
                    <div className="empty-state">
                      <div className="empty-state-icon">
                        <MdPendingActions size={20} style={{ color: 'var(--color-accent)' }} />
                      </div>
                      <h3 className="text-[14px] font-semibold text-[var(--theme-text-primary)]">No requests found</h3>
                      <p className="max-w-xs text-xs text-[var(--theme-text-secondary)]">
                        No extra submission request matches the current filters.
                      </p>
                    </div>
                  </td>
                </tr>
              ) : (
                currentRequests.map((req) => (
                  <tr key={req.id}>
                    <td className="whitespace-nowrap">
                      <span className="font-mono text-[11.5px] font-medium text-[var(--theme-text-secondary)]">{req.studentDetails?.registerNo}</span>
                    </td>
                    <td>
                      <div className="flex items-center gap-2.5">
                        <div
                          className="flex h-8 w-8 shrink-0 items-center justify-center rounded-full text-[11.5px] font-semibold"
                          style={{ background: 'var(--color-accent-soft)', color: 'var(--color-accent)' }}
                        >
                          {req.studentDetails?.name?.charAt(0)}
                        </div>
                        <div className="min-w-0">
                          <p className="truncate text-[13px] font-semibold text-[var(--theme-text-primary)]">{req.studentDetails?.name}</p>
                          <p className="truncate font-mono text-[11px] text-[var(--theme-text-secondary)]">{req.studentDetails?.rollNo}</p>
                        </div>
                      </div>
                    </td>
                    <td>
                      <span className="badge badge-neutral">{req.studentDetails?.department}</span>
                    </td>
                    <td className="whitespace-nowrap text-[12.5px] font-semibold text-[var(--theme-text-primary)]">
                      {req.studentDetails?.dailySubmissionCount || 0}{dailyLimit ? ` / ${dailyLimit}` : ''}
                    </td>
                    <td className="whitespace-nowrap">
                      <span className="font-mono text-[11.5px] font-medium text-[var(--theme-text-secondary)]">{formatDate(req.createdAt)}</span>
                    </td>
                    <td>{getStatusBadge(req.status)}</td>
                    <td>
                      <div className="flex items-center justify-center gap-1.5">
                        <button
                          onClick={() => { setSelectedRequest(req); setShowDetails(true); }}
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

      {/* Details Dialog */}
      {showDetails && selectedRequest && (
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
                <h3 className="text-[15px] font-semibold text-[var(--theme-text-primary)]">Request details</h3>
                <p className="mt-0.5 text-xs text-[var(--theme-text-secondary)]">
                  {selectedRequest.studentDetails?.name} · {selectedRequest.studentDetails?.registerNo}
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
                {/* Student Information */}
                <div className="space-y-3">
                  <h4 className="section-label" style={{ color: 'var(--color-accent)' }}>Student information</h4>
                  <div className="space-y-2.5">
                    <div className="flex flex-col justify-between gap-1 border-b border-[var(--theme-border)] pb-2 sm:flex-row sm:items-baseline">
                      <span className="min-w-[100px] text-[10.5px] font-medium uppercase tracking-wide text-[var(--theme-text-faint)]">Name</span>
                      <span className="text-[13px] font-semibold text-[var(--theme-text-primary)]">{selectedRequest.studentDetails?.name || '—'}</span>
                    </div>
                    <div className="flex flex-col justify-between gap-1 border-b border-[var(--theme-border)] pb-2 sm:flex-row sm:items-baseline">
                      <span className="min-w-[100px] text-[10.5px] font-medium uppercase tracking-wide text-[var(--theme-text-faint)]">Register no</span>
                      <span className="font-mono text-[12.5px] font-medium text-[var(--theme-text-primary)]">{selectedRequest.studentDetails?.registerNo || '—'}</span>
                    </div>
                    <div className="flex flex-col justify-between gap-1 border-b border-[var(--theme-border)] pb-2 sm:flex-row sm:items-baseline">
                      <span className="min-w-[100px] text-[10.5px] font-medium uppercase tracking-wide text-[var(--theme-text-faint)]">Roll no</span>
                      <span className="font-mono text-[12.5px] font-medium text-[var(--theme-text-primary)]">{selectedRequest.studentDetails?.rollNo || '—'}</span>
                    </div>
                    <div className="flex flex-col justify-between gap-1 border-b border-[var(--theme-border)] pb-2 sm:flex-row sm:items-baseline">
                      <span className="min-w-[100px] text-[10.5px] font-medium uppercase tracking-wide text-[var(--theme-text-faint)]">Department</span>
                      <span className="text-[13px] font-medium text-[var(--theme-text-primary)]">{selectedRequest.studentDetails?.department || '—'}</span>
                    </div>
                    <div className="flex flex-col justify-between gap-1 sm:flex-row sm:items-baseline">
                      <span className="min-w-[100px] text-[10.5px] font-medium uppercase tracking-wide text-[var(--theme-text-faint)]">Year</span>
                      <span className="text-[13px] font-medium text-[var(--theme-text-primary)]">{selectedRequest.studentDetails?.currentYear || '—'}</span>
                    </div>
                  </div>
                </div>

                {/* Request Information */}
                <div className="space-y-3">
                  <h4 className="section-label" style={{ color: 'var(--color-accent)' }}>Request information</h4>
                  <div className="space-y-2.5">
                    <div className="flex flex-col justify-between gap-1 border-b border-[var(--theme-border)] pb-2 sm:flex-row sm:items-center">
                      <span className="min-w-[110px] text-[10.5px] font-medium uppercase tracking-wide text-[var(--theme-text-faint)]">Status</span>
                      <span>{getStatusBadge(selectedRequest.status)}</span>
                    </div>
                    <div className="flex flex-col justify-between gap-1 border-b border-[var(--theme-border)] pb-2 sm:flex-row sm:items-baseline">
                      <span className="min-w-[110px] text-[10.5px] font-medium uppercase tracking-wide text-[var(--theme-text-faint)]">Requested</span>
                      <span className="font-mono text-[11.5px] font-medium text-[var(--theme-text-secondary)]">{formatDate(selectedRequest.createdAt)}</span>
                    </div>
                    <div className="flex flex-col justify-between gap-1 border-b border-[var(--theme-border)] pb-2 sm:flex-row sm:items-baseline">
                      <span className="min-w-[110px] text-[10.5px] font-medium uppercase tracking-wide text-[var(--theme-text-faint)]">Submissions today</span>
                      <span className="text-[13px] font-semibold text-[var(--theme-text-primary)]">{selectedRequest.studentDetails?.dailySubmissionCount || 0}</span>
                    </div>
                    {selectedRequest.approvedBy && (
                      <div className="flex flex-col justify-between gap-1 border-b border-[var(--theme-border)] pb-2 sm:flex-row sm:items-baseline">
                        <span className="min-w-[110px] text-[10.5px] font-medium uppercase tracking-wide text-[var(--theme-text-faint)]">Action by</span>
                        <span className="text-[13px] font-medium text-[var(--theme-text-primary)]">{selectedRequest.approvedBy}</span>
                      </div>
                    )}
                    {selectedRequest.approvedAt && (
                      <div className="flex flex-col justify-between gap-1 sm:flex-row sm:items-baseline">
                        <span className="min-w-[110px] text-[10.5px] font-medium uppercase tracking-wide text-[var(--theme-text-faint)]">Action time</span>
                        <span className="font-mono text-[11.5px] font-medium text-[var(--theme-text-secondary)]">{formatDate(selectedRequest.approvedAt)}</span>
                      </div>
                    )}
                  </div>
                </div>
              </div>

              {/* Reason Section */}
              <div className="space-y-2">
                <h4 className="section-label">Reason for extra submission</h4>
                <div
                  className="rounded-[var(--radius-md)] px-3.5 py-3 text-[13px] font-normal leading-relaxed text-[var(--theme-text-secondary)]"
                  style={{ background: 'var(--theme-card-muted)', border: '1px solid var(--theme-border)' }}
                >
                  {selectedRequest.reason}
                </div>
              </div>
            </div>

            {/* Modal Footer */}
            <div
              className="flex items-center justify-end gap-2 px-6 py-3.5"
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

export default AdminExtraSubmissions;
