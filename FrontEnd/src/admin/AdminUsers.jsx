import React, { useState, useEffect, useCallback } from 'react';
import { Link } from 'react-router-dom';
import { Navbar } from '../components/common/Navbar';
import { Footer } from '../components/common/Footer';
import { adminAPI } from '../services/api';
import {
  Users,
  Search,
  RefreshCw,
  CheckCircle2,
  Ban,
  Eye,
  X,
  ChevronLeft,
  ChevronRight
} from 'lucide-react';

export const AdminUsers = () => {
  const [users, setUsers] = useState([]);
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(1);
  const [totalElements, setTotalElements] = useState(0);

  const [roleFilter, setRoleFilter] = useState('');
  const [activeFilter, setActiveFilter] = useState('');
  const [searchQuery, setSearchQuery] = useState('');

  const [loading, setLoading] = useState(true);
  const [errorMsg, setErrorMsg] = useState('');
  const [selectedUser, setSelectedUser] = useState(null);
  const [updatingId, setUpdatingId] = useState(null);

  const fetchUsers = useCallback(async () => {
    setLoading(true);
    setErrorMsg('');
    try {
      const pageData = await adminAPI.getUsers({
        role: roleFilter || undefined,
        active: activeFilter === '' ? undefined : activeFilter === 'true',
        search: searchQuery.trim() || undefined,
        page,
        size: 15,
        sortBy: 'createdAt',
        direction: 'desc'
      });
      setUsers(Array.isArray(pageData?.content) ? pageData.content : []);
      setTotalPages(Math.max(1, Number(pageData?.totalPages ?? 1)));
      setTotalElements(Number(pageData?.totalElements ?? 0));
    } catch (err) {
      setErrorMsg(err?.message || 'Unable to load campus users.');
    } finally {
      setLoading(false);
    }
  }, [roleFilter, activeFilter, searchQuery, page]);

  useEffect(() => {
    fetchUsers();
  }, [fetchUsers]);

  const handleViewDetails = async (userId) => {
    try {
      const details = await adminAPI.getUserById(userId);
      setSelectedUser(details);
    } catch (err) {
      setErrorMsg(err?.message || 'Unable to load user details.');
    }
  };

  const handleToggleStatus = async (user) => {
    const nextActive = !user.active;
    const actionLabel = nextActive ? 'activate' : 'deactivate';
    if (!window.confirm(`Are you sure you want to ${actionLabel} account ${user.registrationId} (${user.fullName})?`)) {
      return;
    }

    setUpdatingId(user.id);
    setErrorMsg('');
    try {
      const updated = await adminAPI.updateUserStatus(user.id, nextActive);
      setUsers((prev) => prev.map((u) => (u.id === user.id ? updated : u)));
      if (selectedUser?.id === user.id) {
        setSelectedUser(updated);
      }
    } catch (err) {
      setErrorMsg(err?.message || `Unable to ${actionLabel} user account.`);
    } finally {
      setUpdatingId(null);
    }
  };

  return (
    <div className="min-h-screen flex flex-col bg-[var(--bg-page)] text-[var(--text-primary)] transition-colors">
      <Navbar />

      <main className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8 py-8 sm:py-10 flex-1 w-full space-y-6 pb-24">

        <div className="flex items-center gap-2 text-xs font-semibold text-slate-400 dark:text-[#94A3B8]">
          <Link to="/admin/dashboard" className="hover:text-blue-600 dark:hover:text-blue-400">Admin</Link>
          <span>/</span>
          <span className="text-slate-800 dark:text-[#F8FAFC]">User Management</span>
        </div>

        <div className="flex flex-col sm:flex-row sm:items-center justify-between pb-4 border-b border-slate-200 dark:border-[#334155] gap-3">
          <div>
            <h1 className="text-2xl sm:text-3xl font-black text-slate-900 dark:text-[#F8FAFC] tracking-tight flex items-center gap-2">
              <Users className="w-7 h-7 text-purple-600 dark:text-purple-400" />
              <span>Campus User Directory</span>
            </h1>
            <p className="text-xs text-slate-500 dark:text-[#94A3B8] mt-0.5">
              View registered Students and Faculty ({totalElements} total accounts) and manage account activation safely.
            </p>
          </div>

          <button
            type="button"
            onClick={fetchUsers}
            disabled={loading}
            className="px-4 py-2.5 rounded-xl bg-slate-100 dark:bg-[#1E293B] hover:bg-slate-200 dark:hover:bg-[#334155] text-slate-700 dark:text-[#CBD5E1] font-bold text-xs inline-flex items-center gap-1.5 transition self-start sm:self-auto"
          >
            <RefreshCw className={`w-4 h-4 ${loading ? 'animate-spin' : ''}`} />
            <span>Refresh</span>
          </button>
        </div>

        {errorMsg && (
          <div className="p-3.5 rounded-2xl bg-rose-50 dark:bg-rose-950/50 border border-rose-200 dark:border-rose-800 text-rose-800 dark:text-rose-300 text-xs font-bold">
            {errorMsg}
          </div>
        )}

        {/* Filters Toolbar */}
        <div className="bg-white dark:bg-[#172033] rounded-3xl p-4 sm:p-5 border border-slate-200 dark:border-[#334155] shadow-soft grid grid-cols-1 sm:grid-cols-4 gap-3 text-xs">
          <div className="sm:col-span-2 relative">
            <Search className="w-4 h-4 absolute left-3.5 top-1/2 -translate-y-1/2 text-slate-400" />
            <input
              type="text"
              value={searchQuery}
              onChange={(e) => {
                setPage(0);
                setSearchQuery(e.target.value);
              }}
              placeholder="Search by Name, Email, or Registration ID..."
              className="w-full pl-10 pr-4 py-2.5 bg-slate-50 dark:bg-[#1E293B] border border-slate-200 dark:border-[#334155] text-slate-900 dark:text-[#F8FAFC] rounded-xl focus:outline-none focus:ring-2 focus:ring-blue-500/20"
            />
          </div>

          <select
            value={roleFilter}
            onChange={(e) => {
              setPage(0);
              setRoleFilter(e.target.value);
            }}
            className="px-3.5 py-2.5 bg-slate-50 dark:bg-[#1E293B] border border-slate-200 dark:border-[#334155] text-slate-900 dark:text-[#F8FAFC] rounded-xl font-semibold"
          >
            <option value="">All Roles (Student &amp; Faculty)</option>
            <option value="STUDENT">Student</option>
            <option value="FACULTY">Faculty</option>
          </select>

          <select
            value={activeFilter}
            onChange={(e) => {
              setPage(0);
              setActiveFilter(e.target.value);
            }}
            className="px-3.5 py-2.5 bg-slate-50 dark:bg-[#1E293B] border border-slate-200 dark:border-[#334155] text-slate-900 dark:text-[#F8FAFC] rounded-xl font-semibold"
          >
            <option value="">All Statuses</option>
            <option value="true">Active Only</option>
            <option value="false">Deactivated Only</option>
          </select>
        </div>

        {/* Users Table */}
        <div className="bg-white dark:bg-[#172033] rounded-3xl border border-slate-200 dark:border-[#334155] shadow-soft overflow-hidden">
          <div className="overflow-x-auto">
            <table className="w-full text-left border-collapse text-xs">
              <thead>
                <tr className="border-b border-slate-200 dark:border-[#334155] bg-slate-50/70 dark:bg-[#1E293B] text-[11px] font-bold text-slate-500 dark:text-[#94A3B8] uppercase tracking-wider">
                  <th className="py-3.5 px-4">Registration ID</th>
                  <th className="py-3.5 px-4">Full Name &amp; Dept</th>
                  <th className="py-3.5 px-4">Email &amp; Phone</th>
                  <th className="py-3.5 px-4">Role</th>
                  <th className="py-3.5 px-4">Status</th>
                  <th className="py-3.5 px-4 text-right">Actions</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100 dark:divide-[#334155]">
                {loading && users.length === 0 ? (
                  <tr>
                    <td colSpan={6} className="py-10 text-center text-slate-400">Loading users...</td>
                  </tr>
                ) : users.length === 0 ? (
                  <tr>
                    <td colSpan={6} className="py-10 text-center text-slate-400">No users matched your search.</td>
                  </tr>
                ) : (
                  users.map((u) => (
                    <tr key={u.id} className="hover:bg-slate-50/60 dark:hover:bg-[#1E293B]/60 transition">
                      <td className="py-3.5 px-4 font-mono font-bold text-slate-900 dark:text-[#F8FAFC]">
                        {u.registrationId}
                      </td>
                      <td className="py-3.5 px-4">
                        <span className="font-bold text-slate-900 dark:text-[#F8FAFC] block">{u.fullName}</span>
                        <span className="text-[11px] text-slate-400 dark:text-[#94A3B8]">{u.department || 'Pragati University'}</span>
                      </td>
                      <td className="py-3.5 px-4">
                        <span className="text-slate-700 dark:text-[#CBD5E1] block">{u.email}</span>
                        <span className="text-[10px] font-mono text-slate-400 dark:text-[#64748B]">{u.phone || '—'}</span>
                      </td>
                      <td className="py-3.5 px-4">
                        <span className={`px-2.5 py-0.5 rounded-full text-[10px] font-black uppercase border ${
                          u.role === 'FACULTY'
                            ? 'bg-purple-100 dark:bg-purple-950/60 text-purple-800 dark:text-purple-300 border-purple-200 dark:border-purple-800'
                            : 'bg-blue-100 dark:bg-blue-950/60 text-blue-800 dark:text-blue-300 border-blue-200 dark:border-blue-800'
                        }`}>
                          {u.role}
                        </span>
                      </td>
                      <td className="py-3.5 px-4">
                        <span className={`px-2.5 py-0.5 rounded-full text-[10px] font-black uppercase border ${
                          u.active
                            ? 'bg-emerald-100 dark:bg-emerald-950/60 text-emerald-800 dark:text-emerald-300 border-emerald-200 dark:border-emerald-800'
                            : 'bg-rose-100 dark:bg-rose-950/60 text-rose-800 dark:text-rose-300 border-rose-200 dark:border-rose-800'
                        }`}>
                          {u.active ? 'ACTIVE' : 'DEACTIVATED'}
                        </span>
                      </td>
                      <td className="py-3.5 px-4 text-right">
                        <div className="inline-flex items-center gap-2">
                          <button
                            type="button"
                            onClick={() => handleViewDetails(u.id)}
                            className="p-1.5 rounded-lg bg-slate-100 dark:bg-[#1E293B] hover:bg-slate-200 dark:hover:bg-[#334155] text-slate-700 dark:text-[#CBD5E1]"
                            title="View Details"
                          >
                            <Eye className="w-3.5 h-3.5" />
                          </button>

                          {u.role !== 'ADMIN' && (
                            <button
                              type="button"
                              disabled={updatingId === u.id}
                              onClick={() => handleToggleStatus(u)}
                              className={`px-3 py-1.5 rounded-xl font-bold text-[11px] inline-flex items-center gap-1 border transition disabled:opacity-50 ${
                                u.active
                                  ? 'bg-rose-50 dark:bg-rose-950/40 text-rose-700 dark:text-rose-300 border-rose-200 dark:border-rose-800 hover:bg-rose-100'
                                  : 'bg-emerald-50 dark:bg-emerald-950/40 text-emerald-700 dark:text-emerald-300 border-emerald-200 dark:border-emerald-800 hover:bg-emerald-100'
                              }`}
                            >
                              {u.active ? <Ban className="w-3 h-3" /> : <CheckCircle2 className="w-3 h-3" />}
                              <span>{u.active ? 'Deactivate' : 'Activate'}</span>
                            </button>
                          )}
                        </div>
                      </td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </div>

          {/* Pagination Controls */}
          <div className="px-5 py-3 border-t border-slate-100 dark:border-[#334155] flex items-center justify-between text-xs">
            <span className="text-slate-500 dark:text-[#94A3B8]">
              Page <strong>{page + 1}</strong> of <strong>{totalPages}</strong>
            </span>
            <div className="flex items-center gap-2">
              <button
                type="button"
                disabled={page <= 0}
                onClick={() => setPage((p) => Math.max(0, p - 1))}
                className="px-3 py-1.5 rounded-xl border border-slate-200 dark:border-[#334155] disabled:opacity-40 inline-flex items-center gap-1"
              >
                <ChevronLeft className="w-3.5 h-3.5" />
                <span>Prev</span>
              </button>
              <button
                type="button"
                disabled={page + 1 >= totalPages}
                onClick={() => setPage((p) => p + 1)}
                className="px-3 py-1.5 rounded-xl border border-slate-200 dark:border-[#334155] disabled:opacity-40 inline-flex items-center gap-1"
              >
                <span>Next</span>
                <ChevronRight className="w-3.5 h-3.5" />
              </button>
            </div>
          </div>
        </div>

      </main>

      {/* Safe User Detail Modal */}
      {selectedUser && (
        <div className="fixed inset-0 z-50 bg-slate-950/70 backdrop-blur-xs flex items-center justify-center p-4">
          <div className="bg-white dark:bg-[#172033] rounded-3xl max-w-md w-full p-6 border border-slate-200 dark:border-[#334155] shadow-2xl space-y-4">
            <div className="flex items-center justify-between pb-3 border-b border-slate-100 dark:border-[#334155]">
              <h3 className="font-black text-lg text-slate-900 dark:text-[#F8FAFC]">User Account Details</h3>
              <button
                type="button"
                onClick={() => setSelectedUser(null)}
                className="p-2 rounded-xl hover:bg-slate-100 dark:hover:bg-[#1E293B]"
              >
                <X className="w-4 h-4" />
              </button>
            </div>

            <div className="space-y-2.5 text-xs">
              <div className="flex justify-between py-1.5 border-b border-slate-100 dark:border-[#334155]">
                <span className="text-slate-500 dark:text-[#94A3B8]">Full Name</span>
                <span className="font-bold text-slate-900 dark:text-[#F8FAFC]">{selectedUser.fullName}</span>
              </div>
              <div className="flex justify-between py-1.5 border-b border-slate-100 dark:border-[#334155]">
                <span className="text-slate-500 dark:text-[#94A3B8]">Registration ID</span>
                <span className="font-mono font-bold text-slate-900 dark:text-[#F8FAFC]">{selectedUser.registrationId}</span>
              </div>
              <div className="flex justify-between py-1.5 border-b border-slate-100 dark:border-[#334155]">
                <span className="text-slate-500 dark:text-[#94A3B8]">Role</span>
                <span className="font-bold text-blue-600 dark:text-blue-400">{selectedUser.role}</span>
              </div>
              <div className="flex justify-between py-1.5 border-b border-slate-100 dark:border-[#334155]">
                <span className="text-slate-500 dark:text-[#94A3B8]">Email</span>
                <span className="font-semibold text-slate-900 dark:text-[#F8FAFC]">{selectedUser.email}</span>
              </div>
              <div className="flex justify-between py-1.5 border-b border-slate-100 dark:border-[#334155]">
                <span className="text-slate-500 dark:text-[#94A3B8]">Phone</span>
                <span className="font-semibold text-slate-900 dark:text-[#F8FAFC]">{selectedUser.phone || '—'}</span>
              </div>
              <div className="flex justify-between py-1.5 border-b border-slate-100 dark:border-[#334155]">
                <span className="text-slate-500 dark:text-[#94A3B8]">Department</span>
                <span className="font-semibold text-slate-900 dark:text-[#F8FAFC] text-right">{selectedUser.department || '—'}</span>
              </div>
              <div className="flex justify-between py-1.5">
                <span className="text-slate-500 dark:text-[#94A3B8]">Account Status</span>
                <span className={`font-black ${selectedUser.active ? 'text-emerald-600 dark:text-emerald-400' : 'text-rose-600 dark:text-rose-400'}`}>
                  {selectedUser.active ? 'ACTIVE' : 'DEACTIVATED'}
                </span>
              </div>
            </div>
          </div>
        </div>
      )}

      <Footer />
    </div>
  );
};

export default AdminUsers;
