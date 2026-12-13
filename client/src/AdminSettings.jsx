import React, { useState, useEffect } from 'react';
import { FiClock, FiCalendar, FiLayers, FiExternalLink } from 'react-icons/fi';
import apiClient from './api/apiClient';

/**
 * Mess Reduction settings, read-only.
 *
 * The values live in the shared database and are changed only in GCES Office
 * (Application settings), which records who changed what and why. This page
 * shows the values Mess Reduction is using right now.
 */
const AdminSettings = () => {
  const [settings, setSettings] = useState(null);
  const [error, setError] = useState('');

  useEffect(() => {
    apiClient.get('/api/admin/settings')
      .then((res) => setSettings(res.data || {}))
      .catch(() => setError('Could not load the current settings.'));
  }, []);

  const days = (n) => (n === undefined || n === null ? '-' : `${n} ${Number(n) === 1 ? 'day' : 'days'}`);
  const rows = settings ? [
    {
      icon: FiCalendar,
      title: 'Days deducted from each leave',
      value: days(settings.deductionDays),
      note: 'The leaving day and the arrival day are always billed. Of the days in between, this many are not reduced; the rest are reduced, from the day after leaving. A request needs more days in between than this. Each request keeps the deduction it was submitted with.'
    },
    {
      icon: FiLayers,
      title: 'Requests per student per day',
      value: settings.dailySubmissionLimit ?? '-',
      note: 'Extra requests granted by the administration are added to this limit for the day.'
    },
    {
      icon: FiClock,
      title: 'Reminder before arrival',
      value: days(settings.reminderDays),
      note: 'Wardens are reminded this many days before a student returns.'
    }
  ] : [];

  return (
    <div className="relative mx-auto flex w-full max-w-4xl min-w-0 flex-col gap-5 pb-10">
      <div>
        <h1 className="page-title">Settings</h1>
        <p className="page-subtitle">The rules Mess Reduction is applying now.</p>
      </div>

      <section className="panel">
        <div className="flex items-start gap-3 p-5">
          <div
            className="flex h-9 w-9 shrink-0 items-center justify-center rounded-[var(--radius-md)]"
            style={{ background: 'var(--color-accent-soft)', color: 'var(--color-accent)' }}
          >
            <FiExternalLink size={17} />
          </div>
          <div>
            <h2 className="panel-title">Managed in GCES Office</h2>
            <p className="panel-subtitle">
              These settings are changed only in GCES Office, under Application settings, where every change is recorded with
              the person who made it and the reason. Changes made there apply here immediately.
            </p>
          </div>
        </div>
      </section>

      {error && <p className="text-[13px] text-[var(--color-danger)]">{error}</p>}
      {!settings && !error && <div className="skeleton h-64 w-full" />}

      {rows.map(({ icon: Icon, title, value, note }) => (
        <section className="panel" key={title}>
          <div className="flex items-start justify-between gap-4 p-5">
            <div className="flex items-start gap-3">
              <div
                className="flex h-9 w-9 shrink-0 items-center justify-center rounded-[var(--radius-md)]"
                style={{ background: 'var(--theme-bg-soft)', color: 'var(--theme-text-secondary)' }}
              >
                <Icon size={17} />
              </div>
              <div>
                <h2 className="panel-title">{title}</h2>
                <p className="panel-subtitle">{note}</p>
              </div>
            </div>
            <p className="shrink-0 text-[15px] font-semibold text-[var(--theme-text-primary)]">{value}</p>
          </div>
        </section>
      ))}
    </div>
  );
};

export default AdminSettings;
