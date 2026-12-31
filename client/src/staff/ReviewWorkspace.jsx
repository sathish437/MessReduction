import { useCallback, useEffect, useMemo, useState } from "react";
import { LayoutDashboard, ListChecks, FileBarChart2, Settings2, RefreshCw, ArrowRight, Inbox, CheckCircle2, XCircle, Layers, History, UserRound } from "lucide-react";
import AppLayout from "../components/AppLayout";
import Toast from "../components/Toast";
import ConfirmModal from "../components/ConfirmModal";
import BulkOperationProgress from "../components/BulkOperationProgress";
import AutoAcceptSettingsCard from "../components/AutoAcceptSettingsCard";
import SseNotificationToast from "../components/SseNotificationToast";
import ActivityLogModal from "../ActivityLogModal";
import { useSseNotifications } from "../hooks/useSseNotifications";
import { getActiveDepartments } from "../api/departmentService";
import { logout } from "../services/authService";
import { Button, Card, PageHeader, StatTile, Badge } from "../ui/kit";
import { daysBetween, formatDate, formatRelative, genderLabel, yearLabel } from "../lib/requests";
import useReviewQueue from "./useReviewQueue";
import RequestQueue from "./RequestQueue";
import RequestSheet from "./RequestSheet";
import RejectDialog from "./RejectDialog";
import OfficeReports from "./OfficeReports";
import StaffProfile from "./StaffProfile";

function readStaffPerson() {
  try {
    return JSON.parse(localStorage.getItem("staff_data") || "{}");
  } catch {
    return {};
  }
}

/** Mounted only for roles that receive live request events. */
function LiveRequests({ onNewRequest, onView, onUnread }) {
  const { notifications, unreadCount, dismissNotification } = useSseNotifications({ onNewRequest });
  useEffect(() => onUnread(unreadCount), [unreadCount, onUnread]);
  return (
    <SseNotificationToast
      notifications={notifications}
      onDismiss={dismissNotification}
      onViewRequest={(item) => {
        dismissNotification(item.applicationId);
        onView(item);
      }}
    />
  );
}

const sum = (obj, keys) => keys.reduce((t, k) => t + (Number(obj?.[k]) || 0), 0);

