import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import apiClient from "../api/apiClient";
import { getCookie } from "../utils/cookieUtils";
import useBulkOperation from "../hooks/useBulkOperation";
import { errorMessage, yearNumber } from "../lib/requests";
import { deputyScope } from "./roles";

function normalise(r, fallbackStatus) {
  return {
    ...r,
    id: r.formId,
    yearNum: yearNumber(r.year ?? r.studentDetails?.year),
    name: r.name || r.studentDetails?.name || "",
    department: r.department || r.dept || r.studentDetails?.department || "",
    registerNo: r.registerNo || r.studentDetails?.registerNo || "",
    phone: r.phoneNo || r.phone || r.studentDetails?.phoneNo || "",
    currentStatus: r.currentStatus || fallbackStatus,
  };
}

/**
 * Data and actions for one staff role's review queue.
 * Mirrors the endpoints and optimistic updates of the previous role pages.
 */
export default function useReviewQueue(role, { serverGender = "ALL", serverYear = "ALL" } = {}) {
  const [requests, setRequests] = useState([]);
  const [counts, setCounts] = useState(null);
  const [yearCounts, setYearCounts] = useState(null);
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState(null);
  const [processingIds, setProcessingIds] = useState(() => new Set());
  const bulk = useBulkOperation();
  const username = getCookie("staffUsername");
  // username is a dependency so a switch to another position re-reads its stored scope.
  // eslint-disable-next-line react-hooks/exhaustive-deps
  const scope = useMemo(() => (role.key === "deputy" ? deputyScope() : null), [role.key, username]);
  const firstLoad = useRef(true);

  const inScope = useCallback(
    (form) => {
      if (!scope) return true;
      if (form.assignedDeputyWarden === username) return true;
      const genderOk = !form.gender || form.gender === scope.gender;
      return genderOk && Number(form.year) === scope.year;
    },
    [scope, username]
  );

  const refresh = useCallback(
    async ({ signal, silent = true } = {}) => {
      if (!silent) setLoading(true);
      try {
        const opts = signal ? { signal } : {};
        const calls = [
          apiClient.get(role.listUrl({ username, gender: serverGender, year: serverYear }), opts),
          apiClient.get(role.countsUrl(username), opts),
          role.yearCountUrl ? apiClient.get(role.yearCountUrl, opts) : Promise.resolve(null),
        ];
        const [list, countRes, yearRes] = await Promise.all(calls);
        if (signal?.aborted) return;
        const rows = (Array.isArray(list.data) ? list.data : [])
          .filter(inScope)
          .map((r) => normalise(r, role.pendingStatus));
        const unique = new Map();
        rows.forEach((r) => unique.set(r.id, r));
        setRequests(Array.from(unique.values()));
        setCounts(countRes?.data || null);
        if (yearRes) setYearCounts(yearRes.data || null);
        setLoadError(null);
      } catch (err) {
        if (signal?.aborted || err?.name === "CanceledError") return;
        setLoadError(errorMessage(err, "The review queue could not be loaded."));
      } finally {
        if (!signal?.aborted) {
          setLoading(false);
          firstLoad.current = false;
        }
      }
    },
    [role, username, serverGender, serverYear, inScope]
  );

  useEffect(() => {
    const controller = new AbortController();
    refresh({ signal: controller.signal, silent: !firstLoad.current });
    return () => controller.abort();
  }, [refresh]);

  /** Fetch one form (deputy only has this endpoint) and merge it into the queue. */
  const fetchOne = useCallback(
    async (formId) => {
      if (!role.singleFormEndpoint) return requests.find((r) => r.id === formId) || null;
      const res = await apiClient.get(`/api/hostelStaff/staff/${role.api}/form/${formId}`);
      if (!res?.data) return null;
      const form = normalise(res.data, role.pendingStatus);
      if (form.currentStatus === role.pendingStatus && inScope(res.data)) {
        setRequests((prev) => (prev.some((r) => r.id === form.id) ? prev.map((r) => (r.id === form.id ? form : r)) : [form, ...prev]));
      }
      return form;
    },
    [role, requests, inScope]
  );

  const lock = (id, on) =>
    setProcessingIds((prev) => {
      const next = new Set(prev);
      if (on) next.add(id);
      else next.delete(id);
      return next;
    });

  const bumpCounts = (pendingDelta, otherKey, otherDelta) =>
    setCounts((prev) =>
      prev
        ? {
            ...prev,
            [role.pendingCountKey]: Math.max(0, (prev[role.pendingCountKey] || 0) + pendingDelta),
            [otherKey]: (prev[otherKey] || 0) + otherDelta,
          }
        : prev
    );

  const approvedKey = role.key === "deputy" ? "pendingWarden" : role.key === "warden" ? "pendingOffice" : "approved";

  /** Returns { ok, message }. */
  const approve = async (id, edit) => {
    if (processingIds.has(id) || bulk.isBulkProcessing) return { ok: false };
    lock(id, true);
    try {
      await apiClient.patch(`/api/hostelStaff/staff/${role.api}/${id}?action=${edit ? "EditAndApprove" : "Approve"}`, edit);
      setRequests((prev) => prev.filter((r) => r.id !== id));
      bumpCounts(-1, approvedKey, 1);
      refresh();
      return { ok: true };
    } catch (err) {
      if (err.noReply) refresh(); // it may have been approved: show what the server has
      return { ok: false, message: errorMessage(err, "The request could not be approved.") };
    } finally {
      lock(id, false);
    }
  };

  const reject = async (id, reason) => {
    if (processingIds.has(id) || bulk.isBulkProcessing) return { ok: false };
    lock(id, true);
    try {
      await apiClient.patch(`/api/hostelStaff/staff/${role.api}/${id}/reject`, { rejectReason: reason });
      setRequests((prev) => prev.filter((r) => r.id !== id));
      bumpCounts(-1, role.rejectedCountKey, 1);
      refresh();
      return { ok: true };
    } catch (err) {
      if (err.noReply) refresh();
      return { ok: false, message: errorMessage(err, "The request could not be rejected.") };
    } finally {
      lock(id, false);
    }
  };

  const bulkApprove = async (ids) => {
    if (!ids.length || bulk.isBulkProcessing) return { ok: false };
    bulk.startBulkOperation("APPROVE", ids.length, "Approving requests");
    try {
      await apiClient.patch(`/api/hostelStaff/staff/${role.api}/bulk?action=Approve`, ids);
      const done = new Set(ids);
      setRequests((prev) => prev.filter((r) => !done.has(r.id)));
      bumpCounts(-ids.length, approvedKey, ids.length);
      bulk.completeSuccess(ids.length, ids.length);
      refresh();
      return { ok: true };
    } catch (err) {
      const message = errorMessage(err, "Bulk approval failed.");
      bulk.completeFailure(message);
      refresh();
      return { ok: false, message };
    }
  };

  const bulkReject = async (ids, reason) => {
    if (!ids.length || bulk.isBulkProcessing) return { ok: false };
    bulk.startBulkOperation("REJECT", ids.length, "Rejecting requests");
    try {
      const res = await apiClient.patch(`/api/hostelStaff/staff/${role.api}/bulk-reject`, { formIds: ids, rejectReason: reason });
      const rejected = res.data?.rejected || 0;
      const failed = res.data?.failed || 0;
      const selected = res.data?.selected || ids.length;
      const done = new Set(ids);
      setRequests((prev) => prev.filter((r) => !done.has(r.id)));
      bumpCounts(-(rejected || ids.length), role.rejectedCountKey, rejected || ids.length);
      if (failed > 0) bulk.completePartial(selected, rejected, failed);
      else bulk.completeSuccess(rejected, selected);
      refresh();
      return { ok: true, rejected, failed, selected };
    } catch (err) {
      const message = errorMessage(err, "Bulk rejection failed.");
      bulk.completeFailure(message);
      refresh();
      return { ok: false, message };
    }
  };

  /** Replaces one request with the server's copy (for example after the office records a verification). */
  const updateRequest = useCallback(
    (dto) => {
      if (!dto || dto.formId == null) return;
      setRequests((prev) => prev.map((r) => (r.id === dto.formId ? normalise({ ...r, ...dto }, r.currentStatus) : r)));
    },
    []
  );

  return {
    username,
    scope,
    requests,
    updateRequest,
    counts,
    yearCounts,
    loading,
    loadError,
    refresh,
    fetchOne,
    processingIds,
    approve,
    reject,
    bulkApprove,
    bulkReject,
    bulk,
  };
}
