import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { Home, FilePlus2, History, ArrowRight, Pencil, Trash2, CalendarRange, Info, CircleAlert, Clock3, CheckCircle2, XCircle, ChevronRight, Plus } from "lucide-react";
import AppLayout from "./components/AppLayout";
import Toast from "./components/Toast";
import ConfirmModal from "./components/ConfirmModal";
import apiClient from "./api/apiClient";
import { logoutStudent } from "./services/authService";
import { useStudentTrackSse } from "./hooks/useStudentTrackSse";
import { Dialog, Sheet } from "./ui/Dialog";
import { Button, Card, EmptyState, Field, KeyValue, Notice, PageHeader, Skeleton, StatusPill } from "./ui/kit";
import MonthGroups from "./ui/MonthGroups";
import StatusTimeline from "./ui/StatusTimeline";
import RequestForm from "./student/RequestForm";
import { EMPTY_FORM, formFromRequest } from "./student/formModel";
import {
  addDaysIso,
  daysBetween,
  errorMessage,
  formatDate,
  formatDateTime,
  formatTime,
  genderLabel,
  isApproved,
  isPending,
  isRejected,
  monthSummary,
  rejectedStageOf,
  stageLabel,
  statusMeta,
  todayIso,
} from "./lib/requests";

/** A request stops being "current" the day after the student returns. */
const isExpired = (form) => !!form?.arrivalDate && addDaysIso(form.arrivalDate, 1) <= todayIso();

function LeaveSummary({ form, large = false }) {
  const days = daysBetween(form.leaveDate, form.arrivalDate);
  return (
    <div className={`flex items-center gap-3 ${large ? "" : "text-[13px]"}`}>
      <CalendarRange size={large ? 18 : 15} className="shrink-0 text-[var(--theme-text-faint)]" aria-hidden="true" />
      <p className="tnum text-[var(--theme-text-primary)]">
        <span className={large ? "text-[15px] font-semibold" : "font-medium"}>
          {formatDate(form.leaveDate, { weekday: large })} – {formatDate(form.arrivalDate, { weekday: large })}
        </span>
        {days != null && <span className="text-[var(--theme-text-secondary)]"> · {days} {days === 1 ? "day" : "days"}</span>}
      </p>
    </div>
  );
}

