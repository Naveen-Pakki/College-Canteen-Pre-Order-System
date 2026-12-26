import React, { useState } from 'react';
import { Navbar } from '../components/common/Navbar';
import { Footer } from '../components/common/Footer';
import { useAuth } from '../context/AuthContext';
import {
  BadgeCheck,
  ShieldCheck,
  RefreshCw,
  CheckCircle2,
  Info,
  AlertCircle
} from 'lucide-react';

export const Profile = () => {
  const { currentUser, refreshUser } = useAuth();

  const [isRefreshing, setIsRefreshing] = useState(false);
  const [refreshMsg, setRefreshMsg] = useState('');
  const [refreshErr, setRefreshErr] = useState('');

  const displayName = currentUser?.fullName || currentUser?.name || 'Pragati University Member';
  const displayId = currentUser?.registrationId || 'N/A';
  const roleDisplay = currentUser?.role || 'STUDENT';
  const email = currentUser?.email || 'Not configured';
  const phone = currentUser?.phone || 'Not provided';
  const department = currentUser?.department || 'Pragati University';

  const handleRefreshProfile = async () => {
    setIsRefreshing(true);
    setRefreshMsg('');
    setRefreshErr('');
    try {
      await refreshUser();
      setRefreshMsg('Profile synchronized from Pragati University identity server.');
      setTimeout(() => setRefreshMsg(''), 3000);
    } catch (err) {
      setRefreshErr(err?.message || 'Unable to sync profile from server.');
    } finally {
      setIsRefreshing(false);
    }
  };

  return (
    <div className="min-h-screen flex flex-col bg-[var(--bg-page)] text-[var(--text-primary)] transition-colors">
      <Navbar />

      <main className="max-w-4xl mx-auto px-4 sm:px-6 lg:px-8 py-8 sm:py-12 flex-1 w-full space-y-6">

        {/* Profile Card Banner */}
        <div className="bg-white dark:bg-[#172033] rounded-3xl p-6 sm:p-7 border border-slate-200 dark:border-[#334155] shadow-soft flex flex-col sm:flex-row items-center gap-6">
          <div className="w-20 h-20 rounded-3xl bg-blue-600 text-white flex items-center justify-center font-black text-2xl shadow-md border-4 border-slate-100 dark:border-[#1E293B]">
            {displayName.charAt(0).toUpperCase()}
          </div>

          <div className="flex-1 text-center sm:text-left">
            <div className="flex flex-wrap items-center justify-center sm:justify-start gap-2">
              <h1 className="text-xl sm:text-2xl font-black text-slate-900 dark:text-[#F8FAFC]">{displayName}</h1>
              <span className={`px-2.5 py-0.5 rounded-full text-xs font-black uppercase tracking-wide border ${
                roleDisplay === 'FACULTY'
                  ? 'bg-purple-50 dark:bg-purple-950/60 text-purple-800 dark:text-purple-300 border-purple-200 dark:border-purple-800'
                  : roleDisplay === 'ADMIN'
                  ? 'bg-emerald-50 dark:bg-emerald-950/60 text-emerald-800 dark:text-emerald-300 border-emerald-200 dark:border-emerald-800'
                  : 'bg-blue-50 dark:bg-blue-950/60 text-blue-800 dark:text-blue-300 border-blue-200 dark:border-blue-800'
              }`}>
                {roleDisplay}
              </span>
            </div>
            <p className="text-xs text-slate-500 dark:text-[#94A3B8] mt-1">
              Registration ID: <span className="font-mono font-bold text-slate-800 dark:text-[#F8FAFC]">{displayId}</span> • Pragati University
            </p>
          </div>

          <div className="p-4 rounded-2xl bg-slate-50 dark:bg-[#1E293B] border border-slate-200 dark:border-[#334155] text-center sm:text-right w-full sm:w-auto">
            <span className="text-[10px] uppercase tracking-wider text-slate-400 dark:text-[#94A3B8] block font-bold">Institution</span>
            <span className="text-xs font-bold text-slate-800 dark:text-[#F8FAFC]">Pragati University, Surampalem</span>
            <span className="text-[10px] text-teal-600 dark:text-[#10B981] block font-semibold mt-0.5">Razorpay Direct Active</span>
          </div>
        </div>

        {refreshMsg && (
          <div className="p-3 rounded-xl bg-emerald-50 dark:bg-emerald-950/50 border border-emerald-200 dark:border-emerald-800 text-emerald-800 dark:text-emerald-300 text-xs font-bold flex items-center gap-2">
            <CheckCircle2 className="w-4 h-4 shrink-0" />
            <span>{refreshMsg}</span>
          </div>
        )}

        {refreshErr && (
          <div className="p-3 rounded-xl bg-rose-50 dark:bg-rose-950/50 border border-rose-200 dark:border-rose-800 text-rose-800 dark:text-rose-300 text-xs font-bold flex items-center gap-2">
            <AlertCircle className="w-4 h-4 shrink-0" />
            <span>{refreshErr}</span>
          </div>
        )}

        {/* Institutional Member Information (Verified from Backend JWT /api/auth/me) */}
        <div className="bg-white dark:bg-[#172033] rounded-3xl p-6 sm:p-7 border border-slate-200 dark:border-[#334155] shadow-soft space-y-5">
          <div className="pb-3 border-b border-slate-100 dark:border-[#334155] flex flex-wrap items-center justify-between gap-2">
            <div>
              <h2 className="text-base font-extrabold text-slate-900 dark:text-[#F8FAFC] flex items-center gap-2">
                <BadgeCheck className="w-4 h-4 text-blue-600 dark:text-blue-400" />
                <span>Personal &amp; Campus Information</span>
              </h2>
              <p className="text-xs text-slate-500 dark:text-[#94A3B8]">
                Verified account details loaded from the Pragati University backend
              </p>
            </div>
            <button
              type="button"
              onClick={handleRefreshProfile}
              disabled={isRefreshing}
              className="px-3 py-1.5 rounded-xl bg-slate-100 dark:bg-[#1E293B] hover:bg-slate-200 dark:hover:bg-[#334155] text-slate-700 dark:text-[#CBD5E1] text-xs font-bold inline-flex items-center gap-1.5 transition disabled:opacity-60"
            >
              <RefreshCw className={`w-3.5 h-3.5 ${isRefreshing ? 'animate-spin' : ''}`} />
              <span>{isRefreshing ? 'Syncing...' : 'Sync Profile'}</span>
            </button>
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 gap-4 text-xs">
            <div>
              <label className="block font-bold text-slate-700 dark:text-[#CBD5E1] mb-1">Full Name</label>
              <input
                type="text"
                value={displayName}
                readOnly
                className="w-full px-3 py-2.5 bg-slate-50 dark:bg-[#1E293B] border border-slate-200 dark:border-[#334155] rounded-xl text-slate-900 dark:text-[#F8FAFC] font-semibold"
              />
            </div>

            <div>
              <label className="block font-bold text-slate-700 dark:text-[#CBD5E1] mb-1">Registration ID</label>
              <input
                type="text"
                value={displayId}
                readOnly
                className="w-full px-3 py-2.5 bg-slate-50 dark:bg-[#1E293B] border border-slate-200 dark:border-[#334155] rounded-xl font-mono text-slate-900 dark:text-[#F8FAFC] font-bold"
              />
            </div>

            <div>
              <label className="block font-bold text-slate-700 dark:text-[#CBD5E1] mb-1">Institutional Email</label>
              <input
                type="email"
                value={email}
                readOnly
                className="w-full px-3 py-2.5 bg-slate-50 dark:bg-[#1E293B] border border-slate-200 dark:border-[#334155] rounded-xl text-slate-900 dark:text-[#F8FAFC]"
              />
            </div>

            <div>
              <label className="block font-bold text-slate-700 dark:text-[#CBD5E1] mb-1">Mobile Number</label>
              <input
                type="text"
                value={phone}
                readOnly
                className="w-full px-3 py-2.5 bg-slate-50 dark:bg-[#1E293B] border border-slate-200 dark:border-[#334155] rounded-xl text-slate-900 dark:text-[#F8FAFC]"
              />
            </div>

            <div>
              <label className="block font-bold text-slate-700 dark:text-[#CBD5E1] mb-1">Department / Office</label>
              <input
                type="text"
                value={department}
                readOnly
                className="w-full px-3 py-2.5 bg-slate-50 dark:bg-[#1E293B] border border-slate-200 dark:border-[#334155] rounded-xl text-slate-900 dark:text-[#F8FAFC]"
              />
            </div>

            <div>
              <label className="block font-bold text-slate-700 dark:text-[#CBD5E1] mb-1">Account Status</label>
              <div className="px-3 py-2.5 bg-slate-50 dark:bg-[#1E293B] border border-slate-200 dark:border-[#334155] rounded-xl flex items-center justify-between">
                <span className="font-bold text-emerald-700 dark:text-emerald-400">
                  {currentUser?.active !== false ? 'Active Campus Member' : 'Deactivated'}
                </span>
                <span className="font-mono text-[11px] font-bold text-slate-500 dark:text-[#94A3B8]">
                  Role: {roleDisplay}
                </span>
              </div>
            </div>
          </div>
        </div>

        {/* Security & Credential Management Policy */}
        <div className="bg-white dark:bg-[#172033] rounded-3xl p-6 sm:p-7 border border-slate-200 dark:border-[#334155] shadow-soft space-y-3">
          <h2 className="text-base font-extrabold text-slate-900 dark:text-[#F8FAFC] flex items-center gap-2 pb-2 border-b border-slate-100 dark:border-[#334155]">
            <ShieldCheck className="w-4 h-4 text-emerald-600 dark:text-emerald-400" />
            <span>Account Security &amp; Credentials</span>
          </h2>
          <div className="p-4 rounded-2xl bg-blue-50/70 dark:bg-blue-950/30 border border-blue-200 dark:border-blue-800/60 flex items-start gap-3 text-xs text-blue-900 dark:text-blue-200">
            <Info className="w-4 h-4 text-blue-600 dark:text-blue-400 shrink-0 mt-0.5" />
            <div className="space-y-1">
              <p className="font-bold">Institutional Identity Controlled</p>
              <p className="leading-relaxed text-blue-800 dark:text-blue-300">
                Your campus Registration ID, role ({roleDisplay}), and credentials are managed centrally by the Pragati University Administration &amp; Canteen IT Desk. To update contact details or reset your password, contact the Canteen Office or University IT Helpdesk (`canteen@pragati.edu.in`).
              </p>
            </div>
          </div>
        </div>

      </main>

      <Footer />
    </div>
  );
};

export default Profile;