export default function ReviewWorkspace({ role }) {
  const person = useMemo(readStaffPerson, []);
  const [view, setView] = useState("overview");
  const [filters, setFilters] = useState({ search: "", dept: "ALL", gender: "ALL", year: "ALL", sort: "oldest" });
  const q = useReviewQueue(role, role.filters.serverFilters ? { serverGender: filters.gender, serverYear: filters.year } : {});
  const [selectedIds, setSelectedIds] = useState([]);
  const [page, setPage] = useState(1);
  const [pageSize, setPageSize] = useState(20);
  const [openId, setOpenId] = useState(null);
  const [extraForm, setExtraForm] = useState(null); // a form opened from a live event that is not in the list
  const [rejectTarget, setRejectTarget] = useState(null); // { ids, name }
  const [confirmBulk, setConfirmBulk] = useState(false);
  const [toast, setToast] = useState(null);
  const [log, setLog] = useState(null); // 'Approved' | 'Rejected'
  const [liveUnread, setLiveUnread] = useState(0);
  const [departments, setDepartments] = useState([]);

  const notify = useCallback((message, type = "success", title) => setToast({ message, type, title }), []);

  useEffect(() => {
    getActiveDepartments().then((list) => {
      if (Array.isArray(list)) setDepartments(list.map((d) => d.departmentCode).filter(Boolean));
    });
  }, []);

  useEffect(() => setPage(1), [filters, pageSize]);
  useEffect(() => setSelectedIds([]), [filters.dept, filters.gender, filters.year, view]);

  // Client-side filtering and sorting (warden gender/year are also sent to the server).
  const rows = useMemo(() => {
    const s = filters.search.trim().toLowerCase();
    const list = q.requests.filter((r) => {
      if (filters.dept !== "ALL" && r.department !== filters.dept) return false;
      if (role.filters.gender && filters.gender !== "ALL" && r.gender !== filters.gender) return false;
      if (role.filters.year && filters.year !== "ALL" && String(r.yearNum) !== filters.year) return false;
      if (!s) return true;
      return [r.name, r.registerNo, r.phone].some((v) => String(v || "").toLowerCase().includes(s));
    });
    const time = (v) => (v ? new Date(v).getTime() || 0 : 0);
    if (filters.sort === "newest") list.sort((a, b) => time(b.submittedAt) - time(a.submittedAt));
    else if (filters.sort === "leave") list.sort((a, b) => String(a.leaveDate).localeCompare(String(b.leaveDate)));
    else list.sort((a, b) => time(a.submittedAt) - time(b.submittedAt));
    return list;
  }, [q.requests, filters, role]);

  // Drop selections that left the queue.
  useEffect(() => {
    const live = new Set(q.requests.map((r) => r.id));
    setSelectedIds((prev) => (prev.every((id) => live.has(id)) ? prev : prev.filter((id) => live.has(id))));
  }, [q.requests]);

  const deptOptions = useMemo(() => {
    const set = new Set(departments);
    q.requests.forEach((r) => r.department && set.add(r.department));
    return Array.from(set).sort();
  }, [departments, q.requests]);

  const openIndex = rows.findIndex((r) => r.id === openId);
  const openRequest = openIndex >= 0 ? rows[openIndex] : extraForm && extraForm.id === openId ? extraForm : q.requests.find((r) => r.id === openId) || null;

  const closeSheet = () => {
    setOpenId(null);
    setExtraForm(null);
  };

  const advanceAfter = (id) => {
    const idx = rows.findIndex((r) => r.id === id);
    const next = idx >= 0 ? rows[idx + 1] || rows[idx - 1] : null;
    if (next && next.id !== id) setOpenId(next.id);
    else closeSheet();
  };

  const busyOpen = openId != null && q.processingIds.has(openId);

  const approveOpen = async (edit) => {
    const r = openRequest;
    if (!r) return;
    const res = await q.approve(r.id, edit);
    if (res.ok) {
      notify(role.nextStage ? `${r.name}'s request was forwarded to the ${role.nextStage}.` : `${r.name}'s mess reduction is confirmed.`, "success", role.nextStage ? "Approved" : "Confirmed");
      advanceAfter(r.id);
    } else if (res.message) notify(res.message, "error", "Not approved");
    return res;
  };

  const submitReject = async (reason) => {
    const target = rejectTarget;
    if (!target) return;
    if (target.ids.length === 1 && !target.bulk) {
      const id = target.ids[0];
      const res = await q.reject(id, reason);
      if (res.ok) {
        setRejectTarget(null);
        notify(`${target.name || "The student"} will see your reason and can resubmit.`, "success", "Request rejected");
        if (openId === id) advanceAfter(id);
      } else if (res.message) notify(res.message, "error", "Not rejected");
      return;
    }
    setRejectTarget(null);
    const res = await q.bulkReject(target.ids, reason);
    if (res.ok) {
      setSelectedIds([]);
      notify(
        res.failed > 0 ? `${res.rejected} rejected, ${res.failed} could not be rejected.` : `${res.rejected || target.ids.length} requests rejected.`,
        res.failed > 0 ? "warning" : "success",
        "Bulk rejection"
      );
    } else if (res.message) notify(res.message, "error", "Bulk rejection failed");
  };

  const runBulkApprove = async () => {
    const ids = [...selectedIds];
    setConfirmBulk(false);
    const res = await q.bulkApprove(ids);
    if (res.ok) {
      setSelectedIds([]);
      notify(role.nextStage ? `${ids.length} requests forwarded to the ${role.nextStage}.` : `${ids.length} reductions confirmed.`, "success", "Bulk approval");
    } else if (res.message) notify(res.message, "error", "Bulk approval failed");
  };

  // Live events (deputy warden and warden)
  const onNewRequest = useCallback(
    async (item) => {
      await q.refresh();
      if (role.singleFormEndpoint && item?.applicationId) {
        try {
          await q.fetchOne(item.applicationId);
        } catch {
          /* the refresh above already brought the queue up to date */
        }
      }
    },
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [q.refresh, q.fetchOne, role.singleFormEndpoint]
  );
  const onViewLive = async (item) => {
    setView("queue");
    if (!item?.applicationId) return;
    try {
      const form = await q.fetchOne(item.applicationId);
      if (form) {
        setExtraForm(form);
        setOpenId(form.id);
      }
    } catch {
      notify("That request could not be opened. It may already have been reviewed.", "warning");
    }
  };

  const counts = q.counts || {};
  const pendingCount = q.requests.length;

  const tiles =
    role.key === "deputy"
      ? [
          { label: "Waiting for you", value: counts.pendingDeputyWarden ?? pendingCount, tone: "warning", icon: Inbox, onClick: () => setView("queue") },
          { label: "Approved at your stage", value: sum(counts, ["pendingWarden", "pendingOffice", "approved", "rejectedWarden", "rejectedOffice"]), tone: "success", icon: CheckCircle2, hint: "View activity log", onClick: () => setLog("Approved") },
          { label: "Rejected by you", value: counts.rejectedDeputyWarden || 0, tone: "danger", icon: XCircle, hint: "View activity log", onClick: () => setLog("Rejected") },
          {
            label: "All requests",
            value: sum(counts, ["pendingDeputyWarden", "pendingWarden", "pendingOffice", "approved", "rejectedDeputyWarden", "rejectedWarden", "rejectedOffice"]),
            icon: Layers,
            hint: "Every stage, this cycle",
          },
        ]
      : role.key === "warden"
        ? [
            { label: "Waiting for you", value: counts.pendingWarden ?? pendingCount, tone: "warning", icon: Inbox, onClick: () => setView("queue") },
            { label: "Approved by you", value: sum(counts, ["pendingOffice", "approved"]), tone: "success", icon: CheckCircle2, hint: "View activity log", onClick: () => setLog("Approved") },
            { label: "Rejected by you", value: counts.rejectedWarden || 0, tone: "danger", icon: XCircle, hint: "View activity log", onClick: () => setLog("Rejected") },
            { label: "Reached your stage", value: sum(counts, ["pendingWarden", "pendingOffice", "approved", "rejectedWarden"]), icon: Layers, hint: "This cycle" },
          ]
        : [
            { label: "Waiting for confirmation", value: counts.pendingOffice ?? pendingCount, tone: "warning", icon: Inbox, onClick: () => setView("queue") },
            { label: "Confirmed", value: counts.approved || 0, tone: "success", icon: CheckCircle2, hint: "View activity log", onClick: () => setLog("Approved") },
            { label: "Rejected by the office", value: counts.rejectedOffice || 0, tone: "danger", icon: XCircle, hint: "View activity log", onClick: () => setLog("Rejected") },
            { label: "In earlier stages", value: sum(counts, ["pendingDeputyWarden", "pendingWarden"]), icon: Layers, hint: "Not yet with the office" },
          ];

  const scopeText = q.scope
    ? `${genderLabel(q.scope.gender)} students, ${yearLabel(q.scope.year)}`
    : role.key === "warden"
      ? "All years, before final confirmation"
      : role.key === "office"
        ? "Final confirmation of mess reductions"
        : null;

  const navItems = [
    { key: "overview", label: "Overview", icon: LayoutDashboard },
    { key: "queue", label: "Review queue", mobileLabel: "Queue", icon: ListChecks, badge: pendingCount || undefined },
    ...(role.reports ? [{ key: "reports", label: "Reports", icon: FileBarChart2 }] : []),
    ...(role.autoAccept ? [{ key: "automation", label: "Auto-approval", mobileLabel: "Automation", icon: Settings2 }] : []),
    { key: "history", label: "History", icon: History, onClick: () => setLog("Approved") },
    { key: "profile", label: "Profile", icon: UserRound },
  ];
  const titles = { overview: "Overview", queue: "Review queue", reports: "Reports", automation: "Auto-approval", profile: "Profile" };

  const oldest = useMemo(
    () => [...q.requests].sort((a, b) => new Date(a.submittedAt || 0) - new Date(b.submittedAt || 0)).slice(0, 5),
    [q.requests]
  );

  const firstName = (person.name || "").split(/\s+/)[0];
  const yearKeys = [
    ["firstYear", 1],
    ["secondYear", 2],
    ["thirdYear", 3],
    ["fourthYear", 4],
  ];

  return (
    <AppLayout
      roleTag={role.title}
      pageTitle={titles[view]}
      breadcrumbs={[role.title, titles[view]]}
      navItems={navItems.map((n) => (n.key === "queue" && liveUnread ? { ...n, badge: pendingCount + liveUnread } : n))}
      activeNav={view}
      onNavChange={setView}
      userInfo={{ name: person.name || q.username || role.title, role: person.positionLabel || role.title, userName: q.username }}
      onLogout={logout}
    >
      <Toast toast={toast} onClose={() => setToast(null)} />
      {role.sse && <LiveRequests onNewRequest={onNewRequest} onView={onViewLive} onUnread={setLiveUnread} />}

      {view === "overview" && (
        <div className="space-y-6">
          <PageHeader
            eyebrow={role.title}
            title={firstName ? `Welcome back, ${firstName}` : "Overview"}
            description={scopeText}
            actions={
              <Button variant="primary" iconRight={ArrowRight} onClick={() => setView("queue")}>
                Open review queue
              </Button>
            }
          />

          <div className="grid grid-cols-2 gap-3 sm:gap-4 xl:grid-cols-4">
            {tiles.map((t) => (
              <StatTile key={t.label} {...t} loading={q.loading && !q.counts} />
            ))}
          </div>

          <div className="grid grid-cols-1 gap-4 lg:grid-cols-3">
            <Card
              className="lg:col-span-2"
              title="Waiting longest"
              description={pendingCount ? `${pendingCount} ${pendingCount === 1 ? "request needs" : "requests need"} your decision` : "Nothing is waiting for you"}
              actions={
                pendingCount > 5 ? (
                  <Button size="sm" variant="ghost" iconRight={ArrowRight} onClick={() => setView("queue")}>
                    View all
                  </Button>
                ) : null
              }
            >
              {oldest.length === 0 ? (
                <p className="px-5 py-8 text-center text-[13px] text-[var(--theme-text-secondary)]">
                  {q.loading ? "Loading…" : "You are up to date. New requests appear here when they reach you."}
                </p>
              ) : (
                <ul className="divide-y divide-[var(--theme-border)]">
                  {oldest.map((r) => {
                    const days = daysBetween(r.leaveDate, r.arrivalDate);
                    return (
                      <li key={r.id}>
                        <button
                          type="button"
                          onClick={() => {
                            setView("queue");
                            setOpenId(r.id);
                          }}
                          className="flex w-full items-center gap-3 px-5 py-3 text-left transition-colors hover:bg-[var(--theme-card-muted)]"
                        >
                          <span className="min-w-0 flex-1">
                            <span className="block truncate text-[13.5px] font-semibold text-[var(--theme-text-primary)]">{r.name}</span>
                            <span className="tnum block truncate text-[12.5px] text-[var(--theme-text-secondary)]">
                              {r.department} · {yearLabel(r.yearNum)} · {formatDate(r.leaveDate, { year: false })} – {formatDate(r.arrivalDate, { year: false })}
                              {days != null ? ` (${days} d)` : ""}
                            </span>
                          </span>
                          <span className="shrink-0 text-[12px] text-[var(--theme-text-faint)]">{formatRelative(r.submittedAt)}</span>
                          <ArrowRight size={15} className="shrink-0 text-[var(--theme-text-faint)]" aria-hidden="true" />
                        </button>
                      </li>
                    );
                  })}
                </ul>
              )}
            </Card>

            <Card title="Approval path" description="Every request passes these stages in order.">
              <ol className="space-y-3 p-5">
                {[
                  ["Deputy warden", "Checks the request for the assigned year and hostel.", "deputy"],
                  ["Warden", "Reviews forwarded requests.", "warden"],
                  ["Hostel office", "Confirms the reduction and records it.", "office"],
                ].map(([title, text, key], i) => (
                  <li key={key} className="flex gap-3">
                    <span
                      className={`tnum flex h-6 w-6 shrink-0 items-center justify-center rounded-full text-[12px] font-semibold ${
                        key === role.key ? "bg-[var(--color-accent)] text-white" : "bg-[var(--theme-bg-soft)] text-[var(--theme-text-secondary)]"
                      }`}
                    >
                      {i + 1}
                    </span>
                    <span className="min-w-0">
                      <span className="flex items-center gap-2 text-[13.5px] font-semibold text-[var(--theme-text-primary)]">
                        {title}
                        {key === role.key && <Badge tone="accent">You</Badge>}
                      </span>
                      <span className="block text-[12.5px] text-[var(--theme-text-secondary)]">{text}</span>
                    </span>
                  </li>
                ))}
              </ol>
            </Card>
          </div>

          {q.yearCounts && (
            <Card title="Submissions by year" description={role.key === "deputy" ? "Requests received from your assigned year." : "All requests received this cycle, by year of study."}>
              <div className="grid grid-cols-2 divide-[var(--theme-border)] sm:grid-cols-4 sm:divide-x">
                {yearKeys
                  .filter(([, n]) => !q.scope || q.scope.year === n)
                  .map(([key, n]) => {
                    const waiting = q.requests.filter((r) => r.yearNum === n).length;
                    return (
                      <div key={key} className="px-5 py-4">
                        <p className="text-[12.5px] font-medium text-[var(--theme-text-secondary)]">{yearLabel(n)}</p>
                        <p className="tnum mt-1 text-[22px] font-semibold text-[var(--theme-text-primary)]">{q.yearCounts[key] ?? 0}</p>
                        <p className="tnum text-[12px] text-[var(--theme-text-faint)]">{waiting} waiting for you</p>
                      </div>
                    );
                  })}
              </div>
            </Card>
          )}
        </div>
      )}

      {view === "queue" && (
        <div className="space-y-5">
          <PageHeader
            title="Review queue"
            description={`Requests waiting at the ${role.title.toLowerCase()} stage. Open a request to see the full details and decide.`}
            actions={
              <Button icon={RefreshCw} onClick={() => q.refresh()} aria-label="Refresh queue">
                Refresh
              </Button>
            }
          />
          <RequestQueue
            role={role}
            rows={rows}
            totalInQueue={q.requests.length}
            loading={q.loading}
            loadError={q.loadError}
            onRetry={() => q.refresh({ silent: false })}
            filters={filters}
            setFilters={setFilters}
            departments={deptOptions}
            selectedIds={selectedIds}
            setSelectedIds={setSelectedIds}
            onOpen={setOpenId}
            page={page}
            setPage={setPage}
            pageSize={pageSize}
            setPageSize={setPageSize}
            onBulkApprove={() => setConfirmBulk(true)}
            onBulkReject={() => setRejectTarget({ ids: [...selectedIds], bulk: true })}
            bulkBusy={q.bulk.isBulkProcessing}
          />
        </div>
      )}

      {view === "reports" && role.reports && (
        <div className="space-y-5">
          <PageHeader title="Reports" description="Approved mess reductions for a period, ready to print or export." className="no-print" />
          <OfficeReports departments={deptOptions} notify={notify} />
        </div>
      )}

      {view === "automation" && role.autoAccept && (
        <div className="space-y-5">
          <PageHeader
            title="Auto-approval"
            description="Approve requests at your stage automatically for the dates, departments and years you choose."
          />
          <AutoAcceptSettingsCard role={role} scope={q.scope} onSaved={q.refresh} notify={notify} />
        </div>
      )}

      {view === "profile" && (
        <div className="space-y-5">
          <PageHeader title="Profile" description="Your details and the roles you hold in Mess Reduction." />
          <StaffProfile />
        </div>
      )}

      {/* The two keys must differ: with the same one React keeps a second panel that never closes. */}
      <RequestSheet key={`request-${openId}`}
        request={openRequest}
        role={role}
        open={openId != null}
        onClose={closeSheet}
        onApprove={approveOpen}
        onReject={() => openRequest && setRejectTarget({ ids: [openRequest.id], name: openRequest.name })}
        busy={busyOpen}
        onUpdated={q.updateRequest}
        position={openIndex >= 0 ? { index: openIndex, total: rows.length } : null}
        onStep={(d) => {
          const next = rows[openIndex + d];
          if (next) setOpenId(next.id);
        }}
      />

      <RejectDialog
        key={rejectTarget ? `reject-${rejectTarget.ids.join(",")}` : "reject-closed"}
        open={!!rejectTarget}
        count={rejectTarget?.ids.length || 1}
        studentName={rejectTarget?.name}
        names={rejectTarget?.bulk ? q.requests.filter((r) => rejectTarget.ids.includes(r.id)).map((r) => r.name) : undefined}
        busy={rejectTarget && rejectTarget.ids.length === 1 && q.processingIds.has(rejectTarget.ids[0])}
        onClose={() => setRejectTarget(null)}
        onSubmit={submitReject}
      />

      <ConfirmModal
        isOpen={confirmBulk}
        title={role.nextStage ? `Approve ${selectedIds.length} requests?` : `Confirm ${selectedIds.length} reductions?`}
        message={
          role.nextStage
            ? `The selected requests move to the ${role.nextStage}.`
            : "This is the final approval for every selected request."
        }
        confirmText={role.nextStage ? `Approve ${selectedIds.length}` : `Confirm ${selectedIds.length}`}
        confirmVariant="primary"
        onConfirm={runBulkApprove}
        onClose={() => setConfirmBulk(false)}
      />

      <BulkOperationProgress
        isOpen={q.bulk.bulkState.isOpen}
        status={q.bulk.bulkState.status}
        operationType={q.bulk.bulkState.operationType}
        title={q.bulk.bulkState.title}
        total={q.bulk.bulkState.total}
        processed={q.bulk.bulkState.processed}
        successCount={q.bulk.bulkState.successCount}
        failedCount={q.bulk.bulkState.failedCount}
        error={q.bulk.bulkState.error}
        onClose={q.bulk.closeProgress}
      />

      <ActivityLogModal
        isOpen={!!log}
        onClose={() => setLog(null)}
        actionType={log || "Approved"}
        onActionType={setLog}
        themeColor="blue"
        role={role.logRole}
      />
    </AppLayout>
  );
}
