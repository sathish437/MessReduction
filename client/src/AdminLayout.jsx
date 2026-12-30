import { useTheme } from './context/ThemeContext';
import { FiSun, FiMoon, FiLogOut } from 'react-icons/fi';
import React, { useState, useEffect } from 'react';
import { initialsOf } from './lib/requests';
import { useLocation, useNavigate } from 'react-router-dom';
import { motion, AnimatePresence } from 'framer-motion';
import { MdPeople, MdPerson, MdMenu } from 'react-icons/md';
import { logout } from './services/authService';
import AdminStudents from './AdminStudents';
import StaffProfile from './staff/StaffProfile';
import logo from './assets/1000088399.png';

const readAdminPerson = () => {
  try {
    return JSON.parse(localStorage.getItem('staff_data') || '{}') || {};
  } catch {
    return {};
  }
};

const AdminLayout = () => {
  const [adminPerson] = useState(readAdminPerson);
  const { isDark, toggleTheme } = useTheme();

  const [sidebarOpen, setSidebarOpen] = useState(window.innerWidth >= 768);
  const [isMobile, setIsMobile] = useState(window.innerWidth < 768);

  useEffect(() => {
    const handleResize = () => {
      setIsMobile(window.innerWidth < 768);
      if (window.innerWidth < 768) {
        setSidebarOpen(false);
      } else {
        setSidebarOpen(true);
      }
    };
    window.addEventListener('resize', handleResize);
    return () => window.removeEventListener('resize', handleResize);
  }, []);

  const location = useLocation();
  const navigate = useNavigate();

  // Read-only: a history of each student's mess reductions. Students, positions, settings
  // and extra requests are all managed in GCES Office.
  const menuItems = [
    { path: '/admin/students', icon: <MdPeople size={19} />, label: 'Student reductions' },
    { path: '/admin/profile', icon: <MdPerson size={19} />, label: 'Profile' }
  ];

  const activeItem = menuItems.find(item => location.pathname.startsWith(item.path));

  const handleLogout = async () => {
    await logout();
  };

  const renderAdminContent = () => (activeItem?.path === '/admin/profile' ? <StaffProfile /> : <AdminStudents />);

  const expanded = isMobile ? true : sidebarOpen;

  return (
    <div className="relative flex min-h-screen w-full overflow-x-hidden bg-[var(--theme-bg)] text-[var(--theme-text-primary)]">
      {/* Desktop: sidebar background spans the whole page, so it never stops short on long pages */}
      {!isMobile && (
        <div
          aria-hidden="true"
          className="pointer-events-none absolute inset-y-0 left-0 z-0 border-r border-[var(--sidebar-border)] bg-[var(--sidebar-bg)] transition-[width] duration-200"
          style={{ width: sidebarOpen ? 260 : 76 }}
        />
      )}
      {/* Mobile Backdrop */}
      <AnimatePresence>
        {isMobile && sidebarOpen && (
          <motion.div
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            onClick={() => setSidebarOpen(false)}
            className="fixed inset-0 z-30 bg-black/50 backdrop-blur-[2px] md:hidden"
          />
        )}
      </AnimatePresence>

      {/* Sidebar */}
      <motion.aside
        initial={isMobile ? { x: -260 } : { width: 260 }}
        animate={isMobile ? { x: sidebarOpen ? 0 : -260, width: 260 } : { width: sidebarOpen ? 260 : 76, x: 0 }}
        transition={{ type: 'tween', duration: 0.2, ease: [0.22, 1, 0.36, 1] }}
        className="fixed top-0 bottom-0 left-0 z-40 flex h-screen h-[100dvh] min-h-screen flex-col border-r border-[var(--sidebar-border)]"
        style={{ background: 'var(--sidebar-bg)' }}
      >
        {/* Brand */}
        <div className="flex h-16 items-center justify-between gap-2 border-b border-[var(--sidebar-border)] px-4">
          <div className="flex min-w-0 items-center gap-2.5">
            <span className="flex h-9 w-9 shrink-0 items-center justify-center rounded-[var(--radius-md)] border border-[var(--theme-border)] bg-[var(--theme-card)]">
              <img src={logo} alt="GCES emblem" className="h-7 w-7 object-contain" />
            </span>
            <AnimatePresence>
              {expanded && (
                <motion.div
                  initial={{ opacity: 0 }}
                  animate={{ opacity: 1 }}
                  exit={{ opacity: 0 }}
                  className="min-w-0 leading-tight"
                >
                  <p className="truncate text-[10px] font-medium uppercase tracking-[0.12em] text-[var(--theme-text-faint)]">
                    Administration
                  </p>
                  <p className="truncate text-[13.5px] font-semibold text-[var(--theme-text-primary)]">Mess Reduction</p>
                </motion.div>
              )}
            </AnimatePresence>
          </div>
          {!isMobile && (
            <button
              onClick={() => setSidebarOpen(!sidebarOpen)}
              aria-label={sidebarOpen ? 'Collapse sidebar' : 'Expand sidebar'}
              className="shrink-0 rounded-[var(--radius-sm)] p-1.5 text-[var(--theme-text-faint)] transition-colors hover:bg-[var(--sidebar-hover)] hover:text-[var(--theme-text-primary)]"
            >
              <MdMenu size={18} />
            </button>
          )}
        </div>

        {/* Navigation */}
        <nav className="flex-1 space-y-0.5 overflow-y-auto p-2.5" aria-label="Administration sections">
          {menuItems.map((item) => {
            const isActive = location.pathname.startsWith(item.path);
            return (
              <button
                key={item.path}
                type="button"
                onClick={() => {
                  navigate(item.path);
                  if (isMobile) setSidebarOpen(false);
                }}
                aria-current={isActive ? 'page' : undefined}
                title={item.label}
                className={`relative flex w-full items-center rounded-[var(--radius-md)] px-3 py-2.5 text-left text-sm font-medium transition-all ${
                  isActive ? 'bg-[var(--sidebar-active)] text-[var(--sidebar-text-active)] font-semibold' : 'text-[var(--sidebar-text)] hover:bg-[var(--sidebar-hover)] hover:text-[var(--theme-text-primary)]'
                } ${expanded ? 'gap-3' : 'justify-center'}`}
              >
                {isActive && (
                  <motion.span
                    layoutId="admin-active-indicator"
                    className="absolute left-0 top-1/2 h-5 w-[3px] -translate-y-1/2 rounded-r-full bg-[var(--color-accent)]"
                  />
                )}
                <span className="shrink-0">{item.icon}</span>
                <AnimatePresence>
                  {expanded && (
                    <motion.span
                      initial={{ opacity: 0 }}
                      animate={{ opacity: 1 }}
                      exit={{ opacity: 0 }}
                      className="truncate text-[12.5px] font-medium"
                    >
                      {item.label}
                    </motion.span>
                  )}
                </AnimatePresence>
              </button>
            );
          })}
        </nav>

        {/* Footer actions */}
        <div className="mt-auto shrink-0 border-t border-[var(--sidebar-border)] p-2.5">
          <button
            onClick={handleLogout}
            className={`flex w-full items-center rounded-[var(--radius-md)] px-2.5 py-2.5 text-[var(--sidebar-text)] transition-colors hover:bg-[var(--color-danger-soft)] hover:text-[var(--color-danger)] ${
              expanded ? 'gap-3' : 'justify-center'
            }`}
            title="Sign out"
          >
            <FiLogOut size={18} />
            {expanded && <span className="truncate text-[12.5px] font-medium">Sign out</span>}
          </button>
        </div>
      </motion.aside>

      {/* Main Content Area */}
      <main
        className="relative flex min-h-screen min-h-[100dvh] w-full flex-1 flex-col overflow-hidden transition-[padding] duration-200"
        style={{
          paddingLeft: isMobile ? 0 : sidebarOpen ? 260 : 76
        }}
      >
        {/* Top Header */}
        <header className="z-10 flex h-16 shrink-0 items-center justify-between gap-3 border-b border-[var(--theme-border)] bg-[var(--theme-card)] px-3 sm:px-6">
          <div className="flex min-w-0 items-center gap-2.5">
            <button
              onClick={() => setSidebarOpen(true)}
              className="rounded-[var(--radius-sm)] p-2 text-[var(--theme-text-secondary)] transition-colors hover:bg-[var(--theme-bg-soft)] hover:text-[var(--theme-text-primary)] md:hidden"
              aria-label="Open sidebar"
            >
              <MdMenu size={20} />
            </button>
            <div className="min-w-0">
              <p className="text-[10px] font-medium uppercase tracking-[0.1em] text-[var(--theme-text-faint)]">
                Administration
              </p>
              <h1 className="truncate text-[15px] font-semibold tracking-tight text-[var(--theme-text-primary)]">
                {activeItem?.label || 'Student reductions'}
              </h1>
            </div>
          </div>

          <div className="flex shrink-0 items-center gap-1.5 sm:gap-2">
            <button
              onClick={toggleTheme}
              aria-label={isDark ? 'Switch to light theme' : 'Switch to dark theme'}
              className="flex h-9 w-9 items-center justify-center rounded-[var(--radius-sm)] border border-[var(--theme-border)] text-[var(--theme-text-secondary)] transition-colors hover:bg-[var(--theme-bg-soft)] hover:text-[var(--theme-text-primary)]"
            >
              {isDark ? <FiSun size={15} /> : <FiMoon size={15} />}
            </button>

            <div className="mx-1 hidden h-6 w-px bg-[var(--theme-border)] sm:block" />

            <div className="hidden text-right sm:block">
              <p className="text-[12px] font-semibold leading-tight text-[var(--theme-text-primary)]">{adminPerson.name || 'Administrator'}</p>
              <p className="text-[10.5px] leading-tight text-[var(--theme-text-secondary)]">{adminPerson.positionLabel || 'Administrator'}</p>
            </div>
            <span
              className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full text-[11.5px] font-semibold text-white"
              style={{ background: 'var(--theme-btn-primary)' }}
              aria-hidden="true"
            >
              {initialsOf(adminPerson.name || 'Administrator')}
            </span>
          </div>
        </header>

        {/* Content */}
        <div className="relative z-0 w-full flex-1 overflow-auto p-3 sm:p-6">
          <div className="mx-auto w-full max-w-[1400px]">
            {renderAdminContent()}
          </div>
        </div>

        {/* Footer */}
        <footer className="shrink-0 border-t border-[var(--theme-border)] bg-[var(--theme-card)] px-4 py-2.5">
          <div className="mx-auto flex w-full max-w-[1400px] flex-col items-center justify-between gap-1 text-center sm:flex-row sm:text-left">
            <p className="text-[10.5px] text-[var(--theme-text-secondary)]">
              © {new Date().getFullYear()} Government College of Engineering, Srirangam
            </p>
            <p className="text-[10.5px] text-[var(--theme-text-faint)]">
              Administration · Mess Reduction Portal
            </p>
          </div>
        </footer>

      </main>
    </div>
  );
};

export default AdminLayout;
