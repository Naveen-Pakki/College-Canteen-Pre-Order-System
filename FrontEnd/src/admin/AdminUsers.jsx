import React, { useState, useEffect, useCallback } from 'react';
import { Link } from 'react-router-dom';
import { Navbar } from '../components/common/Navbar';
import { Footer } from '../components/common/Footer';
import { adminAPI } from '../services/api';
import { formatDateTimeIST } from '../utils/orderHelpers';
import {
  Users,
  UserPlus,
  Search,
  RefreshCw,
  CheckCircle2,
  Ban,
  Eye,
  EyeOff,
  Pencil,
  X,
  ChevronLeft,
  ChevronRight
} from 'lucide-react';

const EMPTY_CREATE_FORM = {
  fullName: '',
  registrationId: '',
  email: '',
  phone: '',
  department: '',
  role: 'STUDENT',
  password: '',
  confirmPassword: ''
};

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
  const [successMsg, setSuccessMsg] = useState('');
  const [selectedUser, setSelectedUser] = useState(null);
  const [updatingId, setUpdatingId] = useState(null);

  // Add User modal state
  const [isAddOpen, setIsAddOpen] = useState(false);
  const [createForm, setCreateForm] = useState(EMPTY_CREATE_FORM);
  const [createError, setCreateError] = useState('');
  const [createSubmitting, setCreateSubmitting] = useState(false);
  const [showPassword, setShowPassword] = useState(false);
  const [showConfirmPassword, setShowConfirmPassword] = useState(false);

  // Edit User modal state
  const [editingUser, setEditingUser] = useState(null);
  const [editError, setEditError] = useState('');
  const [editSubmitting, setEditSubmitting] = useState(false);

  const flashSuccess = (msg) => {
    setSuccessMsg(msg);
    setTimeout(() => setSuccessMsg(''), 4000);
  };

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

  const handleOpenAddModal = () => {
    setCreateForm(EMPTY_CREATE_FORM);
    setCreateError('');
    setShowPassword(false);
    setShowConfirmPassword(false);
    setIsAddOpen(true);
  };

  const handleCreateUser = async (e) => {
    e.preventDefault();
    setCreateError('');

    const fullName = createForm.fullName.trim();
    const registrationId = createForm.registrationId.trim();
    const email = createForm.email.trim();
    const password = createForm.password;
    const confirmPassword = createForm.confirmPassword;

    if (fullName.length < 2) {
      setCreateError('Full name must be at least 2 characters.');
      return;
    }
    if (registrationId.length < 3) {
      setCreateError('College ID / Registration Number must be at least 3 characters.');
      return;
    }
    if (!email) {
      setCreateError('Please enter a valid email address.');
      return;
    }
    if (createForm.role !== 'STUDENT' && createForm.role !== 'FACULTY') {
      setCreateError('Role must be Student or Faculty.');
      return;
    }
    if (password.length < 6) {
      setCreateError('Password must be at least 6 characters.');
      return;
    }
    if (password !== confirmPassword) {
      setCreateError('Password and Confirm Password do not match.');
      return;
    }

    setCreateSubmitting(true);
    try {
      const created = await adminAPI.createUser({
        fullName,
        registrationId,
        email,
        phone: createForm.phone.trim() || undefined,
        department: createForm.department.trim() || undefined,
        role: createForm.role,
        password,
        confirmPassword
      });
      setIsAddOpen(false);
      setCreateForm(EMPTY_CREATE_FORM);
      setPage(0);
      await fetchUsers();
      flashSuccess(`Account created for ${created.fullName} (${created.registrationId}) as ${created.role}.`);
    } catch (err) {
      setCreateError(err?.message || 'Unable to create user account.');
    } finally {
      setCreateSubmitting(false);
    }
  };

  const handleOpenEditModal = (user) => {
    setEditError('');
    setEditingUser({
      id: user.id,
      registrationId: user.registrationId,
      fullName: user.fullName || user.name || '',
      email: user.email || '',
      phone: user.phone || '',
      department: user.department || '',
      role: user.role === 'FACULTY' ? 'FACULTY' : 'STUDENT'
    });
  };

  const handleUpdateUser = async (e) => {
    e.preventDefault();
    if (!editingUser) return;
    setEditError('');

    if (editingUser.fullName.trim().length < 2) {
      setEditError('Full name must be at least 2 characters.');
      return;
    }
    if (!editingUser.email.trim()) {
      setEditError('Please enter a valid email address.');
      return;
    }

    setEditSubmitting(true);
    try {
      const updated = await adminAPI.updateUser(editingUser.id, {
        fullName: editingUser.fullName.trim(),
        email: editingUser.email.trim(),
        phone: editingUser.phone.trim() || undefined,
        department: editingUser.department.trim() || undefined,
        role: editingUser.role
      });
      setUsers((prev) => prev.map((u) => (u.id === updated.id ? updated : u)));
      if (selectedUser?.id === updated.id) {
        setSelectedUser(updated);
      }
      setEditingUser(null);
      flashSuccess(`Updated account ${updated.registrationId} (${updated.fullName}).`);
    } catch (err) {
      setEditError(err?.message || 'Unable to update user account.');
    } finally {
      setEditSubmitting(false);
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
      flashSuccess(`Account ${updated.registrationId} ${updated.active ? 'activated' : 'deactivated'}.`);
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
              Create and manage Student and Faculty accounts ({totalElements} total accounts).
            </p>
          </div>

          <div className="flex items-center gap-2 self-start sm:self-auto">
            <button
              type="button"
              onClick={fetchUsers}
              disabled={loading}
              className="px-4 py-2.5 rounded-xl bg-slate-100 dark:bg-[#1E293B] hover:bg-slate-200 dark:hover:bg-[#334155] text-slate-700 dark:text-[#CBD5E1] font-bold text-xs inline-flex items-center gap-1.5 transition"
            >
              <RefreshCw className={`w-4 h-4 ${loading ? 'animate-spin' : ''}`} />
              <span>Refresh</span>
            </button>
            <button
              type="button"
              onClick={handleOpenAddModal}
              className="px-4 py-2.5 rounded-xl bg-emerald-600 hover:bg-emerald-700 text-white font-black text-xs inline-flex items-center gap-1.5 shadow-md shadow-emerald-500/20 transition"
            >
              <UserPlus className="w-4 h-4" />
              <span>+ Add User</span>
            </button>
          </div>
        </div>

        {successMsg && (
          <div className="p-3.5 rounded-2xl bg-emerald-50 dark:bg-emerald-950/50 border border-emerald-200 dark:border-emerald-800 text-emerald-800 dark:text-emerald-300 text-xs font-bold flex items-center gap-2">
            <CheckCircle2 className="w-4 h-4 shrink-0" />
            <span>{successMsg}</span>
          </div>
        )}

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
                        <div className="inline-flex items-center gap-1.5">
                          <button
                            type="button"
                            onClick={() => handleViewDetails(u.id)}
                            className="p-1.5 rounded-lg bg-slate-100 dark:bg-[#1E293B] hover:bg-slate-200 dark:hover:bg-[#334155] text-slate-700 dark:text-[#CBD5E1]"
                            title="View Details"
                          >
                            <Eye className="w-3.5 h-3.5" />
                          </button>

                          {u.role !== 'ADMIN' && (
                            <>
                              <button
                                type="button"
                                onClick={() => handleOpenEditModal(u)}
                                className="p-1.5 rounded-lg bg-blue-50 dark:bg-blue-950/50 hover:bg-blue-100 dark:hover:bg-blue-900/50 text-blue-700 dark:text-blue-300"
                                title="Edit User"
                              >
                                <Pencil className="w-3.5 h-3.5" />
                              </button>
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
                            </>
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

      {/* ADD USER MODAL */}
      {isAddOpen && (
        <div className="fixed inset-0 z-50 bg-slate-950/70 backdrop-blur-xs flex items-center justify-center p-4">
          <div className="bg-white dark:bg-[#172033] rounded-3xl max-w-lg w-full p-6 border border-slate-200 dark:border-[#334155] shadow-2xl space-y-4 max-h-[90vh] overflow-y-auto">
            <div className="flex items-center justify-between pb-3 border-b border-slate-100 dark:border-[#334155]">
              <h3 className="font-black text-lg text-slate-900 dark:text-[#F8FAFC] flex items-center gap-2">
                <UserPlus className="w-5 h-5 text-emerald-600 dark:text-emerald-400" />
                <span>Add New User</span>
              </h3>
              <button
                type="button"
                onClick={() => setIsAddOpen(false)}
                className="p-2 rounded-xl hover:bg-slate-100 dark:hover:bg-[#1E293B]"
              >
                <X className="w-4 h-4" />
              </button>
            </div>

            {createError && (
              <div className="p-3 rounded-xl bg-rose-50 dark:bg-rose-950/50 border border-rose-200 dark:border-rose-800 text-rose-800 dark:text-rose-300 text-xs font-bold">
                {createError}
              </div>
            )}

            <form onSubmit={handleCreateUser} className="space-y-3.5 text-xs">
              <div>
                <label className="block font-bold mb-1">Full Name *</label>
                <input
                  type="text"
                  required
                  value={createForm.fullName}
                  onChange={(e) => setCreateForm({ ...createForm, fullName: e.target.value })}
                  placeholder="e.g. Ananya Sharma"
                  className="w-full px-3.5 py-2.5 rounded-xl bg-slate-50 dark:bg-[#1E293B] border border-slate-200 dark:border-[#334155]"
                />
              </div>

              <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                <div>
                  <label className="block font-bold mb-1">College ID / Registration No. *</label>
                  <input
                    type="text"
                    required
                    value={createForm.registrationId}
                    onChange={(e) => setCreateForm({ ...createForm, registrationId: e.target.value })}
                    placeholder="e.g. 23A91A0599 or FAC2048"
                    className="w-full px-3.5 py-2.5 rounded-xl bg-slate-50 dark:bg-[#1E293B] border border-slate-200 dark:border-[#334155] font-mono"
                  />
                </div>
                <div>
                  <label className="block font-bold mb-1">Role *</label>
                  <select
                    value={createForm.role}
                    onChange={(e) => setCreateForm({ ...createForm, role: e.target.value })}
                    className="w-full px-3.5 py-2.5 rounded-xl bg-slate-50 dark:bg-[#1E293B] border border-slate-200 dark:border-[#334155] font-semibold"
                  >
                    <option value="STUDENT">Student</option>
                    <option value="FACULTY">Faculty</option>
                  </select>
                </div>
              </div>

              <div>
                <label className="block font-bold mb-1">Email Address *</label>
                <input
                  type="email"
                  required
                  value={createForm.email}
                  onChange={(e) => setCreateForm({ ...createForm, email: e.target.value })}
                  placeholder="e.g. user@pragati.edu.in"
                  className="w-full px-3.5 py-2.5 rounded-xl bg-slate-50 dark:bg-[#1E293B] border border-slate-200 dark:border-[#334155]"
                />
              </div>

              <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                <div>
                  <label className="block font-bold mb-1">Phone Number</label>
                  <input
                    type="text"
                    value={createForm.phone}
                    onChange={(e) => setCreateForm({ ...createForm, phone: e.target.value })}
                    placeholder="+91 98480 00000"
                    className="w-full px-3.5 py-2.5 rounded-xl bg-slate-50 dark:bg-[#1E293B] border border-slate-200 dark:border-[#334155]"
                  />
                </div>
                <div>
                  <label className="block font-bold mb-1">Department</label>
                  <input
                    type="text"
                    value={createForm.department}
                    onChange={(e) => setCreateForm({ ...createForm, department: e.target.value })}
                    placeholder="e.g. CSE / ECE"
                    className="w-full px-3.5 py-2.5 rounded-xl bg-slate-50 dark:bg-[#1E293B] border border-slate-200 dark:border-[#334155]"
                  />
                </div>
              </div>

              <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                <div>
                  <label className="block font-bold mb-1">Password *</label>
                  <div className="relative">
                    <input
                      type={showPassword ? 'text' : 'password'}
                      required
                      minLength={6}
                      value={createForm.password}
                      onChange={(e) => setCreateForm({ ...createForm, password: e.target.value })}
                      placeholder="Min 6 characters"
                      className="w-full pl-3.5 pr-9 py-2.5 rounded-xl bg-slate-50 dark:bg-[#1E293B] border border-slate-200 dark:border-[#334155]"
                    />
                    <button
                      type="button"
                      onClick={() => setShowPassword((v) => !v)}
                      className="absolute right-2.5 top-1/2 -translate-y-1/2 text-slate-400 hover:text-slate-600"
                      aria-label={showPassword ? 'Hide password' : 'Show password'}
                    >
                      {showPassword ? <EyeOff className="w-4 h-4" /> : <Eye className="w-4 h-4" />}
                    </button>
                  </div>
                </div>
                <div>
                  <label className="block font-bold mb-1">Confirm Password *</label>
                  <div className="relative">
                    <input
                      type={showConfirmPassword ? 'text' : 'password'}
                      required
                      minLength={6}
                      value={createForm.confirmPassword}
                      onChange={(e) => setCreateForm({ ...createForm, confirmPassword: e.target.value })}
                      placeholder="Re-enter password"
                      className="w-full pl-3.5 pr-9 py-2.5 rounded-xl bg-slate-50 dark:bg-[#1E293B] border border-slate-200 dark:border-[#334155]"
                    />
                    <button
                      type="button"
                      onClick={() => setShowConfirmPassword((v) => !v)}
                      className="absolute right-2.5 top-1/2 -translate-y-1/2 text-slate-400 hover:text-slate-600"
                      aria-label={showConfirmPassword ? 'Hide confirm password' : 'Show confirm password'}
                    >
                      {showConfirmPassword ? <EyeOff className="w-4 h-4" /> : <Eye className="w-4 h-4" />}
                    </button>
                  </div>
                </div>
              </div>

              <div className="pt-3 border-t border-slate-100 dark:border-[#334155] flex justify-end gap-2">
                <button
                  type="button"
                  onClick={() => setIsAddOpen(false)}
                  className="px-4 py-2 rounded-xl bg-slate-100 dark:bg-[#1E293B] font-bold"
                >
                  Cancel
                </button>
                <button
                  type="submit"
                  disabled={createSubmitting}
                  className="px-5 py-2 rounded-xl bg-emerald-600 hover:bg-emerald-700 text-white font-black shadow-md disabled:opacity-50"
                >
                  {createSubmitting ? 'Creating...' : 'Create Account'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      {/* EDIT USER MODAL */}
      {editingUser && (
        <div className="fixed inset-0 z-50 bg-slate-950/70 backdrop-blur-xs flex items-center justify-center p-4">
          <div className="bg-white dark:bg-[#172033] rounded-3xl max-w-lg w-full p-6 border border-slate-200 dark:border-[#334155] shadow-2xl space-y-4">
            <div className="flex items-center justify-between pb-3 border-b border-slate-100 dark:border-[#334155]">
              <div>
                <h3 className="font-black text-lg text-slate-900 dark:text-[#F8FAFC]">Edit User Account</h3>
                <span className="text-[11px] font-mono text-slate-400">{editingUser.registrationId}</span>
              </div>
              <button
                type="button"
                onClick={() => setEditingUser(null)}
                className="p-2 rounded-xl hover:bg-slate-100 dark:hover:bg-[#1E293B]"
              >
                <X className="w-4 h-4" />
              </button>
            </div>

            {editError && (
              <div className="p-3 rounded-xl bg-rose-50 dark:bg-rose-950/50 border border-rose-200 dark:border-rose-800 text-rose-800 dark:text-rose-300 text-xs font-bold">
                {editError}
              </div>
            )}

            <form onSubmit={handleUpdateUser} className="space-y-3.5 text-xs">
              <div>
                <label className="block font-bold mb-1">Full Name *</label>
                <input
                  type="text"
                  required
                  value={editingUser.fullName}
                  onChange={(e) => setEditingUser({ ...editingUser, fullName: e.target.value })}
                  className="w-full px-3.5 py-2.5 rounded-xl bg-slate-50 dark:bg-[#1E293B] border border-slate-200 dark:border-[#334155]"
                />
              </div>

              <div>
                <label className="block font-bold mb-1">Email Address *</label>
                <input
                  type="email"
                  required
                  value={editingUser.email}
                  onChange={(e) => setEditingUser({ ...editingUser, email: e.target.value })}
                  className="w-full px-3.5 py-2.5 rounded-xl bg-slate-50 dark:bg-[#1E293B] border border-slate-200 dark:border-[#334155]"
                />
              </div>

              <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                <div>
                  <label className="block font-bold mb-1">Phone Number</label>
                  <input
                    type="text"
                    value={editingUser.phone}
                    onChange={(e) => setEditingUser({ ...editingUser, phone: e.target.value })}
                    className="w-full px-3.5 py-2.5 rounded-xl bg-slate-50 dark:bg-[#1E293B] border border-slate-200 dark:border-[#334155]"
                  />
                </div>
                <div>
                  <label className="block font-bold mb-1">Role *</label>
                  <select
                    value={editingUser.role}
                    onChange={(e) => setEditingUser({ ...editingUser, role: e.target.value })}
                    className="w-full px-3.5 py-2.5 rounded-xl bg-slate-50 dark:bg-[#1E293B] border border-slate-200 dark:border-[#334155] font-semibold"
                  >
                    <option value="STUDENT">Student</option>
                    <option value="FACULTY">Faculty</option>
                  </select>
                </div>
              </div>

              <div>
                <label className="block font-bold mb-1">Department</label>
                <input
                  type="text"
                  value={editingUser.department}
                  onChange={(e) => setEditingUser({ ...editingUser, department: e.target.value })}
                  className="w-full px-3.5 py-2.5 rounded-xl bg-slate-50 dark:bg-[#1E293B] border border-slate-200 dark:border-[#334155]"
                />
              </div>

              <div className="pt-3 border-t border-slate-100 dark:border-[#334155] flex justify-end gap-2">
                <button
                  type="button"
                  onClick={() => setEditingUser(null)}
                  className="px-4 py-2 rounded-xl bg-slate-100 dark:bg-[#1E293B] font-bold"
                >
                  Cancel
                </button>
                <button
                  type="submit"
                  disabled={editSubmitting}
                  className="px-5 py-2 rounded-xl bg-blue-600 hover:bg-blue-700 text-white font-black shadow-md disabled:opacity-50"
                >
                  {editSubmitting ? 'Saving...' : 'Save Changes'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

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
              <div className="flex justify-between py-1.5 border-b border-slate-100 dark:border-[#334155]">
                <span className="text-slate-500 dark:text-[#94A3B8]">Created At</span>
                <span className="font-semibold text-slate-900 dark:text-[#F8FAFC]">
                  {selectedUser.createdAt ? formatDateTimeIST(selectedUser.createdAt) : '—'}
                </span>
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