function CurrentRequest({ form, tracking, onTrack, onEdit, onNew, onDelete, busy, nextEligible }) {
  const status = tracking?.currentStatus || form.currentStatus;
  const meta = statusMeta(status);
  const rejected = isRejected(status);
  const approved = isApproved(status);
  const expired = status === "Expired";
  const rejectedBy = rejected ? stageLabel(rejectedStageOf({ ...form, currentStatus: status, rejectedBy: tracking?.rejectedBy })) : null;
  const reason = tracking?.rejectionReason || form.rejectReason;
  const rejector = tracking?.rejectedByName || form.decisions?.findLast((d) => d.action === "Rejected")?.by;

  const headline = approved
    ? "Your mess reduction is approved"
    : rejected
      ? `Rejected by the ${rejectedBy.toLowerCase()}`
      : expired
      ? "Expired"
      : status === "PendingOffice"
        ? form.officeVerified
          ? "Verified at the hostel office"
          : "Visit the hostel office"
        : `With the ${meta.short.toLowerCase()} for review`;
  const Icon = approved ? CheckCircle2 : rejected ? XCircle : Clock3;
  const tone = approved ? "success" : rejected ? "danger" : expired ? "info" : "warning";

  return (
    <section className="panel overflow-hidden" aria-labelledby="current-request-title">
      <div className="flex items-start gap-4 p-5 sm:p-6">
        <span
          className="hidden h-10 w-10 shrink-0 items-center justify-center rounded-full border sm:flex"
          style={{ background: `var(--color-${tone}-soft)`, borderColor: `var(--color-${tone}-border)`, color: `var(--color-${tone})` }}
          aria-hidden="true"
        >
          <Icon size={20} />
        </span>
        <div className="min-w-0 flex-1">
          <div className="flex items-center justify-between gap-2">
            <p className="eyebrow">Current request</p>
            <StatusPill status={status} short className="sm:hidden" />
          </div>
          <h2 id="current-request-title" className="mt-1 text-[18px] font-semibold tracking-[-0.01em] text-[var(--theme-text-primary)]">
            {headline}
          </h2>
          <div className="mt-2 space-y-1">
            <LeaveSummary form={form} large />
            <p className="text-[13px] text-[var(--theme-text-secondary)]">
              {form.reason}
              {form.submittedAt ? ` · submitted ${formatDateTime(form.submittedAt)}` : ""}
            </p>
          </div>
        </div>
        <StatusPill status={status} className="hidden self-start sm:inline-flex" />
      </div>

      {rejected && (
        <div className="px-5 pb-1 sm:px-6">
          <Notice tone="danger" icon={CircleAlert} title={rejector ? `Reason given by ${rejector}` : `Reason from the ${rejectedBy.toLowerCase()}`}>
            <span className="whitespace-pre-line break-words">{reason || "No reason was recorded."}</span>
          </Notice>
        </div>
      )}
      {expired && (
        <div className="px-5 pb-1 sm:px-6">
          <Notice tone="info" icon={Info}>
            This request was not approved by the end of your leaving day ({formatDate(form.leaveDate)}), so it closed by itself. Your mess bill is not reduced for these days. You can send a new request.
          </Notice>
        </div>
      )}
      {status === "PendingOffice" && (
        <div className="px-5 pb-1 sm:px-6">
          <Notice tone={form.officeVerified ? "info" : "warning"} icon={Info}>
            {form.officeVerified
              ? "The hostel office has checked your visit and receipt. Your request is waiting for its final approval."
              : "Visit the hostel office in person with your latest mess bill payment receipt. The office gives its final approval only after checking it. If your mess reduction falls during your examinations, also bring your hall ticket."}
          </Notice>
        </div>
      )}
      {approved && (
        <div className="px-5 pb-1 sm:px-6">
          <Notice tone="info" icon={Info}>
            Your mess reduction is confirmed by the hostel office.
            {nextEligible ? ` You can submit your next request from ${formatDate(nextEligible)}.` : ""}
          </Notice>
        </div>
      )}

      <div className="grid gap-6 p-5 sm:p-6 md:grid-cols-[minmax(0,1fr)_auto] md:items-end">
        <StatusTimeline form={{ ...form, currentStatus: status }} tracking={tracking} />
        <div className="flex flex-col gap-2 sm:flex-row md:flex-col">
          {rejected && (
            <>
              <Button variant="primary" icon={Pencil} onClick={onEdit} disabled={busy}>
                Edit and resubmit
              </Button>
              <Button variant="secondary" icon={Plus} onClick={onNew} disabled={busy}>
                Start a new request
              </Button>
            </>
          )}
          {expired && (
            <Button variant="primary" icon={Plus} onClick={onNew} disabled={busy}>
              Start a new request
            </Button>
          )}
          <Button variant="ghost" iconRight={ArrowRight} onClick={onTrack}>
            View details
          </Button>
          {!approved && !expired && (
            <Button variant="danger-outline" icon={Trash2} onClick={onDelete} loading={busy}>
              Delete request
            </Button>
          )}
        </div>
      </div>
    </section>
  );
}

