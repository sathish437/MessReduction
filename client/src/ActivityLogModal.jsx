import React, { useState, useEffect, useCallback, useRef } from "react";
import { motion, AnimatePresence } from "framer-motion";
import { 
    FiX, 
    FiClock, 
    FiActivity, 
    FiChevronLeft, 
    FiChevronRight, 
    FiChevronUp,
    FiChevronDown,
    FiSearch, 
    FiFilter, 
    FiCalendar, 
    FiRotateCcw 
} from "react-icons/fi";
import apiClient from "./api/apiClient";
import { getActiveDepartments } from "./api/departmentService";
import { Segmented } from "./ui/kit";
import { RECENT_MONTHS, groupByMonth, monthLabel, monthRange } from "./lib/months";

export default function ActivityLogModal({ 
    isOpen, 
    onClose, 
    onActionType,
    actionType, 
    themeColor = "emerald",
    role 
}) {
    const [logs, setLogs] = useState([]);
    const [loading, setLoading] = useState(true);
    const [page, setPage] = useState(0);
    const [size, setSize] = useState(10);
    const [isPageSizeOpen, setIsPageSizeOpen] = useState(false);
    const pageSizeRef = useRef(null);
    const [totalPages, setTotalPages] = useState(0);
    const [totalElements, setTotalElements] = useState(0);

    // Filters state
    const [searchTerm, setSearchTerm] = useState("");
    const [debouncedSearch, setDebouncedSearch] = useState("");
    const [selectedDept, setSelectedDept] = useState("");
    const [selectedYear, setSelectedYear] = useState("");
    const [fromDate, setFromDate] = useState("");
    const [toDate, setToDate] = useState("");
    const [departments, setDepartments] = useState([]);

    // Close page size drop-up when clicking outside
    useEffect(() => {
        const handleClickOutside = (event) => {
            if (pageSizeRef.current && !pageSizeRef.current.contains(event.target)) {
                setIsPageSizeOpen(false);
            }
        };
        document.addEventListener("mousedown", handleClickOutside);
        return () => document.removeEventListener("mousedown", handleClickOutside);
    }, []);

    // Determine if the current log view is for Warden or Office (where Year filter is allowed)
    const isWardenOrOffice = role === "Warden" || role === "Office";

    const themeColors = {
        emerald: { bg: "bg-emerald-500/10", border: "border-emerald-500/30", text: "text-emerald-700 dark:text-emerald-400", activeBg: "bg-emerald-600 text-white dark:bg-emerald-500 dark:text-black" },
        rose: { bg: "bg-rose-500/10", border: "border-rose-500/30", text: "text-rose-700 dark:text-rose-400", activeBg: "bg-rose-600 text-white dark:bg-rose-500 dark:text-white" },
        blue: { bg: "bg-blue-500/10", border: "border-blue-500/30", text: "text-blue-700 dark:text-blue-400", activeBg: "bg-blue-600 text-white dark:bg-blue-500 dark:text-white" },
        violet: { bg: "bg-[var(--theme-btn-primary)]/10", border: "border-[var(--theme-btn-primary)]/30", text: "text-[var(--theme-btn-primary)]", activeBg: "bg-[var(--theme-btn-primary)] text-white" }
    };

    const t = themeColors[themeColor] || themeColors.emerald;

    // Load active departments on mount
    useEffect(() => {
        if (!isOpen) return;
        const loadDepts = async () => {
            try {
                const depts = await getActiveDepartments();
                setDepartments(depts || []);
            } catch (e) {
                setDepartments([]);
            }
        };
        loadDepts();
    }, [isOpen]);

    // Debounce search input
    useEffect(() => {
        const handler = setTimeout(() => {
            setDebouncedSearch(searchTerm);
        }, 300);
        return () => clearTimeout(handler);
    }, [searchTerm]);

    // Reset pagination to page 0 whenever any filter or search or page size changes
    const prevFiltersRef = useRef({ debouncedSearch, selectedDept, selectedYear, fromDate, toDate, size });
    useEffect(() => {
        if (!isOpen) return;
        const prev = prevFiltersRef.current;
        if (
            prev.debouncedSearch !== debouncedSearch ||
            prev.selectedDept !== selectedDept ||
            prev.selectedYear !== selectedYear ||
            prev.fromDate !== fromDate ||
            prev.toDate !== toDate ||
            prev.size !== size
        ) {
            setPage(0);
            prevFiltersRef.current = { debouncedSearch, selectedDept, selectedYear, fromDate, toDate, size };
        }
    }, [debouncedSearch, selectedDept, selectedYear, fromDate, toDate, size, isOpen]);

    const formatYear = (year) => {
        if (!year && year !== 0) return "—";
        const yStr = String(year).trim();
        if (yStr === "1") return "1st Year";
        if (yStr === "2") return "2nd Year";
        if (yStr === "3") return "3rd Year";
        if (yStr === "4") return "4th Year";
        return `${yStr} Year`;
    };

    // Main fetch logs function
    const fetchLogs = useCallback(async () => {
        if (!isOpen) return;
        setLoading(true);
        try {
            const params = new URLSearchParams();
            params.set("action", actionType || "Approved");
            params.set("page", String(page));
            params.set("size", String(size));

            if (debouncedSearch.trim()) {
                params.set("search", debouncedSearch.trim());
            }
            if (selectedDept && selectedDept !== "ALL") {
                params.set("department", selectedDept);
            }
            if (isWardenOrOffice && selectedYear) {
                params.set("year", selectedYear);
            }
            if (fromDate) {
                params.set("fromDate", fromDate);
            }
            if (toDate) {
                params.set("toDate", toDate);
            }

            const res = await apiClient.get(`/api/logs/role?${params.toString()}`);
            setLogs(res.data.content || []);
            setTotalPages(res.data.totalPages || 0);
            setTotalElements(res.data.totalElements || 0);
        } catch (err) {
            setLogs([]);
            setTotalPages(0);
            setTotalElements(0);
        } finally {
            setLoading(false);
        }
    }, [isOpen, actionType, page, size, debouncedSearch, selectedDept, selectedYear, isWardenOrOffice, fromDate, toDate]);

    // Fetch on initial open and whenever page or filter values change
    useEffect(() => {
        if (isOpen) {
            fetchLogs();
        }
    }, [isOpen, fetchLogs]);

    // Auto-refresh every 20 seconds while open
    useEffect(() => {
        if (!isOpen) return;
        const interval = setInterval(() => {
            fetchLogs();
        }, 20000);
        return () => clearInterval(interval);
    }, [isOpen, fetchLogs]);

    // A month sets both dates; the dates can still be changed to any other period.
    const selectedMonth = RECENT_MONTHS.find((m) => monthRange(m).from === fromDate && monthRange(m).to === toDate) || "";
    const chooseMonth = (m) => {
        setFromDate(m ? monthRange(m).from : "");
        setToDate(m ? monthRange(m).to : "");
    };

    // Reset all filters
    const handleClearFilters = () => {
        setSearchTerm("");
        setDebouncedSearch("");
        setSelectedDept("");
        setSelectedYear("");
        setFromDate("");
        setToDate("");
        setPage(0);
    };

    const hasActiveFilters = Boolean(
        searchTerm || selectedDept || (isWardenOrOffice && selectedYear) || fromDate || toDate
    );

    return (
        <AnimatePresence>
            {isOpen && (
                <div className="fixed inset-0 z-[100] flex items-center justify-center p-2 sm:p-4 md:p-6">
                    <motion.div
                        initial={{ opacity: 0 }}
                        animate={{ opacity: 1 }}
                        exit={{ opacity: 0 }}
                        onClick={onClose}
                        style={{ background: 'rgba(11, 23, 40, 0.55)' }}
                        className="absolute inset-0 backdrop-blur-[2px]"
                    />
                    <motion.div
                        initial={{ opacity: 0, scale: 0.96, y: 12 }}
                        animate={{ opacity: 1, scale: 1, y: 0 }}
                        exit={{ opacity: 0, scale: 0.96, y: 12 }}
                        transition={{ duration: 0.2 }}
                        className="relative flex h-[94vh] w-full max-w-5xl flex-col overflow-hidden rounded-[var(--radius-lg)] p-3 sm:h-auto sm:max-h-[90vh] sm:p-5"
                        style={{ background: 'var(--theme-card)', border: '1px solid var(--theme-border)', boxShadow: 'var(--shadow-modal)' }}
                    >
                        {/* Header (fixed at top) */}
                        <div className="flex-shrink-0 flex items-center justify-between pb-2.5 sm:pb-4 border-b border-[var(--theme-border)]">
                            <div className="flex items-center gap-2.5 sm:gap-3">
                                <div className={`p-2 sm:p-2.5 rounded-xl sm:rounded-2xl ${t.bg} border ${t.border}`}>
                                    <FiActivity size={18} className={`${t.text} sm:text-[22px]`} />
                                </div>
                                <div>
                                    <h3 className="text-base sm:text-xl font-bold text-[var(--theme-text-primary)] flex items-center gap-2">
                                        History
                                    </h3>
                                    <p className="text-[10px] sm:text-xs text-[var(--theme-text-secondary)]">
                                        Requests decided at your stage, month by month
                                    </p>
                                </div>
                            </div>
                            <button
                                onClick={onClose}
                                className="p-1.5 sm:p-2 rounded-xl bg-[var(--theme-bg-soft)] hover:bg-[var(--theme-card-muted)] text-[var(--theme-text-secondary)] hover:text-[var(--theme-text-primary)] transition-all"
                                title="Close"
                            >
                                <FiX size={18} />
                            </button>
                        </div>

                        {/* Filter Bar (fixed at top) */}
                        <div className="flex-shrink-0 py-2 sm:py-3 space-y-2">
                            <Segmented label="Decision" value={actionType} onChange={(v) => { setPage(0); onActionType(v); }}
                                options={[{ value: "Approved", label: "Approved" }, { value: "Rejected", label: "Rejected" }]} />
                            {/* Search Box */}
                            <div className="relative">
                                <div className="absolute inset-y-0 left-3 flex items-center pointer-events-none text-[var(--theme-text-faint)]">
                                    <FiSearch size={14} />
                                </div>
                                <input
                                    id="log-search-input"
                                    type="text"
                                    value={searchTerm}
                                    onChange={(e) => setSearchTerm(e.target.value)}
                                    placeholder="Search student name, register no, or form ID..."
                                    style={{ paddingLeft: "2.25rem", paddingRight: "2rem" }}
                                    className="w-full bg-[var(--theme-card)] border border-[var(--theme-border)] rounded-xl py-1.5 sm:py-2 text-xs sm:text-sm text-[var(--theme-text-primary)] placeholder:text-[var(--theme-text-faint)] focus:outline-none focus:border-[var(--theme-btn-primary)] focus:ring-1 focus:ring-[var(--theme-btn-primary)]/20 transition-all"
                                />
                                {searchTerm && (
                                    <button
                                        onClick={() => setSearchTerm("")}
                                        className="absolute inset-y-0 right-2.5 flex items-center text-[var(--theme-text-faint)] hover:text-[var(--theme-text-primary)] transition-colors"
                                        title="Clear search"
                                    >
                                        <FiX size={14} />
                                    </button>
                                )}
                            </div>

                            {/* Dropdowns and Date Filters */}
                            <div className="grid grid-cols-2 sm:grid-cols-3 lg:grid-cols-6 gap-1.5 sm:gap-2.5 items-end">
                                <div>
                                    <label htmlFor="month-filter" className="block text-[9px] sm:text-[10px] uppercase tracking-wider text-[var(--theme-text-faint)] font-semibold mb-0.5 sm:mb-1">
                                        Month
                                    </label>
                                    <select
                                        id="month-filter"
                                        value={selectedMonth}
                                        onChange={(e) => chooseMonth(e.target.value)}
                                        className="w-full bg-[var(--theme-card-muted)] border border-[var(--theme-border)] rounded-lg sm:rounded-xl px-2 py-1.5 text-[11px] sm:text-xs text-[var(--theme-text-primary)] focus:outline-none focus:border-[var(--theme-btn-primary)] transition-all cursor-pointer"
                                    >
                                        <option value="">All months</option>
                                        {RECENT_MONTHS.map((m) => <option key={m} value={m}>{monthLabel(m)}</option>)}
                                    </select>
                                </div>
                                {/* Department Filter (Short Name / Code) */}
                                <div>
                                    <label htmlFor="dept-filter" className="block text-[9px] sm:text-[10px] uppercase tracking-wider text-[var(--theme-text-faint)] font-semibold mb-0.5 sm:mb-1">
                                        Department
                                    </label>
                                    <select
                                        id="dept-filter"
                                        value={selectedDept}
                                        onChange={(e) => setSelectedDept(e.target.value)}
                                        className="w-full bg-[var(--theme-card-muted)] border border-[var(--theme-border)] rounded-lg sm:rounded-xl px-2 py-1.5 text-[11px] sm:text-xs text-[var(--theme-text-primary)] focus:outline-none focus:border-[var(--theme-btn-primary)] transition-all cursor-pointer"
                                    >
                                        <option value="" className="bg-[var(--theme-card)] text-[var(--theme-text-primary)]">All Depts</option>
                                        {departments.map((dept) => {
                                            const deptCode = dept.departmentCode || dept.code || dept.departmentName || dept.name;
                                            return (
                                                <option key={dept.id || deptCode} value={deptCode} className="bg-[var(--theme-card)] text-[var(--theme-text-primary)]">
                                                    {deptCode}
                                                </option>
                                            );
                                        })}
                                    </select>
                                </div>

                                {/* Year Filter (WARDEN & OFFICE ONLY) */}
                                {isWardenOrOffice && (
                                    <div>
                                        <label htmlFor="year-filter" className="block text-[9px] sm:text-[10px] uppercase tracking-wider text-[var(--theme-text-faint)] font-semibold mb-0.5 sm:mb-1">
                                            Year
                                        </label>
                                        <select
                                            id="year-filter"
                                            value={selectedYear}
                                            onChange={(e) => setSelectedYear(e.target.value)}
                                            className="w-full bg-[var(--theme-card-muted)] border border-[var(--theme-border)] rounded-lg sm:rounded-xl px-2 py-1.5 text-[11px] sm:text-xs text-[var(--theme-text-primary)] focus:outline-none focus:border-[var(--theme-btn-primary)] transition-all cursor-pointer"
                                        >
                                            <option value="" className="bg-[var(--theme-card)] text-[var(--theme-text-primary)]">All Years</option>
                                            <option value="1" className="bg-[var(--theme-card)] text-[var(--theme-text-primary)]">1st Year</option>
                                            <option value="2" className="bg-[var(--theme-card)] text-[var(--theme-text-primary)]">2nd Year</option>
                                            <option value="3" className="bg-[var(--theme-card)] text-[var(--theme-text-primary)]">3rd Year</option>
                                            <option value="4" className="bg-[var(--theme-card)] text-[var(--theme-text-primary)]">4th Year</option>
                                        </select>
                                    </div>
                                )}

                                {/* From Date */}
                                <div>
                                    <label htmlFor="from-date-filter" className="block text-[9px] sm:text-[10px] uppercase tracking-wider text-[var(--theme-text-faint)] font-semibold mb-0.5 sm:mb-1">
                                        From Date
                                    </label>
                                    <input
                                        id="from-date-filter"
                                        type="date"
                                        value={fromDate}
                                        onChange={(e) => setFromDate(e.target.value)}
                                        className="w-full bg-[var(--theme-card-muted)] border border-[var(--theme-border)] rounded-lg sm:rounded-xl px-1.5 sm:px-2.5 py-1 text-[11px] sm:text-xs text-[var(--theme-text-primary)] focus:outline-none focus:border-[var(--theme-btn-primary)] transition-all"
                                    />
                                </div>

                                {/* To Date */}
                                <div>
                                    <label htmlFor="to-date-filter" className="block text-[9px] sm:text-[10px] uppercase tracking-wider text-[var(--theme-text-faint)] font-semibold mb-0.5 sm:mb-1">
                                        To Date
                                    </label>
                                    <input
                                        id="to-date-filter"
                                        type="date"
                                        value={toDate}
                                        onChange={(e) => setToDate(e.target.value)}
                                        className="w-full bg-[var(--theme-card-muted)] border border-[var(--theme-border)] rounded-lg sm:rounded-xl px-1.5 sm:px-2.5 py-1 text-[11px] sm:text-xs text-[var(--theme-text-primary)] focus:outline-none focus:border-[var(--theme-btn-primary)] transition-all"
                                    />
                                </div>

                                {/* Clear Filters Button */}
                                <div className={`flex items-end ${isWardenOrOffice ? "col-span-2 sm:col-span-1" : "col-span-2 sm:col-span-1"}`}>
                                    <button
                                        onClick={handleClearFilters}
                                        disabled={!hasActiveFilters}
                                        className={`w-full flex items-center justify-center gap-1 px-2.5 py-1.5 rounded-lg sm:rounded-xl text-[11px] sm:text-xs font-semibold transition-all ${
                                            hasActiveFilters
                                                ? "bg-[var(--theme-bg-soft)] text-[var(--theme-text-primary)] hover:bg-[var(--theme-bg-soft)] cursor-pointer"
                                                : "bg-[var(--theme-card-muted)] text-[var(--theme-text-faint)] border border-[var(--theme-border)] cursor-not-allowed"
                                        }`}
                                        title="Reset all filters"
                                    >
                                        <FiRotateCcw size={12} />
                                        Clear {hasActiveFilters && `(${[searchTerm, selectedDept, isWardenOrOffice && selectedYear, fromDate, toDate].filter(Boolean).length})`}
                                    </button>
                                </div>
                            </div>
                        </div>

                        {/* Content Area (Scrollable Table) */}
                        <div className="flex-1 min-h-0 overflow-y-auto overflow-x-auto border-t border-[var(--theme-border)] pt-2">
                            {(() => {
                                if (loading) {
                                    return (
                                        <div className="h-full min-h-[160px] flex flex-col items-center justify-center gap-2.5 text-center">
                                            <div className="w-8 h-8 border-2 border-t-transparent border-[var(--theme-btn-primary)] rounded-full animate-spin" />
                                            <p className="text-[var(--theme-text-secondary)] text-[11px] font-medium tracking-wider uppercase">Loading activity logs...</p>
                                        </div>
                                    );
                                }

                                if (logs.length === 0) {
                                    return (
                                        <div className="h-full min-h-[160px] flex flex-col items-center justify-center gap-2 text-center text-[var(--theme-text-faint)] p-4 sm:p-8">
                                            <div className={`w-12 h-12 rounded-full ${t.bg} ${t.border} border flex items-center justify-center`}>
                                                <FiClock size={22} className={t.text} />
                                            </div>
                                            <p className="font-semibold text-xs sm:text-sm text-[var(--theme-text-secondary)]">
                                                {hasActiveFilters ? "No logs match the selected filters." : "No logs found"}
                                            </p>
                                            {hasActiveFilters && (
                                                <button
                                                    onClick={handleClearFilters}
                                                    className="mt-1 px-3 py-1 rounded-lg bg-[var(--theme-bg-soft)] hover:bg-[var(--theme-bg-soft)] text-xs font-medium text-[var(--theme-text-secondary)] hover:text-[var(--theme-text-primary)] transition-all"
                                                >
                                                    Reset All Filters
                                                </button>
                                            )}
                                        </div>
                                    );
                                }

                                const months = groupByMonth(logs, (log) => log.timestamp);
                                const when = (log) => log.timestamp ? new Date(log.timestamp).toLocaleString('en-IN', { dateStyle: 'short', timeStyle: 'short' }) : '—';
                                const status = (log) => log.auto ? (
                                    <span className="px-2 py-0.5 rounded-full text-[10px] font-semibold tracking-wider uppercase bg-amber-500/10 text-amber-600 border border-amber-500/30">
                                        Auto-approved
                                    </span>
                                ) : (
                                    <span className={`px-2 py-0.5 rounded-full text-[10px] font-semibold tracking-wider uppercase ${t.bg} ${t.text} ${t.border} border`}>
                                        {log.action || "—"}
                                    </span>
                                );

                                return (
                                    <>
                                    {/* Phone: a card each, so who decided is seen without scrolling sideways. */}
                                    <div className="space-y-4 sm:hidden">
                                        {months.map(([month, rows]) => (
                                            <section key={month} data-month={month}>
                                                <h4 className="mb-2 text-[13px] font-semibold text-[var(--theme-text-primary)]">{monthLabel(month)}</h4>
                                                <ul className="space-y-2">
                                                    {rows.map((log) => (
                                                        <li key={log.id} className="rounded-xl border border-[var(--theme-border)] bg-[var(--theme-card)] p-3 text-[13px] text-[var(--theme-text-secondary)]">
                                                            <div className="flex items-start justify-between gap-3">
                                                                <strong className="min-w-0 break-words font-semibold text-[var(--theme-text-primary)]">{log.studentName || '—'}</strong>
                                                                <span className="shrink-0">{status(log)}</span>
                                                            </div>
                                                            <p>{[log.registerNo || log.studentId, log.department, log.year && formatYear(log.year)].filter(Boolean).join(' · ')}</p>
                                                            <p className="mt-1.5 text-[var(--theme-text-primary)]">By {log.actedBy || "—"}</p>
                                                            <p className="text-[12px]">{when(log)} · Form #{log.formId}</p>
                                                        </li>
                                                    ))}
                                                </ul>
                                            </section>
                                        ))}
                                    </div>
                                    <div className="hidden w-full overflow-x-auto sm:block rounded-xl sm:rounded-2xl border border-[var(--theme-border)] bg-[var(--theme-card)]">
                                        <table className="w-full text-left border-collapse min-w-[700px]">
                                            <thead>
                                                <tr className="border-b border-[var(--theme-border)] bg-[var(--theme-card-muted)] text-[10px] sm:text-[11px] font-bold text-[var(--theme-text-secondary)] uppercase tracking-wider">
                                                    <th className="py-2 sm:py-3 px-2.5 sm:px-3.5">Form ID</th>
                                                    <th className="py-2 sm:py-3 px-2.5 sm:px-3.5">Student Name</th>
                                                    <th className="py-2 sm:py-3 px-2.5 sm:px-3.5">Register No</th>
                                                    <th className="py-2 sm:py-3 px-2.5 sm:px-3.5">Department</th>
                                                    {isWardenOrOffice && <th className="py-2 sm:py-3 px-2.5 sm:px-3.5">Year</th>}
                                                    <th className="py-2 sm:py-3 px-2.5 sm:px-3.5">Status</th>
                                                    <th className="py-2 sm:py-3 px-2.5 sm:px-3.5">By</th>
                                                    <th className="py-2 sm:py-3 px-2.5 sm:px-3.5">Date</th>
                                                </tr>
                                            </thead>
                                            <tbody className="divide-y divide-[var(--theme-border)] text-[11px] sm:text-xs text-[var(--theme-text-primary)]">
                                                {months.map(([month, rows]) => (
                                                <React.Fragment key={month}>
                                                <tr className="bg-[var(--theme-card-muted)]" data-month={month}>
                                                    <th colSpan={isWardenOrOffice ? 8 : 7} scope="colgroup" className="py-2 px-2.5 sm:px-3.5 text-left text-[12px] font-semibold text-[var(--theme-text-primary)]">{monthLabel(month)}</th>
                                                </tr>
                                                {rows.map((log) => (
                                                    <tr key={log.id} className="hover:bg-[var(--theme-card-muted)] transition-colors">
                                                        <td className="py-2 sm:py-2.5 px-2.5 sm:px-3.5 font-semibold text-[var(--theme-text-secondary)] whitespace-nowrap">#{log.formId}</td>
                                                        <td className="py-2 sm:py-2.5 px-2.5 sm:px-3.5 font-medium text-[var(--theme-text-primary)] whitespace-nowrap">{log.studentName || '—'}</td>
                                                        <td className="py-2 sm:py-2.5 px-2.5 sm:px-3.5 text-[var(--theme-text-secondary)] font-mono text-[11px] whitespace-nowrap">{log.registerNo || log.studentId || '—'}</td>
                                                        <td className="py-2 sm:py-2.5 px-2.5 sm:px-3.5 text-[var(--theme-text-secondary)] uppercase whitespace-nowrap">{log.department || '—'}</td>
                                                        {isWardenOrOffice && (
                                                            <td className="py-2 sm:py-2.5 px-2.5 sm:px-3.5 text-[var(--theme-text-primary)] whitespace-nowrap font-medium">
                                                                {formatYear(log.year)}
                                                            </td>
                                                        )}
                                                        <td className="py-2 sm:py-2.5 px-2.5 sm:px-3.5 whitespace-nowrap">
                                                            {status(log)}
                                                        </td>
                                                        <td className="py-2 sm:py-2.5 px-2.5 sm:px-3.5 text-[var(--theme-text-secondary)] min-w-[180px]">{log.actedBy || "—"}</td>
                                                        <td className="py-2 sm:py-2.5 px-2.5 sm:px-3.5 text-[var(--theme-text-faint)] text-[10px] sm:text-[11px] font-mono whitespace-nowrap">
                                                            {when(log)}
                                                        </td>
                                                    </tr>
                                                ))}
                                                </React.Fragment>
                                                ))}
                                            </tbody>
                                        </table>
                                    </div>
                                    </>
                                );
                            })()}
                        </div>

                        {/* Pagination & Footer (Always fixed at bottom) */}
                        <div className="flex-shrink-0 mt-2 sm:mt-3 pt-2.5 sm:pt-3 border-t border-[var(--theme-border)] flex flex-wrap items-center justify-between gap-2 text-[11px] sm:text-xs text-[var(--theme-text-secondary)]">
                            {/* Rows Per Page (Drop-up Menu opening UPWARDS) & Record Counts */}
                            <div className="flex items-center gap-3 flex-wrap">
                                <div className="relative" ref={pageSizeRef}>
                                    <div className="flex items-center gap-1.5">
                                        <span className="text-[var(--theme-text-faint)] font-medium text-[10px] sm:text-xs">Rows:</span>
                                        <button
                                            type="button"
                                            id="page-size-toggle-btn"
                                            onClick={() => setIsPageSizeOpen((prev) => !prev)}
                                            className="flex items-center gap-1.5 bg-[var(--theme-card-muted)] hover:bg-[var(--theme-bg-soft)] border border-[var(--theme-border)] rounded-md px-2 py-0.5 sm:py-1 text-[11px] sm:text-xs text-[var(--theme-text-primary)] transition-all cursor-pointer shadow-sm"
                                        >
                                            <span>{size}</span>
                                            <FiChevronUp size={12} className={`text-[var(--theme-text-secondary)] transition-transform duration-150 ${isPageSizeOpen ? "rotate-180" : ""}`} />
                                        </button>
                                    </div>

                                    {/* Drop-up Menu opening TOP */}
                                    <AnimatePresence>
                                        {isPageSizeOpen && (
                                            <motion.div
                                                initial={{ opacity: 0, y: 6, scale: 0.95 }}
                                                animate={{ opacity: 1, y: 0, scale: 1 }}
                                                exit={{ opacity: 0, y: 6, scale: 0.95 }}
                                                transition={{ duration: 0.12 }}
                                                className="absolute bottom-full mb-1.5 left-0 z-50 min-w-[72px] bg-[var(--theme-card-muted)] border border-[var(--theme-border)] rounded-xl shadow-2xl overflow-hidden py-1 backdrop-blur-md"
                                            >
                                                {[10, 20, 50, 100].map((option) => (
                                                    <button
                                                        key={option}
                                                        type="button"
                                                        onClick={() => {
                                                            setSize(option);
                                                            setIsPageSizeOpen(false);
                                                        }}
                                                        className={`w-full text-left px-3 py-1 text-[11px] sm:text-xs font-semibold transition-colors flex items-center justify-between ${
                                                            size === option
                                                                ? `${t.bg} ${t.text} font-bold`
                                                                : "text-[var(--theme-text-primary)] hover:bg-[var(--theme-bg-soft)] hover:text-[var(--theme-text-primary)]"
                                                        }`}
                                                    >
                                                        {option}
                                                    </button>
                                                ))}
                                            </motion.div>
                                        )}
                                    </AnimatePresence>
                                </div>

                                {totalElements > 0 && (
                                    <span className="text-[var(--theme-text-faint)] text-[10px] sm:text-xs">
                                        {page * size + 1}–{Math.min((page + 1) * size, totalElements)} of {totalElements}
                                    </span>
                                )}
                            </div>

                            {/* Pagination Buttons */}
                            <div className="flex items-center gap-1 ml-auto">
                                <button
                                    disabled={page === 0}
                                    onClick={() => setPage(p => Math.max(0, p - 1))}
                                    className="flex items-center gap-0.5 px-2 py-1 rounded-md sm:rounded-lg bg-[var(--theme-bg-soft)] text-[var(--theme-text-secondary)] hover:bg-[var(--theme-card-muted)] hover:text-[var(--theme-text-primary)] disabled:opacity-20 disabled:pointer-events-none transition-all font-semibold uppercase text-[10px] tracking-wider"
                                >
                                    <FiChevronLeft size={12} />
                                    Prev
                                </button>

                                <div className="flex items-center gap-1">
                                    {totalPages <= 1 ? (
                                        <span className="px-2 py-0.5 text-[11px] font-bold text-[var(--theme-text-secondary)]">Page 1</span>
                                    ) : (
                                        Array.from({ length: totalPages }, (_, idx) => {
                                            if (
                                                totalPages <= 5 ||
                                                idx === 0 ||
                                                idx === totalPages - 1 ||
                                                (idx >= page - 1 && idx <= page + 1)
                                            ) {
                                                return (
                                                    <button
                                                        key={idx}
                                                        onClick={() => setPage(idx)}
                                                        className={`min-w-[24px] sm:min-w-[28px] h-6 sm:h-7 rounded-md sm:rounded-lg text-[10px] sm:text-xs font-semibold transition-all ${
                                                            page === idx
                                                                ? `${t.bg} ${t.text} border ${t.border} shadow-sm font-bold`
                                                                : "bg-[var(--theme-bg-soft)] text-[var(--theme-text-secondary)] hover:bg-[var(--theme-card-muted)] hover:text-[var(--theme-text-primary)]"
                                                        }`}
                                                    >
                                                        {idx + 1}
                                                    </button>
                                                );
                                            }
                                            if (
                                                (idx === 1 && page > 2) ||
                                                (idx === totalPages - 2 && page < totalPages - 3)
                                            ) {
                                                return <span key={idx} className="px-0.5 text-[var(--theme-text-faint)] text-[10px]">…</span>;
                                            }
                                            return null;
                                        })
                                    )}
                                </div>

                                <button
                                    disabled={page >= totalPages - 1 || totalPages <= 1}
                                    onClick={() => setPage(p => Math.min(totalPages - 1, p + 1))}
                                    className="flex items-center gap-0.5 px-2 py-1 rounded-md sm:rounded-lg bg-[var(--theme-bg-soft)] text-[var(--theme-text-secondary)] hover:bg-[var(--theme-card-muted)] hover:text-[var(--theme-text-primary)] disabled:opacity-20 disabled:pointer-events-none transition-all font-semibold uppercase text-[10px] tracking-wider"
                                >
                                    Next
                                    <FiChevronRight size={12} />
                                </button>
                            </div>
                        </div>
                    </motion.div>
                </div>
            )}
        </AnimatePresence>
    );
}

