// The reasons students could already choose from; "Other" asks for a description.
export const REASONS = [
  "Going to home",
  "Going to hospital",
  "Attending symposium",
  "Attending conference",
  "Attending workshop",
  "Industrial visit",
  "Sports event",
];
export const OTHER = "Other";

export const EMPTY_FORM = {
  year: "",
  room: "",
  leaveDate: "",
  leaveTime: "",
  arrivalDate: "",
  arrivalTime: "",
  reason: "",
  otherReason: "",
  additionalRemarks: "",
};

/** Builds form values from an existing request (for edit and resubmit, or to prefill year and room). */
export function formFromRequest(req, { schedule = true } = {}) {
  if (!req) return { ...EMPTY_FORM };
  const known = REASONS.includes(req.reason);
  return {
    ...EMPTY_FORM,
    year: req.year ? String(req.year) : "",
    room: req.roomNo != null ? String(req.roomNo) : "",
    ...(schedule
      ? {
          leaveDate: req.leaveDate || "",
          leaveTime: (req.leaveTime || "").slice(0, 5),
          arrivalDate: req.arrivalDate || "",
          arrivalTime: (req.arrivalTime || "").slice(0, 5),
          reason: req.reason ? (known ? req.reason : OTHER) : "",
          otherReason: req.reason && !known ? req.reason : "",
          additionalRemarks: req.additionalRemarks || "",
        }
      : {}),
  };
}