function RequestDetails({ form, studentId, open, onClose }) {
  const [fetched, setFetched] = useState({ formId: null, data: null });

  useEffect(() => {
    if (!open || !form?.formId || !studentId) return undefined;
    let cancelled = false;
    const formId = form.formId;
    apiClient
      .get(`/api/student-form/StudentForm/${studentId}/${formId}/tracking`)
      .then((res) => !cancelled && setFetched({ formId, data: res.data }))
      .catch(() => !cancelled && setFetched({ formId, data: null }));
    return () => {
      cancelled = true;
    };
  }, [open, form?.formId, studentId]);

  const loading = !!form && fetched.formId !== form.formId;
  const tracking = loading ? null : fetched.data;
  const status = tracking?.currentStatus || form?.currentStatus;
  const reason = tracking?.rejectionReason || form?.rejectReason;

  return (
    <Sheet open={open && !!form} onClose={onClose} title="Request details" subtitle={form ? <StatusPill status={status} /> : null} width={520}>
      {form && (
        <div className="space-y-6 px-5 py-5 sm:px-6">
          <div className="rounded-[var(--radius-lg)] border border-[var(--theme-border)] bg-[var(--theme-card-muted)] p-4">
            <LeaveSummary form={form} large />
            <p className="mt-1 pl-[30px] text-[12.5px] text-[var(--theme-text-secondary)]">
              Leaves {formatTime(form.leaveTime)} · returns {formatTime(form.arrivalTime)}
            </p>
          </div>
          {isRejected(status) && (
            <Notice tone="danger" title="Reason for rejection">
              <span className="whitespace-pre-line break-words">{reason || "No reason was recorded."}</span>
            </Notice>
          )}
          <div>
            <h3 className="section-label mb-3">Progress</h3>
            {loading ? <Skeleton className="h-40 w-full" /> : <StatusTimeline form={form} tracking={tracking} />}
          </div>
          <div>
            {form.dateChanges?.length > 0 && <section className="mb-4">
              <h3 className="section-label mb-3">Date corrections</h3>
              {form.dateChanges.map((change, i) => <p key={i} className="mb-2 text-sm break-words whitespace-pre-line">{change}</p>)}
            </section>}
            <h3 className="section-label mb-3">Request details</h3>
            <KeyValue
              items={[
                { label: "Reason", value: form.reason, span: true },
                form.additionalRemarks && { label: "Additional remarks", value: form.additionalRemarks, span: true },
                { label: "Room", value: form.roomNo, mono: true },
                { label: "Year", value: form.year ? `${form.year}` : null },
                { label: "Submitted", value: formatDateTime(form.submittedAt) },
                form.totalHolidays != null && { label: "Reduction days counted", value: form.totalHolidays, mono: true },
              ]}
            />
          </div>
        </div>
      )}
    </Sheet>
  );
}

