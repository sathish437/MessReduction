import React, { useCallback, useEffect, useRef, useState } from "react";
import { useSearchParams } from "react-router-dom";
import { FiAlertCircle, FiArrowRight } from "react-icons/fi";
import { exchangeStaffSsoCode, exchangeStudentSsoCode, getStaffDashboardRoute } from "./services/authService";
import AuthShell, { AuthCardHeader } from "./components/AuthShell";

function SsoCallback({ onNavigate }) {
  const [searchParams] = useSearchParams();
  const hasExchangedRef = useRef(false);

  const [status, setStatus] = useState("loading"); // loading | choose | error
  const [error, setError] = useState("");
  const isStaff = searchParams.get("type") === "staff";
  // Staff holding several Mess Reduction positions: [{position, role, label}]
  const [positions, setPositions] = useState([]);
  const [choosing, setChoosing] = useState(false);

  const goTo = useCallback(
    (path) => {
      if (onNavigate) {
        onNavigate(path);
      } else {
        window.location.replace(path);
      }
    },
    [onNavigate]
  );

  useEffect(() => {
    if (hasExchangedRef.current) return;
    hasExchangedRef.current = true;

    const code = searchParams.get("code");
    if (!code) {
      setStatus("error");
      setError("Missing SSO authorization code. Please sign in again.");
      return;
    }

    const runExchange = async () => {
      if (isStaff) {
        await runStaffExchange(code, null);
        return;
      }
      try {
        // Mobile and register numbers come from the GCES Hostel profile; nothing is asked here.
        await exchangeStudentSsoCode(code);
        goTo("/student-dashboard");
      } catch (err) {
        const msg =
          err.response?.data?.message ||
          err.message ||
          "SSO sign-in failed or expired. Please sign in manually.";
        setStatus("error");
        setError(msg);
      }
    };

    runExchange();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [searchParams, goTo]);

  async function runStaffExchange(code, position) {
    try {
      const data = await exchangeStaffSsoCode(code, position);
      const route = getStaffDashboardRoute(data.role, data.username);
      if (route) {
        goTo(route);
      } else {
        setStatus("error");
        setError("Your account has no Mess Reduction dashboard. Please contact the Hostel Office.");
      }
    } catch (err) {
      const body = err.response?.data;
      if (err.response?.status === 409 && body?.code === "CHOOSE_POSITION" && Array.isArray(body.positions) && body.positions.length) {
        setPositions(body.positions);
        setStatus("choose");
        return;
      }
      setStatus("error");
      setError(body?.message || err.message || "SSO sign-in failed or expired. Please sign in manually.");
    }
  }

  const choosePosition = async (position) => {
    setChoosing(true);
    await runStaffExchange(searchParams.get("code"), position);
    setChoosing(false);
  };

  return (
    <AuthShell
      onNavigate={onNavigate}
      backTo={isStaff ? "/staff-login" : "/student-login"}
      backLabel={isStaff ? "Staff Sign In" : "Student Sign In"}
      maxWidth="430px"
      footerNote="Hostel SSO"
    >
      <div className="panel p-6 sm:p-7">
        {status === "loading" && (
          <div className="flex flex-col items-center justify-center py-8 text-center">
            <div
              className="mb-4 h-8 w-8 animate-spin rounded-full border-2"
              style={{
                borderColor: "var(--theme-border-strong)",
                borderTopColor: "var(--color-accent)",
              }}
            />
            <h2 className="text-base font-semibold text-[var(--theme-text-primary)]">
              Signing you in…
            </h2>
            <p className="mt-1 text-xs text-[var(--theme-text-secondary)]">
              Verifying your GCES Hostel session and loading your dashboard.
            </p>
          </div>
        )}

        {status === "error" && (
          <div className="flex flex-col gap-4">
            <AuthCardHeader
              eyebrow="Hostel SSO"
              title="Sign-in could not be completed"
              subtitle="Your single sign-on session was invalid or has expired."
              icon={<FiAlertCircle size={18} />}
            />
            <div
              role="alert"
              className="flex items-start gap-2 rounded-[var(--radius-md)] px-3 py-2.5 text-xs font-medium"
              style={{
                background: "var(--color-danger-soft)",
                border: "1px solid var(--color-danger-border)",
                color: "var(--color-danger)",
              }}
            >
              <FiAlertCircle className="mt-[1px] shrink-0" size={14} />
              <span>{error}</span>
            </div>
            <button
              type="button"
              onClick={() => goTo(isStaff ? "/staff-login" : "/student-login")}
              className="btn btn-primary w-full"
            >
              {isStaff ? "Go to Staff Sign In" : "Go to Student Sign In"}
              <FiArrowRight size={15} />
            </button>
          </div>
        )}

        {status === "choose" && (
          <div className="flex flex-col gap-4">
            <AuthCardHeader
              eyebrow="Hostel SSO"
              title="Choose a position"
              subtitle="You hold more than one Mess Reduction responsibility. Choose the one to work in now."
            />
            <div className="flex flex-col gap-2">
              {positions.map((p) => (
                <button
                  key={p.position}
                  type="button"
                  disabled={choosing}
                  onClick={() => choosePosition(p.position)}
                  className="btn btn-secondary w-full justify-between text-left"
                >
                  <span>{p.label}</span>
                  <FiArrowRight size={15} />
                </button>
              ))}
            </div>
          </div>
        )}

      </div>
    </AuthShell>
  );
}

export default SsoCallback;
