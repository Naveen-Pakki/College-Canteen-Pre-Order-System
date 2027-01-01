import React, { useState, useEffect, useCallback } from 'react';
import { Link } from 'react-router-dom';
import { Footer } from '../components/common/Footer';
import { useOrders } from '../context/OrderContext';
import { useTime } from '../context/TimeContext';
import { adminAPI } from '../services/api';
import {
  formatOrderStatusLabel,
  getOrderStatusBadgeClasses,
  getPaymentStatusBadgeClasses,
  normalizeOrderStatus
} from '../utils/orderHelpers';
import {
  ChefHat,
  UtensilsCrossed,
  Clock,
  CheckCircle2,
  PackageCheck,
  ArrowRight,
  RefreshCw,
  Calendar,
  Layers,
  IndianRupee,
  Users,
  AlertTriangle,
  BarChart3
} from 'lucide-react';

export const AdminDashboard = () => {
  const { orders, advanceOrderStatus, refreshOrders, refreshMenu } = useOrders();
  const { formattedDate, formattedTime } = useTime();

  const [summary, setSummary] = useState(null);
  const [stockAlerts, setStockAlerts] = useState(null);
  const [loading, setLoading] = useState(true);
  const [errorMsg, setErrorMsg] = useState('');
  const [advancingId, setAdvancingId] = useState(null);

  const loadDashboardData = useCallback(async () => {
    setErrorMsg('');
    try {
      const [sumData, alertData] = await Promise.all([
        adminAPI.getDashboardSummary(10),
        adminAPI.getStockAlerts(10)
      ]);
      setSummary(sumData);
      setStockAlerts(alertData);
    } catch (err) {
      setErrorMsg(err?.message || 'Unable to load dashboard summary.');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadDashboardData();
  }, [loadDashboardData]);

  const handleRefreshAll = async () => {
    setLoading(true);
    await Promise.all([loadDashboardData(), refreshOrders(), refreshMenu()]);
    setLoading(false);
  };

  const handleAdvance = async (orderId) => {
    setAdvancingId(orderId);
    setErrorMsg('');
    try {
      await advanceOrderStatus(orderId);
      await loadDashboardData();
    } catch (err) {
      setErrorMsg(err?.message || 'Unable to advance order status.');
    } finally {
      setAdvancingId(null);
    }
  };

  // Active Queue sorted to highlight immediate preparation/ready tasks
  const activeQueue = orders
    .filter((o) => {
      const st = normalizeOrderStatus(o.orderStatus || o.status);
      return st === 'CONFIRMED' || st === 'PREPARING' || st === 'READY_FOR_PICKUP';
    })
    .slice(0, 10);

  return (
    <div className="min-h-screen flex flex-col bg-[var(--bg-page)] text-[var(--text-primary)] transition-colors">

      <main className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8 py-8 sm:py-10 flex-1 w-full space-y-6">

        {/* Top Operational Banner */}
        <div className="bg-[#0F172A] text-white rounded-3xl p-6 sm:p-8 shadow-xl flex flex-col md:flex-row md:items-center justify-between gap-4 border border-slate-800">
          <div className="space-y-1">
            <div className="flex items-center gap-2">
              <span className="px-2.5 py-0.5 rounded-full bg-emerald-500/20 text-emerald-300 border border-emerald-500/30 text-[10px] font-black uppercase tracking-wider">
                CANTEEN ADMINISTRATION PORTAL
              </span>
              <span className="text-xs text-slate-400 font-mono">Pragati University</span>
            </div>
            <h1 className="text-2xl sm:text-3xl font-black tracking-tight">
              Canteen Operations Dashboard
            </h1>
            <p className="text-xs text-slate-300">
              Monitor live revenue, campus orders, kitchen queue, inventory alerts, and reports.
            </p>
          </div>

          <div className="flex flex-wrap items-center gap-3">
            <div className="bg-slate-800/80 border border-slate-700/80 rounded-2xl p-4 text-left md:text-right shrink-0 space-y-1">
              <span className="text-[10px] uppercase tracking-wider text-slate-400 font-bold block">Campus Date &amp; Time</span>
              <div className="text-sm font-black text-teal-400">{formattedTime}</div>
              <span className="text-[11px] text-slate-300 block">{formattedDate}</span>
            </div>

            <button
              type="button"
              onClick={handleRefreshAll}
              disabled={loading}
              className="px-4 py-3 rounded-2xl bg-slate-800 hover:bg-slate-700 border border-slate-700 text-xs font-bold inline-flex items-center gap-1.5 transition"
            >
              <RefreshCw className={`w-4 h-4 ${loading ? 'animate-spin' : ''}`} />
              <span>Sync</span>
            </button>
          </div>
        </div>

        {errorMsg && (
          <div className="p-3.5 rounded-2xl bg-rose-50 dark:bg-rose-950/50 border border-rose-200 dark:border-rose-800 text-rose-800 dark:text-rose-300 text-xs font-bold">
            {errorMsg}
          </div>
        )}

        {/* Primary KPI Metrics (Backend Authoritative) */}
        <div className="grid grid-cols-2 md:grid-cols-4 gap-4">
          <div className="bg-white dark:bg-[#172033] p-5 rounded-3xl border border-emerald-200 dark:border-emerald-900/60 shadow-soft">
            <div className="flex items-center justify-between text-emerald-600 dark:text-emerald-400 mb-1.5">
              <span className="text-[11px] font-bold uppercase tracking-wider">Today&apos;s Revenue</span>
              <IndianRupee className="w-4 h-4" />
            </div>
            <div className="text-2xl sm:text-3xl font-black text-slate-900 dark:text-[#F8FAFC]">
              ₹{Number(summary?.todaysSuccessfulRevenue ?? 0).toFixed(2)}
            </div>
            <span className="text-[11px] text-slate-500 dark:text-[#94A3B8] mt-1 block font-medium">
              Total Captured: ₹{Number(summary?.totalSuccessfulRevenue ?? 0).toFixed(2)}
            </span>
          </div>

          <div className="bg-white dark:bg-[#172033] p-5 rounded-3xl border border-blue-200 dark:border-blue-900/60 shadow-soft">
            <div className="flex items-center justify-between text-blue-600 dark:text-blue-400 mb-1.5">
              <span className="text-[11px] font-bold uppercase tracking-wider">Orders Today</span>
              <Layers className="w-4 h-4" />
            </div>
            <div className="text-2xl sm:text-3xl font-black text-slate-900 dark:text-[#F8FAFC]">
              {summary?.totalOrdersToday ?? 0}
            </div>
            <span className="text-[11px] text-slate-500 dark:text-[#94A3B8] mt-1 block font-medium">
              Pending Payment: {summary?.pendingPaymentOrders ?? 0} • Cancelled: {summary?.cancelledOrders ?? 0}
            </span>
          </div>

          <div className="bg-white dark:bg-[#172033] p-5 rounded-3xl border border-purple-200 dark:border-purple-900/60 shadow-soft">
            <div className="flex items-center justify-between text-purple-600 dark:text-purple-400 mb-1.5">
              <span className="text-[11px] font-bold uppercase tracking-wider">Campus Users</span>
              <Users className="w-4 h-4" />
            </div>
            <div className="text-2xl sm:text-3xl font-black text-slate-900 dark:text-[#F8FAFC]">
              {(summary?.totalRegisteredStudents ?? 0) + (summary?.totalRegisteredFaculty ?? 0)}
            </div>
            <span className="text-[11px] text-slate-500 dark:text-[#94A3B8] mt-1 block font-medium">
              {summary?.totalRegisteredStudents ?? 0} Students • {summary?.totalRegisteredFaculty ?? 0} Faculty
            </span>
          </div>

          <div className="bg-white dark:bg-[#172033] p-5 rounded-3xl border border-amber-200 dark:border-amber-900/60 shadow-soft">
            <div className="flex items-center justify-between text-amber-600 dark:text-amber-400 mb-1.5">
              <span className="text-[11px] font-bold uppercase tracking-wider">Inventory Health</span>
              <AlertTriangle className="w-4 h-4" />
            </div>
            <div className="text-2xl sm:text-3xl font-black text-slate-900 dark:text-[#F8FAFC]">
              {summary?.totalActiveFoodItems ?? 0} <span className="text-xs font-bold text-slate-400">active</span>
            </div>
            <span className="text-[11px] text-amber-700 dark:text-amber-400 mt-1 block font-bold">
              Low Stock: {summary?.lowStockFoodItemCount ?? 0} • Out: {summary?.outOfStockFoodItemCount ?? 0}
            </span>
          </div>
        </div>

        {/* Order Status Breakdown Strip */}
        <div className="grid grid-cols-2 sm:grid-cols-4 gap-4">
          <div className="bg-white dark:bg-[#172033] p-4 rounded-2xl border border-slate-200 dark:border-[#334155] flex items-center justify-between">
            <div>
              <span className="text-[10px] font-bold text-slate-400 uppercase block">Confirmed</span>
              <span className="text-2xl font-black text-blue-600 dark:text-blue-400">{summary?.confirmedOrders ?? 0}</span>
            </div>
            <Clock className="w-5 h-5 text-blue-500" />
          </div>
          <div className="bg-white dark:bg-[#172033] p-4 rounded-2xl border border-slate-200 dark:border-[#334155] flex items-center justify-between">
            <div>
              <span className="text-[10px] font-bold text-slate-400 uppercase block">Preparing</span>
              <span className="text-2xl font-black text-amber-600 dark:text-amber-400">{summary?.preparingOrders ?? 0}</span>
            </div>
            <ChefHat className="w-5 h-5 text-amber-500" />
          </div>
          <div className="bg-white dark:bg-[#172033] p-4 rounded-2xl border border-slate-200 dark:border-[#334155] flex items-center justify-between">
            <div>
              <span className="text-[10px] font-bold text-slate-400 uppercase block">Ready Pickup</span>
              <span className="text-2xl font-black text-emerald-600 dark:text-emerald-400">{summary?.readyForPickupOrders ?? 0}</span>
            </div>
            <PackageCheck className="w-5 h-5 text-emerald-500" />
          </div>
          <div className="bg-white dark:bg-[#172033] p-4 rounded-2xl border border-slate-200 dark:border-[#334155] flex items-center justify-between">
            <div>
              <span className="text-[10px] font-bold text-slate-400 uppercase block">Completed</span>
              <span className="text-2xl font-black text-teal-600 dark:text-teal-400">{summary?.completedOrders ?? 0}</span>
            </div>
            <CheckCircle2 className="w-5 h-5 text-teal-500" />
          </div>
        </div>

        {/* Low Stock Alert Strip if present */}
        {stockAlerts && (stockAlerts.lowStockItems?.length > 0 || stockAlerts.outOfStockItems?.length > 0) && (
          <div className="p-4 rounded-2xl bg-amber-50 dark:bg-amber-950/30 border border-amber-200 dark:border-amber-800/60 flex flex-col sm:flex-row sm:items-center justify-between gap-3">
            <div className="flex items-start gap-2.5 text-xs">
              <AlertTriangle className="w-5 h-5 text-amber-600 dark:text-amber-400 shrink-0 mt-0.5" />
              <div>
                <p className="font-black text-amber-950 dark:text-amber-200">
                  Inventory Attention Needed ({stockAlerts.lowStockCount} Low Stock, {stockAlerts.outOfStockCount} Out of Stock)
                </p>
                <p className="text-[11px] text-amber-800 dark:text-amber-300 mt-0.5">
                  {[...(stockAlerts.outOfStockItems || []), ...(stockAlerts.lowStockItems || [])]
                    .slice(0, 5)
                    .map((i) => `${i.foodName} (${i.availableStock} left)`)
                    .join(' • ')}
                </p>
              </div>
            </div>
            <Link
              to="/admin/menu?tab=stock"
              className="px-4 py-2 rounded-xl bg-amber-600 hover:bg-amber-700 text-white font-bold text-xs shrink-0 text-center"
            >
              Adjust Stock →
            </Link>
          </div>
        )}

        {/* Quick Operations & Navigation Shortcuts */}
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-5">
          <div className="bg-white dark:bg-[#172033] p-5 rounded-3xl border border-slate-200 dark:border-[#334155] shadow-soft hover:shadow-soft-lg hover:-translate-y-0.5 transition-all duration-200 flex flex-col justify-between space-y-4">
            <div>
              <div className="w-10 h-10 rounded-2xl bg-teal-50 dark:bg-[#1E293B] text-teal-600 dark:text-teal-400 flex items-center justify-center mb-3">
                <UtensilsCrossed className="w-5 h-5" />
              </div>
              <h3 className="font-extrabold text-slate-900 dark:text-[#F8FAFC] text-base">Menu Management</h3>
              <p className="text-xs text-slate-500 dark:text-[#94A3B8] mt-1 leading-relaxed">
                Manage today&apos;s stock, food items, categories, pricing, and daily menu schedules.
              </p>
            </div>
            <Link
              to="/admin/menu"
              className="py-2.5 px-4 rounded-xl bg-teal-50 dark:bg-[#1E293B] hover:bg-teal-100 dark:hover:bg-[#334155] text-teal-800 dark:text-teal-300 font-extrabold text-xs flex items-center justify-between transition"
            >
              <span>Open Menu Management</span>
              <ArrowRight className="w-4 h-4" />
            </Link>
          </div>

          <div className="bg-white dark:bg-[#172033] p-5 rounded-3xl border border-slate-200 dark:border-[#334155] shadow-soft hover:shadow-soft-lg hover:-translate-y-0.5 transition-all duration-200 flex flex-col justify-between space-y-4">
            <div>
              <div className="w-10 h-10 rounded-2xl bg-blue-50 dark:bg-[#1E293B] text-blue-600 dark:text-blue-400 flex items-center justify-center mb-3">
                <Layers className="w-5 h-5" />
              </div>
              <h3 className="font-extrabold text-slate-900 dark:text-[#F8FAFC] text-base">Order Management</h3>
              <p className="text-xs text-slate-500 dark:text-[#94A3B8] mt-1 leading-relaxed">
                Filter all campus orders, update statuses, and coordinate chef preparation.
              </p>
            </div>
            <Link
              to="/admin/orders"
              className="py-2.5 px-4 rounded-xl bg-blue-50 dark:bg-[#1E293B] hover:bg-blue-100 dark:hover:bg-[#334155] text-blue-800 dark:text-blue-300 font-extrabold text-xs flex items-center justify-between transition"
            >
              <span>Open Order Management</span>
              <ArrowRight className="w-4 h-4" />
            </Link>
          </div>

          <div className="bg-white dark:bg-[#172033] p-5 rounded-3xl border border-slate-200 dark:border-[#334155] shadow-soft hover:shadow-soft-lg hover:-translate-y-0.5 transition-all duration-200 flex flex-col justify-between space-y-4">
            <div>
              <div className="w-10 h-10 rounded-2xl bg-purple-50 dark:bg-[#1E293B] text-purple-600 dark:text-purple-400 flex items-center justify-center mb-3">
                <Users className="w-5 h-5" />
              </div>
              <h3 className="font-extrabold text-slate-900 dark:text-[#F8FAFC] text-base">Campus User Directory</h3>
              <p className="text-xs text-slate-500 dark:text-[#94A3B8] mt-1 leading-relaxed">
                Search Student and Faculty accounts, filter by role, and toggle status.
              </p>
            </div>
            <Link
              to="/admin/users"
              className="py-2.5 px-4 rounded-xl bg-purple-50 dark:bg-[#1E293B] hover:bg-purple-100 dark:hover:bg-[#334155] text-purple-800 dark:text-purple-300 font-extrabold text-xs flex items-center justify-between transition"
            >
              <span>Manage Users</span>
              <ArrowRight className="w-4 h-4" />
            </Link>
          </div>

          <div className="bg-white dark:bg-[#172033] p-5 rounded-3xl border border-slate-200 dark:border-[#334155] shadow-soft hover:shadow-soft-lg hover:-translate-y-0.5 transition-all duration-200 flex flex-col justify-between space-y-4">
            <div>
              <div className="w-10 h-10 rounded-2xl bg-emerald-50 dark:bg-[#1E293B] text-emerald-600 dark:text-emerald-400 flex items-center justify-center mb-3">
                <BarChart3 className="w-5 h-5" />
              </div>
              <h3 className="font-extrabold text-slate-900 dark:text-[#F8FAFC] text-base">Reports &amp; CSV Exports</h3>
              <p className="text-xs text-slate-500 dark:text-[#94A3B8] mt-1 leading-relaxed">
                Sales trends, order analytics, top-selling dishes, and downloadable CSVs.
              </p>
            </div>
            <Link
              to="/admin/reports"
              className="py-2.5 px-4 rounded-xl bg-emerald-50 dark:bg-[#1E293B] hover:bg-emerald-100 dark:hover:bg-[#334155] text-emerald-800 dark:text-emerald-300 font-extrabold text-xs flex items-center justify-between transition"
            >
              <span>View Analytics</span>
              <ArrowRight className="w-4 h-4" />
            </Link>
          </div>
        </div>

        {/* Live Active Kitchen Queue Table */}
        <div className="bg-white dark:bg-[#172033] rounded-3xl border border-slate-200 dark:border-[#334155] shadow-soft overflow-hidden space-y-4 p-5 sm:p-6">
          <div className="flex flex-col sm:flex-row sm:items-center justify-between pb-3 border-b border-slate-100 dark:border-[#334155] gap-2">
            <div>
              <div className="flex items-center gap-2">
                <span className="w-2.5 h-2.5 rounded-full bg-emerald-500 animate-pulse"></span>
                <h3 className="font-extrabold text-slate-900 dark:text-[#F8FAFC] text-base">
                  Active Orders Queue ({activeQueue.length})
                </h3>
              </div>
              <p className="text-xs text-slate-500 dark:text-[#94A3B8]">
                Paid orders requiring kitchen preparation or pickup verification
              </p>
            </div>

            <div className="flex items-center gap-3">
              <Link to="/admin/orders?tab=chef" className="text-xs font-bold text-teal-600 dark:text-teal-400 hover:underline">
                Chef Preparation →
              </Link>
              <Link to="/admin/orders?tab=orders" className="text-xs font-bold text-blue-600 dark:text-blue-400 hover:underline">
                All Orders →
              </Link>
            </div>
          </div>

          <div className="overflow-x-auto">
            <table className="w-full text-left border-collapse text-xs">
              <thead>
                <tr className="border-b border-slate-200 dark:border-[#334155] bg-slate-50/70 dark:bg-[#1E293B] text-[11px] font-bold text-slate-500 dark:text-[#94A3B8] uppercase tracking-wider">
                  <th className="py-3 px-4">Order &amp; Token</th>
                  <th className="py-3 px-4">College Member</th>
                  <th className="py-3 px-4">Dishes</th>
                  <th className="py-3 px-4">Amount (₹)</th>
                  <th className="py-3 px-4">Payment</th>
                  <th className="py-3 px-4">Status</th>
                  <th className="py-3 px-4 text-right">Action</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100 dark:divide-[#334155]">
                {activeQueue.length === 0 ? (
                  <tr>
                    <td colSpan={7} className="py-8 text-center text-slate-400 dark:text-[#94A3B8]">
                      No active confirmed orders in the kitchen queue right now.
                    </td>
                  </tr>
                ) : (
                  activeQueue.map((ord) => {
                    const normStatus = normalizeOrderStatus(ord.orderStatus || ord.status);
                    return (
                      <tr key={ord.id} className="hover:bg-slate-50/60 dark:hover:bg-[#1E293B]/60 transition">
                        <td className="py-3.5 px-4">
                          <span className="font-mono font-bold text-slate-900 dark:text-[#F8FAFC] block">
                            {ord.orderNumber}
                          </span>
                          <span className="text-[10px] text-blue-700 dark:text-blue-300 font-bold bg-blue-50 dark:bg-blue-950/60 px-2 py-0.5 rounded border border-blue-200 dark:border-blue-800 inline-block mt-0.5">
                            {ord.tokenNumber}
                          </span>
                        </td>
                        <td className="py-3.5 px-4">
                          <span className="font-bold text-slate-800 dark:text-[#F8FAFC] block">{ord.userName}</span>
                          <span className="text-[10px] font-mono text-slate-500 dark:text-[#94A3B8]">
                            {ord.userRegistrationId} ({ord.userRole})
                          </span>
                        </td>
                        <td className="py-3.5 px-4 max-w-[220px]">
                          <span className="font-semibold text-slate-800 dark:text-[#CBD5E1] truncate block">
                            {ord.items?.map((i) => `${i.name} (×${i.quantity})`).join(', ')}
                          </span>
                        </td>
                        <td className="py-3.5 px-4 font-black text-slate-900 dark:text-[#F8FAFC]">
                          ₹{Number(ord.totalAmount).toFixed(2)}
                        </td>
                        <td className="py-3.5 px-4">
                          <span className={`px-2 py-0.5 rounded-full text-[10px] font-black uppercase border ${getPaymentStatusBadgeClasses(ord.paymentStatus)}`}>
                            {ord.paymentStatus}
                          </span>
                        </td>
                        <td className="py-3.5 px-4">
                          <span className={`px-2.5 py-0.5 rounded-full text-[10px] font-black uppercase border ${getOrderStatusBadgeClasses(normStatus)}`}>
                            {formatOrderStatusLabel(normStatus)}
                          </span>
                        </td>
                        <td className="py-3.5 px-4 text-right">
                          <button
                            type="button"
                            disabled={advancingId === ord.id}
                            onClick={() => handleAdvance(ord.id)}
                            className="px-3 py-1.5 rounded-xl bg-teal-50 dark:bg-teal-950/60 hover:bg-teal-100 dark:hover:bg-teal-900/60 text-teal-800 dark:text-teal-300 border border-teal-300 dark:border-teal-700 font-extrabold text-[11px] transition inline-flex items-center gap-1 disabled:opacity-50"
                          >
                            <RefreshCw className={`w-3 h-3 ${advancingId === ord.id ? 'animate-spin' : ''}`} />
                            <span>{advancingId === ord.id ? 'Updating...' : 'Advance'}</span>
                          </button>
                        </td>
                      </tr>
                    );
                  })
                )}
              </tbody>
            </table>
          </div>
        </div>

      </main>

      <Footer />
    </div>
  );
};

export default AdminDashboard;