export default function MessReductionPage() {
  const [studentId, setStudentId] = useState(null);
  const [student, setStudent] = useState(null);
  const [forms, setForms] = useState([]);
  const [limits, setLimits] = useState(null);
  const [extraRequests, setExtraRequests] = useState([]);
  const [tracking, setTracking] = useState(null);
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState(null);
  const [tab, setTab] = useState("home");
  const [editing, setEditing] = useState(null); // form being edited and resubmitted
  const [formSeed, setFormSeed] = useState(0);
  const [submitting, setSubmitting] = useState(false);
  const [submitError, setSubmitError] = useState(null);
  const [deleting, setDeleting] = useState(false);
  const [confirm, setConfirm] = useState(null); // { kind: 'delete' | 'logout', formId }
  const [extraOpen, setExtraOpen] = useState(false);
  const [extraReason, setExtraReason] = useState("");
  const [extraTouched, setExtraTouched] = useState(false);
  const [requestingExtra, setRequestingExtra] = useState(false);
  const [detailsFor, setDetailsFor] = useState(null);
  const [toast, setToast] = useState(null);
  const notify = useCallback((message, type = "success", title) => setToast({ message, type, title }), []);

  useEffect(() => {
    try {
      const user = JSON.parse(sessionStorage.getItem("currentUser") || "null");
      if (user?.studentId && sessionStorage.getItem("token")) setStudentId(user.studentId);
      else setLoading(false);
    } catch {
      setLoading(false);
    }
  }, []);

  const fetchLimits = useCallback(async (id) => {
    try {
      const res = await apiClient.get(`/api/student-form/limits/${id}`);
      setLimits(res.data);
    } catch {
      /* the limit panel shows nothing rather than a wrong number */
    }
  }, []);

  const fetchStudent = useCallback(
    async (id = studentId) => {
      if (!id) return;
      try {
        const res = await apiClient.get(`/api/student-form/Student/${id}`);
        const data = res?.data || null;
        setStudent(data);
        const list = Array.isArray(data?.reductionForms) ? data.reductionForms : [];
        setForms([...list].sort((a, b) => (b.formId || 0) - (a.formId || 0)));
        setLoadError(null);
        fetchLimits(id);
      } catch (err) {
        setLoadError(errorMessage(err, "Your details could not be loaded."));
      } finally {
        setLoading(false);
      }
    },
    [studentId, fetchLimits]
  );

  useEffect(() => {
    if (studentId) fetchStudent(studentId);
  }, [studentId, fetchStudent]);

  useEffect(() => {
    if (!studentId) return undefined;
    const onRefresh = () => fetchStudent(studentId);
    window.addEventListener("app-notification-refresh", onRefresh);
    return () => window.removeEventListener("app-notification-refresh", onRefresh);
  }, [studentId, fetchStudent]);

  const fetchExtra = useCallback(async () => {
    if (!studentId) return;
    try {
      const res = await apiClient.get(`/api/student-form/extra-submission/${studentId}`);
      if (Array.isArray(res.data)) setExtraRequests(res.data);
    } catch {
      /* keep the last known state */
    }
  }, [studentId]);

  useEffect(() => {
    if (!studentId) return undefined;
    fetchExtra();
    const id = setInterval(() => {
      if (!document.hidden) fetchExtra();
    }, 15000);
    return () => clearInterval(id);
  }, [studentId, fetchExtra]);

  const todayExtra = useMemo(() => {
    const today = new Date().toDateString();
    return extraRequests
      .filter((r) => r.createdAt && new Date(r.createdAt).toDateString() === today)
      .sort((a, b) => new Date(b.createdAt) - new Date(a.createdAt))[0];
  }, [extraRequests]);

  useEffect(() => {
    if (todayExtra?.status === "APPROVED" && studentId) fetchLimits(studentId);
  }, [todayExtra?.status, studentId, fetchLimits]);

  // The current request is the newest one the student has not yet returned from.
  const current = useMemo(() => forms.find((f) => !isExpired(f)) || forms[0] || null, [forms]);

  useEffect(() => {
    if (!current?.formId || !studentId) {
      setTracking(null);
      return;
    }
    apiClient
      .get(`/api/student-form/StudentForm/${studentId}/${current.formId}/tracking`)
      .then((res) => setTracking(res.data))
      .catch(() => {});
  }, [current?.formId, current?.currentStatus, studentId]);

  // Re-check once a request passes its return date, as before.
  const checkedExpired = useRef(new Set());
  useEffect(() => {
    const expired = forms.find((f) => isExpired(f) && !checkedExpired.current.has(f.formId));
    if (expired && studentId) {
      checkedExpired.current.add(expired.formId);
      fetchStudent(studentId);
    }
  }, [forms, studentId, fetchStudent]);

  const onTrackUpdate = useCallback(
    (event) => {
      if (!event) return;
      if (event.tracking) setTracking(event.tracking);
      if (event.formId && event.currentStatus) {
        setForms((prev) =>
          prev.map((f) =>
            f.formId === event.formId
              ? {
                  ...f,
                  currentStatus: event.currentStatus,
                  rejectReason: event.tracking?.rejectionReason || f.rejectReason,
                  rejectedAt: event.tracking?.rejectedTime || f.rejectedAt,
                  rejectedStage: event.tracking?.rejectedBy || f.rejectedStage,
                }
              : f
          )
        );
      }
      if (studentId) fetchStudent(studentId);
    },
    [studentId, fetchStudent]
  );
  const { disconnect: disconnectSse } = useStudentTrackSse({ studentId, onTrackUpdate });

  const status = current ? tracking?.currentStatus || current.currentStatus : null;
  const inProgress = !!current && isPending(status);
  const approvedCurrent = !!current && isApproved(status);
  const nextEligible = approvedCurrent && current.arrivalDate && !isExpired(current) ? addDaysIso(current.arrivalDate, 1) : null;
  const totalAllowed = limits?.totalAllowed ?? (todayExtra?.status === "APPROVED" ? 4 : 3);
  const used = limits?.dailyCount ?? 0;
  const limitReached = limits?.limitReached ?? used >= totalAllowed;

  /** Why a new request cannot be started right now, or null. */
  const hostelBlocked = student?.hostel?.blockedReason;
  const blocker = hostelBlocked
    ? { title: "Your hostel details are incomplete", text: hostelBlocked }
    : editing
    ? null
    : inProgress
      ? { title: "You already have a request in review", text: "Wait for a decision, or delete the current request to submit a different one." }
      : nextEligible
        ? { title: "Your current reduction is still running", text: `You can submit your next request from ${formatDate(nextEligible)}.` }
        : limitReached
          ? { title: "Daily submission limit reached", text: `You have used ${used} of ${totalAllowed} submissions today.` }
          : null;

  const startNew = () => {
    setEditing(null);
    setSubmitError(null);
    setFormSeed((s) => s + 1);
    setTab("apply");
  };
  const startEdit = (form) => {
    setEditing(form);
    setSubmitError(null);
    setFormSeed((s) => s + 1);
    setTab("apply");
  };

  const initialValues = useMemo(() => {
    return editing ? formFromRequest(editing) : { ...EMPTY_FORM };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [editing, formSeed]);

  const submit = async (payload) => {
    if (!studentId) {
      setSubmitError("Your session has ended. Sign in again to continue.");
      return;
    }
    setSubmitting(true);
    setSubmitError(null);
    try {
      const url = editing
        ? `/api/student-form/StudentForm/${studentId}/${editing.formId}/resubmit`
        : `/api/student-form/StudentForm/${studentId}`;
      await apiClient.post(url, payload);
      notify(
        "You can follow its progress on the home page.",
        "success",
        editing ? "Request resubmitted" : "Request submitted"
      );
      setEditing(null);
      setTab("home");
      await fetchStudent(studentId);
    } catch (err) {
      if (err.noReply) fetchStudent(studentId); // it may have been saved: show what the server has
      setSubmitError(errorMessage(err, "The request could not be submitted. Check the details and try again."));
    } finally {
      setSubmitting(false);
    }
  };

  const doDelete = async (formId) => {
    setConfirm(null);
    setDeleting(true);
    try {
      await apiClient.delete(`/api/student-form/StudentForm/${studentId}/${formId}`);
      notify("The request was deleted.", "success", "Deleted");
      await fetchStudent(studentId);
    } catch (err) {
      notify(errorMessage(err, "The request could not be deleted."), "error", err.noReply ? "Not confirmed" : "Not deleted");
      if (err.noReply) fetchStudent(studentId);
    } finally {
      setDeleting(false);
    }
  };

  const requestExtra = async () => {
    setExtraTouched(true);
    if (!extraReason.trim()) return;
    setRequestingExtra(true);
    try {
      await apiClient.post(`/api/student-form/extra-submission/${studentId}`, { reason: extraReason.trim() });
      notify("The hostel office will decide today.", "success", "Extra submission requested");
      setExtraOpen(false);
      setExtraReason("");
      fetchExtra();
      fetchStudent(studentId);
    } catch (err) {
      notify(errorMessage(err, "The request could not be sent."), "error");
      setExtraOpen(false);
    } finally {
      setRequestingExtra(false);
    }
  };

  const signOut = () => {
    setConfirm(null);
    try {
      disconnectSse?.();
    } catch {
      /* already closed */
    }
    logoutStudent();
  };

  const firstName = (student?.name || "").split(/\s+/)[0];
  const navItems = [
    { key: "home", label: "Home", icon: Home },
    { key: "apply", label: editing ? "Edit request" : "New request", mobileLabel: editing ? "Edit" : "Apply", icon: FilePlus2 },
    { key: "history", label: "History", icon: History, badge: forms.length || undefined },
  ];
  const titles = { home: "Home", apply: editing ? "Edit and resubmit" : "New request", history: "Request history" };

  const limitCard = (
    <Card title="Today's submissions" description="Each submission or resubmission counts toward the daily limit.">
      <div className="space-y-3 p-5">
        {limits ? (
          <>
            <div className="flex items-baseline justify-between">
              <span className="tnum text-[22px] font-semibold text-[var(--theme-text-primary)]">
                {used}
                <span className="text-[14px] font-medium text-[var(--theme-text-faint)]"> / {totalAllowed}</span>
              </span>
              <span className="text-[12.5px] text-[var(--theme-text-secondary)]">{limitReached ? "Limit reached" : `${Math.max(0, totalAllowed - used)} left today`}</span>
            </div>
            <div className="flex gap-1.5" aria-hidden="true">
              {Array.from({ length: totalAllowed }).map((_, i) => (
                <span key={i} className={`h-1.5 flex-1 rounded-full ${i < used ? "bg-[var(--color-accent)]" : "bg-[var(--theme-border)]"}`} />
              ))}
            </div>
          </>
        ) : (
          <Skeleton className="h-10 w-full" />
        )}
        {todayExtra ? (
          <Notice
            tone={todayExtra.status === "APPROVED" ? "success" : todayExtra.status === "REJECTED" ? "danger" : "warning"}
            title={
              todayExtra.status === "APPROVED"
                ? "Extra submission granted"
                : todayExtra.status === "REJECTED"
                  ? "Extra submission declined"
                  : "Extra submission requested"
            }
          >
            {todayExtra.status === "APPROVED"
              ? "The hostel office granted one more submission today."
              : todayExtra.status === "REJECTED"
                ? "The hostel office declined your request."
                : "Waiting for the hostel office."}
          </Notice>
        ) : (
          limitReached && (
            <Button size="sm" onClick={() => setExtraOpen(true)} className="w-full">
              Request an extra submission
            </Button>
          )
        )}
      </div>
    </Card>
  );

  const profileCard = (
    <Card title="Your details" description="From the hostel records.">
      <div className="p-5">
        <KeyValue
          columns={1}
          items={[
            { label: "Register number", value: student?.registerNo, mono: true },
            { label: "Roll number", value: student?.rollNo, mono: true },
            { label: "Department", value: student?.department },
            { label: "Gender", value: genderLabel(student?.gender) },
            { label: "Phone", value: student?.phoneNo, mono: true },
          ]}
        />
      </div>
    </Card>
  );

  return (
    <AppLayout
      roleTag="Student"
      pageTitle={titles[tab]}
      breadcrumbs={["Student", titles[tab]]}
      navItems={navItems}
      activeNav={tab}
      onNavChange={(key) => (key === "apply" && !editing ? startNew() : setTab(key))}
      userInfo={{ name: student?.name || "Student", role: student?.registerNo ? `${student.registerNo} · ${student.department || ""}` : "Student" }}
      onLogout={() => setConfirm({ kind: "logout" })}
    >
      <Toast toast={toast} onClose={() => setToast(null)} />

      {loading ? (
        <div className="space-y-4" aria-busy="true" aria-label="Loading">
          <Skeleton className="h-8 w-64" />
          <Skeleton className="h-56 w-full" />
          <Skeleton className="h-32 w-full" />
        </div>
      ) : loadError && !student ? (
        <div className="panel">
          <EmptyState icon={CircleAlert} title="Your details could not be loaded" action={<Button onClick={() => fetchStudent(studentId)}>Try again</Button>}>
            {loadError}
          </EmptyState>
        </div>
      ) : (
        <>
          {tab === "home" && (
            <div className="space-y-6">
              <PageHeader
                title={firstName ? `Hello, ${firstName}` : "Mess reduction"}
                description="Request a mess bill reduction for the days you are away from the hostel."
                actions={
                  !current || (!inProgress && !nextEligible) ? (
                    <Button variant="primary" icon={Plus} onClick={startNew} disabled={!!blocker}>
                      New request
                    </Button>
                  ) : null
                }
              />
              <div className="grid grid-cols-1 gap-5 lg:grid-cols-[minmax(0,1fr)_320px]">
                <div className="min-w-0 space-y-5">
                  {current ? (
                    <CurrentRequest
                      form={current}
                      tracking={tracking}
                      busy={deleting}
                      nextEligible={nextEligible}
                      onTrack={() => setDetailsFor(current)}
                      onEdit={() => startEdit(current)}
                      onNew={startNew}
                      onDelete={() => setConfirm({ kind: "delete", formId: current.formId })}
                    />
                  ) : (
                    <div className="panel">
                      <EmptyState
                        icon={FilePlus2}
                        title="No requests yet"
                        action={
                          <Button variant="primary" icon={Plus} onClick={startNew} disabled={!!blocker}>
                            Start a request
                          </Button>
                        }
                      >
                        Going home or away for an event? Tell the hostel when you leave and return, and your mess bill is reduced once the request is approved.
                      </EmptyState>
                    </div>
                  )}
                  {blocker && !hostelBlocked && limitReached && !inProgress && !nextEligible && (
                    <Notice tone="warning" icon={CircleAlert} title={blocker.title}>
                      {blocker.text}
                    </Notice>
                  )}
                </div>
                <div className="space-y-5">
                  {limitCard}
                  {profileCard}
                </div>
              </div>
            </div>
          )}

          {tab === "apply" && (
            <div className="mx-auto max-w-3xl space-y-5">
              <PageHeader
                title={editing ? "Edit and resubmit" : "New mess reduction request"}
                description={
                  editing
                    ? "Correct the details and resubmit. The request starts again from the stage that rejected it."
                    : "Tell us when you leave and when you return."
                }
              />
              {editing && (editing.rejectReason || tracking?.rejectionReason) && (
                <Notice tone="danger" icon={CircleAlert} title="Why it was rejected">
                  {editing.rejectReason || tracking?.rejectionReason}
                </Notice>
              )}
              {blocker ? (
                <div className="panel">
                  <EmptyState
                    icon={Clock3}
                    title={blocker.title}
                    action={
                      !hostelBlocked && limitReached && !inProgress && !nextEligible && !todayExtra ? (
                        <Button onClick={() => setExtraOpen(true)}>Request an extra submission</Button>
                      ) : (
                        <Button onClick={() => setTab("home")}>Back to home</Button>
                      )
                    }
                  >
                    {blocker.text}
                  </EmptyState>
                </div>
              ) : (
                <div className="panel">
                  <RequestForm
                    key={`${editing?.formId || "new"}-${formSeed}`}
                    initial={initialValues}
                    hostel={student?.hostel}
                    editing={!!editing}
                    submitting={submitting}
                    serverError={submitError}
                    onSubmit={submit}
                    onCancel={() => {
                      setEditing(null);
                      setSubmitError(null);
                      setTab("home");
                    }}
                  />
                </div>
              )}
            </div>
          )}

          {tab === "history" && (
            <div className="space-y-5">
              <PageHeader title="Request history" description="Every request you have submitted, by the month you leave." />
              <div className="panel overflow-hidden">
                {forms.length === 0 ? (
                  <EmptyState icon={History} title="No requests yet" action={<Button onClick={startNew}>Start a request</Button>}>
                    Requests you submit appear here with their decisions.
                  </EmptyState>
                ) : (
                  <MonthGroups items={forms} dateOf={(f) => f.leaveDate} summary={monthSummary}>
                    {(list) => (
                  <ul className="divide-y divide-[var(--theme-border)]">
                    {list.map((f) => (
                      <li key={f.formId}>
                        <button
                          type="button"
                          onClick={() => setDetailsFor(f)}
                          className="flex w-full items-center gap-4 px-5 py-4 text-left transition-colors hover:bg-[var(--theme-card-muted)]"
                        >
                          <span className="min-w-0 flex-1">
                            <LeaveSummary form={f} />
                            <span className="mt-1 block truncate pl-[27px] text-[12.5px] text-[var(--theme-text-secondary)]">
                              {f.reason}
                              {f.submittedAt ? ` · submitted ${formatDate(f.submittedAt)}` : ""}
                            </span>
                          </span>
                          <StatusPill status={f.currentStatus} className="hidden sm:inline-flex" />
                          <StatusPill status={f.currentStatus} short className="sm:hidden" />
                          <ChevronRight size={16} className="shrink-0 text-[var(--theme-text-faint)]" aria-hidden="true" />
                        </button>
                      </li>
                    ))}
                  </ul>
                    )}
                  </MonthGroups>
                )}
              </div>
            </div>
          )}
        </>
      )}

      <RequestDetails form={detailsFor} studentId={studentId} open={!!detailsFor} onClose={() => setDetailsFor(null)} />

      <ConfirmModal
        isOpen={confirm?.kind === "delete"}
        title="Delete this request?"
        message="The request is withdrawn from review and cannot be restored. You can submit a new one afterwards."
        confirmText="Delete request"
        confirmVariant="danger"
        loading={deleting}
        onConfirm={() => doDelete(confirm.formId)}
        onClose={() => setConfirm(null)}
      />
      <ConfirmModal
        isOpen={confirm?.kind === "logout"}
        title="Sign out?"
        message="You will need to sign in again to see your requests."
        confirmText="Sign out"
        confirmVariant="primary"
        onConfirm={signOut}
        onClose={() => setConfirm(null)}
      />

      <Dialog
        open={extraOpen}
        onClose={() => !requestingExtra && setExtraOpen(false)}
        dismissible={!requestingExtra}
        title="Request an extra submission"
        description="The hostel office can allow one more submission today."
        icon={FilePlus2}
        footer={
          <>
            <Button variant="secondary" onClick={() => setExtraOpen(false)} disabled={requestingExtra}>
              Cancel
            </Button>
            <Button variant="primary" onClick={requestExtra} loading={requestingExtra}>
              Send request
            </Button>
          </>
        }
      >
        <Field label="Why do you need another submission?" required error={extraTouched && !extraReason.trim() ? "Enter a reason." : null}>
          {(p) => (
            <textarea
              {...p}
              data-autofocus
              rows={3}
              maxLength={300}
              value={extraReason}
              onChange={(e) => setExtraReason(e.target.value)}
              className="w-full resize-y"
            />
          )}
        </Field>
      </Dialog>
    </AppLayout>
  );
}
