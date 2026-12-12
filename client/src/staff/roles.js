// Per-role configuration for the staff review workspace.
// Endpoints and log roles are exactly those the previous per-role pages used.

/** deputyWarden1-4 review male students of years 1-4, deputyWarden5-8 female students. */
export function deputyScope(position) {
  const m = /^deputyWarden([1-8])$/.exec(position || "");
  if (!m) return null;
  const n = Number(m[1]);
  return n <= 4 ? { gender: "MALE", year: n } : { gender: "FEMALE", year: n - 4 };
}

export const ROLES = {
  deputy: {
    key: "deputy",
    title: "Deputy warden",
    api: "deputyWarden",
    pendingStatus: "PendingDeputyWarden",
    pendingCountKey: "pendingDeputyWarden",
    rejectedCountKey: "rejectedDeputyWarden",
    logRole: "DeputyWarden",
    logTitles: { Approved: "Deputy Warden Approved", Rejected: "Deputy Warden Rejected" },
    approveLabel: "Approve and forward",
    approveHint: "The request moves to the warden for review.",
    nextStage: "warden",
    sse: true,
    singleFormEndpoint: true,
    autoAccept: true,
    reports: false,
    filters: { gender: false, year: false, serverFilters: false },
    countsUrl: () => "/api/hostelStaff/staff/dashboard-count",
    yearCountUrl: "/api/hostelStaff/staff/deputyWarden/year-count",
    listUrl: () => "/api/hostelStaff/staff/deputyWarden",
  },
  warden: {
    key: "warden",
    title: "Warden",
    api: "warden",
    pendingStatus: "PendingWarden",
    pendingCountKey: "pendingWarden",
    rejectedCountKey: "rejectedWarden",
    logRole: "Warden",
    logTitles: { Approved: "Warden Approved", Rejected: "Warden Rejected" },
    approveLabel: "Approve and forward",
    approveHint: "The request moves to the hostel office. The student is asked to visit the office with their latest mess bill receipt.",
    nextStage: "hostel office",
    sse: true,
    singleFormEndpoint: false,
    autoAccept: true,
    reports: false,
    filters: { gender: true, year: true, serverFilters: true },
    countsUrl: (username) => `/api/hostelStaff/staff/dashboard-count/warden?userName=${encodeURIComponent(username || "")}`,
    yearCountUrl: null,
    listUrl: ({ username, gender, year }) => {
      const params = new URLSearchParams({ userName: username || "" });
      if (gender && gender !== "ALL") params.set("gender", gender);
      if (year && year !== "ALL") params.set("year", String(year));
      return `/api/hostelStaff/staff/warden?${params.toString()}`;
    },
  },
  office: {
    key: "office",
    title: "Hostel office",
    api: "office",
    pendingStatus: "PendingOffice",
    pendingCountKey: "pendingOffice",
    rejectedCountKey: "rejectedOffice",
    logRole: "Office",
    logTitles: { Approved: "Office Approved", Rejected: "Office Rejected" },
    approveLabel: "Confirm reduction",
    approveHint: "This is the final approval, after the in-person verification. The mess reduction is recorded for the student.",
    nextStage: null,
    sse: false,
    singleFormEndpoint: false,
    autoAccept: false,
    reports: true,
    filters: { gender: true, year: true, serverFilters: false },
    countsUrl: () => `/api/hostelStaff/staff/dashboard-count?t=${Date.now()}`,
    yearCountUrl: "/api/hostelStaff/staff/office/year-count",
    listUrl: () => `/api/hostelStaff/staff/office?t=${Date.now()}`,
  },
};
