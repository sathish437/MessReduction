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

// Year and room are not on the form: the server takes them from the hostel records.
export const EMPTY_FORM = {
  leaveDate: "",
  leaveTime: "",
  arrivalDate: "",
  arrivalTime: "",
  reason: "",
  otherReason: "",
  additionalRemarks: "",
};

/** Builds form values from an existing request, to correct and resubmit it. */
export function formFromRequest(req) {
  if (!req) return { ...EMPTY_FORM };
  const known = REASONS.includes(req.reason);
  return {
    ...EMPTY_FORM,
    leaveDate: req.leaveDate || "",
    leaveTime: (req.leaveTime || "").slice(0, 5),
    arrivalDate: req.arrivalDate || "",
    arrivalTime: (req.arrivalTime || "").slice(0, 5),
    reason: req.reason ? (known ? req.reason : OTHER) : "",
    otherReason: req.reason && !known ? req.reason : "",
    additionalRemarks: req.additionalRemarks || "",
  };
}

