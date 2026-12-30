import { useCallback, useEffect, useState } from "react";
import { BriefcaseBusiness } from "lucide-react";
import apiClient from "../api/apiClient";
import { Avatar, Badge, Button, Card, EmptyState, Notice, Skeleton } from "../ui/kit";
import { errorMessage } from "../lib/requests";

const WORK = {
  DeputyWarden: "Checks requests first, for this hostel and year.",
  Warden: "Reviews requests the deputy warden approved.",
  Office: "Gives the final approval after the student's visit.",
  ADMIN: "Sees every student's mess reduction history.",
};

/** Who is signed in and every Mess Reduction role they hold now. */
export default function StaffProfile() {
  const [profile, setProfile] = useState(null);
  const [error, setError] = useState(null);

  const load = useCallback(() => {
    apiClient.get("/api/staff/profile")
      .then((res) => { setProfile(res.data); setError(null); })
      .catch((err) => setError(errorMessage(err, "Your profile could not be loaded.")));
  }, []);
  useEffect(load, [load]);

  if (error) {
    return <Notice tone="danger" title="Could not load your profile" action={<Button size="sm" onClick={load}>Try again</Button>}>{error}</Notice>;
  }
  if (!profile) {
    return <div className="panel space-y-3 p-5" role="status" aria-label="Loading"><Skeleton className="h-6 w-48" /><Skeleton className="h-4 w-64" /></div>;
  }
  return (
    <div className="max-w-2xl space-y-5">
      <section className="panel flex items-center gap-4 p-5">
        <Avatar name={profile.name} size={56} />
        <div className="min-w-0">
          <h2 className="break-words text-[18px] font-semibold text-[var(--theme-text-primary)]">{profile.name}</h2>
          <p className="text-[14px] text-[var(--theme-text-secondary)]">{profile.positionLabel}</p>
          <p className="tnum text-[12.5px] text-[var(--theme-text-faint)]">Staff ID {profile.staffId}</p>
        </div>
      </section>
      <Card title="Your roles" description="The hostel office gives and changes these in GCES Office.">
        {profile.roles.length === 0 ? (
          <EmptyState compact icon={BriefcaseBusiness} title="No roles now" />
        ) : (
          <ul className="divide-y divide-[var(--theme-border)]">
            {profile.roles.map((r) => (
              <li key={r.position} className="flex items-center gap-3 px-5 py-4">
                <div className="min-w-0 flex-1">
                  <p className="text-[14px] font-semibold text-[var(--theme-text-primary)]">{r.label}</p>
                  <p className="text-[12.5px] text-[var(--theme-text-secondary)]">{WORK[r.role]}</p>
                </div>
                {r.position === profile.position && <Badge tone="success">Using now</Badge>}
              </li>
            ))}
          </ul>
        )}
        {profile.roles.length > 1 && (
          <p className="border-t border-[var(--theme-border)] px-5 py-3 text-[12.5px] text-[var(--theme-text-secondary)]">
            To work in another role, sign out, sign in again and choose it.
          </p>
        )}
      </Card>
    </div>
  );
}
