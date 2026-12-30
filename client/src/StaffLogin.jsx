import React, { useState } from "react"
import { motion } from "framer-motion"
import { FiUser, FiArrowRight, FiShield, FiAlertCircle } from "react-icons/fi"
import apiClient from "./api/apiClient"
import { setStaffAuth, staffPersonFrom, getStaffDashboardRoute } from "./services/authService"
import PasswordInput from "./PasswordInput"
import AuthShell, { AuthCardHeader } from "./components/AuthShell"

const SSO_ERRORS = {
  sso_account_disabled: "Your GCES Hostel account is disabled. Please contact the Hostel Office.",
  sso_user_not_found: "Your GCES Hostel staff account was not found.",
  sso_expired: "The sign-in link expired. Please open Mess Reduction again from GCES Hostel.",
  sso_replay: "The sign-in link was already used. Please open Mess Reduction again from GCES Hostel.",
  sso_invalid_signature: "The sign-in link was not valid. Please open Mess Reduction again from GCES Hostel.",
  sso_invalid_request: "The sign-in link was not valid. Please open Mess Reduction again from GCES Hostel.",
  sso_not_configured: "Single sign-on is not configured. Please sign in with your staff ID and password.",
}

function ssoErrorFromUrl() {
  try {
    const code = new URLSearchParams(window.location.search).get("error")
    return code ? (SSO_ERRORS[code] || "Single sign-on failed. Please sign in with your staff ID and password.") : ""
  } catch {
    return ""
  }
}

function StaffLogin({ onNavigate }) {
  const [userName, setUserName] = useState("")
  const [password, setPassword] = useState("")
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState(() => ssoErrorFromUrl())
  // Set when the person holds several Mess Reduction positions: [{position, role, label, gender?, year?}]
  const [positions, setPositions] = useState(null)

  const finishLogin = (data) => {
    setStaffAuth(data.token, data.username, data.role, staffPersonFrom(data));
    const redirectRoute = getStaffDashboardRoute(data.role, data.username);
    if (redirectRoute && onNavigate) {
      onNavigate(redirectRoute);
    } else {
      setError('Your account has no Mess Reduction dashboard. Please contact the Hostel Office.');
    }
  };

  const signIn = async (position) => {
    setError("");
    setLoading(true);
    try {
      const response = await apiClient.post('/api/staff/login', {
        userName: userName.trim(),
        password,
        ...(position ? { position } : {}),
      });
      if (response.data?.token) {
        finishLogin(response.data);
      } else {
        setError('Sign in failed. Please check your staff ID and password.');
      }
    } catch (err) {
      const data = err.response?.data;
      if (err.response?.status === 409 && data?.code === 'CHOOSE_POSITION' && Array.isArray(data.positions) && data.positions.length) {
        setPositions(data.positions);
      } else {
        setError(data?.message || err.message || 'Sign in failed. Please try again.');
      }
    } finally {
      setLoading(false);
    }
  };

  const handleSubmit = (e) => {
    e.preventDefault();
    signIn(null);
  };

  if (positions) {
    return (
      <AuthShell onNavigate={onNavigate} backTo="/" backLabel="Portal home" maxWidth="410px" footerNote="Staff Portal · Authorised Access">
        <div className="panel p-6 sm:p-7">
          <AuthCardHeader
            eyebrow="Staff Portal"
            title="Choose a position"
            subtitle="You hold more than one Mess Reduction responsibility. Choose the one to work in now."
            icon={<FiShield size={18} />}
          />
          <div className="flex flex-col gap-2">
            {positions.map((p) => (
              <button
                key={p.position}
                type="button"
                disabled={loading}
                onClick={() => signIn(p.position)}
                className="btn btn-secondary w-full justify-between text-left"
              >
                <span>{p.label}</span>
                <FiArrowRight size={15} />
              </button>
            ))}
          </div>
          {error && (
            <div role="alert" className="mt-4 rounded-[var(--radius-md)] px-3 py-2.5 text-xs font-medium"
              style={{ background: 'var(--color-danger-soft)', border: '1px solid var(--color-danger-border)', color: 'var(--color-danger)' }}>
              {error}
            </div>
          )}
          <button type="button" className="btn btn-ghost mt-4 w-full" onClick={() => { setPositions(null); setPassword(""); }}>
            Back
          </button>
        </div>
      </AuthShell>
    )
  }

  return (
    <AuthShell onNavigate={onNavigate} backTo="/" backLabel="Portal home" maxWidth="410px" footerNote="Staff Portal · Authorised Access">
      <div className="panel p-6 sm:p-7">
        <AuthCardHeader
          eyebrow="Staff Portal"
          title="Staff sign in"
          subtitle="Use the staff ID the hostel office created for you in GCES Office, and your GCES Hostel password."
          icon={<FiShield size={18} />}
        />

        <form onSubmit={handleSubmit} className="flex flex-col gap-4">
          <div className="flex w-full flex-col gap-1.5 text-left">
            <label htmlFor="username-input" className="field-label">
              Staff ID
            </label>
            <div
              className="field-shell"
              style={{ borderColor: error && !userName ? 'var(--color-danger-border)' : undefined }}
            >
              <span
                className="shrink-0"
                style={{ color: error && !userName ? 'var(--color-danger)' : 'var(--theme-text-faint)' }}
              >
                <FiUser size={16} />
              </span>
              <input
                id="username-input"
                type="text"
                placeholder="Staff ID or email"
                value={userName}
                onChange={(e) => setUserName(e.target.value)}
                autoComplete="username"
                required
                className="w-full flex-1 bg-transparent font-medium focus:outline-none"
              />
            </div>
          </div>

          <div className="flex w-full flex-col gap-1.5 text-left">
            <label htmlFor="staff-password" className="field-label">
              Password
            </label>
            <PasswordInput
              id="staff-password"
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              required
              error={!!error}
            />
          </div>

          {error && (
            <div
              role="alert"
              className="flex items-start gap-2 rounded-[var(--radius-md)] px-3 py-2.5 text-xs font-medium"
              style={{
                background: 'var(--color-danger-soft)',
                border: '1px solid var(--color-danger-border)',
                color: 'var(--color-danger)'
              }}
            >
              <FiAlertCircle className="mt-[1px] shrink-0" size={14} />
              <span>
                {error}
                {/first-time setup/i.test(error) && (
                  <a className="mt-1.5 block font-semibold underline" href="https://gces-hostel.gces.net.in/#staff">
                    Open gces-hostel.gces.net.in
                  </a>
                )}
              </span>
            </div>
          )}

          <motion.button
            whileTap={loading ? {} : { scale: 0.995 }}
            type="submit"
            disabled={loading}
            className="btn btn-primary mt-1 w-full"
          >
            {loading ? (
              <>
                <span className="h-3.5 w-3.5 animate-spin rounded-full border-2 border-white/40 border-t-white" />
                Signing in…
              </>
            ) : (
              <>
                Sign in
                <FiArrowRight size={15} />
              </>
            )}
          </motion.button>
        </form>
      </div>

      <p className="mt-4 text-center text-[11px] leading-relaxed text-[var(--theme-text-faint)]">
        Use the same staff ID and password as the GCES Hostel app. Your Mess Reduction
        responsibilities are assigned by the Hostel Office in GCES Office.
      </p>
    </AuthShell>
  )
}

export default StaffLogin
