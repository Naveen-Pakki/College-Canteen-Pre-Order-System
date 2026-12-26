import React, { useState, useEffect, useCallback } from 'react';
import { Link } from 'react-router-dom';
import { Navbar } from '../components/common/Navbar';
import { Footer } from '../components/common/Footer';
import { adminAPI } from '../services/api';
import {
  formatOrderStatusLabel,
  getOrderStatusBadgeClasses,
  getPaymentStatusBadgeClasses
} from '../utils/orderHelpers';
import {
  BarChart3,
  Download,
  RefreshCw,
  IndianRupee,
  TrendingUp,
  Award,
  Package,
  Layers,
  AlertCircle
} from 'lucide-react';

function getTodayIso() {
  return new Date().toLocaleDateString('en-CA', { timeZone: 'Asia/Kolkata' });
}

function getDaysAgoIso(days) {
  const d = new Date();
  d.setDate(d.getDate() - days);
  return d.toLocaleDateString('en-CA', { timeZone: 'Asia/Kolkata' });
}

export const AdminReports = () => {
  const [activeTab, setActiveTab] = useState('sales'); // sales | orders | popular | category | inventory
  const [startDate, setStartDate] = useState(() => getDaysAgoIso(30));
  const [endDate, setEndDate] = useState(() => getTodayIso());
  const [groupBy, setGroupBy] = useState('DAILY');
  const [paymentStatus, setPaymentStatus] = useState('');
  const [threshold, setThreshold] = useState(10);

  const [salesReport, setSalesReport] = useState(null);
  const [orderReport, setOrderReport] = useState(null);
  const [popularReport, setPopularReport] = useState(null);
  const [categoryReport, setCategoryReport] = useState(null);
  const [inventoryReport, setInventoryReport] = useState(null);

  const [loading, setLoading] = useState(true);
  const [exporting, setExporting] = useState(false);
  const [errorMsg, setErrorMsg] = useState('');

  const loadReports = useCallback(async () => {
    setLoading(true);
    setErrorMsg('');
    try {
      const [sales, ordersRep, popular, categoryRep, invRep] = await Promise.all([
        adminAPI.getSalesReport({
          startDate,
          endDate,
          groupBy,
          paymentStatus: paymentStatus || undefined
        }),
        adminAPI.getOrderReport({ startDate, endDate, paymentStatus: paymentStatus || undefined }),
        adminAPI.getPopularFoodsReport({ startDate, endDate, sortBy: 'quantity', limit: 20 }),
        adminAPI.getCategoryPerformanceReport({ startDate, endDate }),
        adminAPI.getInventoryReport({ threshold: Number(threshold) || 10 })
      ]);
      setSalesReport(sales);
      setOrderReport(ordersRep);
      setPopularReport(popular);
      setCategoryReport(categoryRep);
      setInventoryReport(invRep);
    } catch (err) {
      setErrorMsg(err?.message || 'Unable to generate reports. Check date range parameters.');
    } finally {
      setLoading(false);
    }
  }, [startDate, endDate, groupBy, paymentStatus, threshold]);

  useEffect(() => {
    loadReports();
  }, [loadReports]);

  const handleExport = async (type) => {
    if (exporting) return;
    setExporting(true);
    setErrorMsg('');
    try {
      if (type === 'sales') {
        await adminAPI.exportSalesCsv({
          startDate,
          endDate,
          groupBy,
          paymentStatus: paymentStatus || undefined
        });
      } else if (type === 'orders') {
        await adminAPI.exportOrdersCsv({
          startDate,
          endDate,
          paymentStatus: paymentStatus || undefined
        });
      } else if (type === 'popular') {
        await adminAPI.exportPopularFoodsCsv({ startDate, endDate, sortBy: 'quantity', limit: 50 });
      } else if (type === 'inventory') {
        await adminAPI.exportInventoryCsv({ threshold: Number(threshold) || 10 });
      }
    } catch (err) {
      setErrorMsg(err?.message || 'CSV export failed.');
    } finally {
      setExporting(false);
    }
  };

  const tabs = [
    { key: 'sales', label: 'Sales & Revenue', icon: IndianRupee },
    { key: 'orders', label: 'Order Breakdown', icon: Layers },
    { key: 'popular', label: 'Popular Foods', icon: Award },
    { key: 'category', label: 'Category Share', icon: TrendingUp },
    { key: 'inventory', label: 'Inventory & Audits', icon: Package }
  ];

  return (
    <div className="min-h-screen flex flex-col bg-[var(--bg-page)] text-[var(--text-primary)] transition-colors">
      <Navbar />

      <main className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8 py-8 sm:py-10 flex-1 w-full space-y-6 pb-24">

        <div className="flex items-center gap-2 text-xs font-semibold text-slate-400 dark:text-[#94A3B8]">
          <Link to="/admin/dashboard" className="hover:text-blue-600 dark:hover:text-blue-400">Admin</Link>
          <span>/</span>
          <span className="text-slate-800 dark:text-[#F8FAFC]">Reports &amp; Analytics</span>
        </div>

        <div className="flex flex-col sm:flex-row sm:items-center justify-between pb-4 border-b border-slate-200 dark:border-[#334155] gap-3">
          <div>
            <h1 className="text-2xl sm:text-3xl font-black text-slate-900 dark:text-[#F8FAFC] tracking-tight flex items-center gap-2">
              <BarChart3 className="w-7 h-7 text-emerald-600 dark:text-emerald-400" />
              <span>Canteen Reports &amp; Financial Analytics</span>
            </h1>
            <p className="text-xs text-slate-500 dark:text-[#94A3B8] mt-0.5">
              Server-calculated revenue (captured Razorpay payments only), order trends, food snapshots, and CSV exports.
            </p>
          </div>

          <button
            type="button"
            onClick={loadReports}
            disabled={loading}
            className="px-4 py-2.5 rounded-xl bg-blue-600 hover:bg-blue-700 text-white font-bold text-xs inline-flex items-center gap-1.5 shadow-md transition self-start sm:self-auto"
          >
            <RefreshCw className={`w-4 h-4 ${loading ? 'animate-spin' : ''}`} />
            <span>Refresh Reports</span>
          </button>
        </div>

        {errorMsg && (
          <div className="p-3.5 rounded-2xl bg-rose-50 dark:bg-rose-950/50 border border-rose-200 dark:border-rose-800 text-rose-800 dark:text-rose-300 text-xs font-bold flex items-center gap-2">
            <AlertCircle className="w-4 h-4 shrink-0" />
            <span>{errorMsg}</span>
          </div>
        )}

        {/* Filter Controls */}
        <div className="bg-white dark:bg-[#172033] rounded-3xl p-4 sm:p-5 border border-slate-200 dark:border-[#334155] shadow-soft grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-5 gap-3 text-xs">
          <div>
            <label className="block font-bold text-slate-500 dark:text-[#94A3B8] mb-1">Start Date</label>
            <input
              type="date"
              value={startDate}
              onChange={(e) => setStartDate(e.target.value)}
              className="w-full px-3 py-2 rounded-xl bg-slate-50 dark:bg-[#1E293B] border border-slate-200 dark:border-[#334155]"
            />
          </div>
          <div>
            <label className="block font-bold text-slate-500 dark:text-[#94A3B8] mb-1">End Date</label>
            <input
              type="date"
              value={endDate}
              onChange={(e) => setEndDate(e.target.value)}
              className="w-full px-3 py-2 rounded-xl bg-slate-50 dark:bg-[#1E293B] border border-slate-200 dark:border-[#334155]"
            />
          </div>
          <div>
            <label className="block font-bold text-slate-500 dark:text-[#94A3B8] mb-1">Sales Grouping</label>
            <select
              value={groupBy}
              onChange={(e) => setGroupBy(e.target.value)}
              className="w-full px-3 py-2 rounded-xl bg-slate-50 dark:bg-[#1E293B] border border-slate-200 dark:border-[#334155] font-semibold"
            >
              <option value="DAILY">Daily</option>
              <option value="WEEKLY">Weekly</option>
              <option value="MONTHLY">Monthly</option>
            </select>
          </div>
          <div>
            <label className="block font-bold text-slate-500 dark:text-[#94A3B8] mb-1">Payment Status</label>
            <select
              value={paymentStatus}
              onChange={(e) => setPaymentStatus(e.target.value)}
              className="w-full px-3 py-2 rounded-xl bg-slate-50 dark:bg-[#1E293B] border border-slate-200 dark:border-[#334155] font-semibold"
            >
              <option value="">All Statuses</option>
              <option value="SUCCESS">SUCCESS (Captured)</option>
              <option value="PENDING">PENDING</option>
              <option value="FAILED">FAILED</option>
              <option value="REFUNDED">REFUNDED</option>
            </select>
          </div>
          <div>
            <label className="block font-bold text-slate-500 dark:text-[#94A3B8] mb-1">Low Stock Threshold</label>
            <input
              type="number"
              min="1"
              value={threshold}
              onChange={(e) => setThreshold(e.target.value)}
              className="w-full px-3 py-2 rounded-xl bg-slate-50 dark:bg-[#1E293B] border border-slate-200 dark:border-[#334155]"
            />
          </div>
        </div>

        {/* Navigation Tabs */}
        <div className="flex flex-wrap items-center gap-2">
          {tabs.map((t) => {
            const Icon = t.icon;
            const active = activeTab === t.key;
            return (
              <button
                key={t.key}
                type="button"
                onClick={() => setActiveTab(t.key)}
                className={`px-4 py-2.5 rounded-2xl text-xs font-extrabold inline-flex items-center gap-1.5 border transition ${
                  active
                    ? 'bg-slate-900 dark:bg-blue-600 text-white border-slate-900 dark:border-blue-600 shadow-sm'
                    : 'bg-white dark:bg-[#172033] text-slate-700 dark:text-[#CBD5E1] border-slate-200 dark:border-[#334155]'
                }`}
              >
                <Icon className="w-3.5 h-3.5" />
                <span>{t.label}</span>
              </button>
            );
          })}
        </div>

        {/* TAB 1: SALES & REVENUE */}
        {activeTab === 'sales' && salesReport && (
          <div className="space-y-5">
            <div className="grid grid-cols-2 lg:grid-cols-4 gap-4">
              <div className="bg-white dark:bg-[#172033] p-5 rounded-3xl border border-slate-200 dark:border-[#334155]">
                <span className="text-[11px] font-bold text-slate-400 uppercase block">Successful Revenue</span>
                <span className="text-2xl font-black text-emerald-600 dark:text-emerald-400 mt-1 block">
                  ₹{Number(salesReport.totalSuccessfulRevenue ?? 0).toFixed(2)}
                </span>
              </div>
              <div className="bg-white dark:bg-[#172033] p-5 rounded-3xl border border-slate-200 dark:border-[#334155]">
                <span className="text-[11px] font-bold text-slate-400 uppercase block">Captured Payments</span>
                <span className="text-2xl font-black text-slate-900 dark:text-[#F8FAFC] mt-1 block">
                  {salesReport.totalCapturedPayments ?? 0}
                </span>
              </div>
              <div className="bg-white dark:bg-[#172033] p-5 rounded-3xl border border-slate-200 dark:border-[#334155]">
                <span className="text-[11px] font-bold text-slate-400 uppercase block">Total Orders</span>
                <span className="text-2xl font-black text-blue-600 dark:text-blue-400 mt-1 block">
                  {salesReport.totalOrders ?? 0}
                </span>
              </div>
              <div className="bg-white dark:bg-[#172033] p-5 rounded-3xl border border-slate-200 dark:border-[#334155]">
                <span className="text-[11px] font-bold text-slate-400 uppercase block">Avg Order Value</span>
                <span className="text-2xl font-black text-slate-900 dark:text-[#F8FAFC] mt-1 block">
                  ₹{Number(salesReport.averageOrderValue ?? 0).toFixed(2)}
                </span>
              </div>
            </div>

            {salesReport.previousPeriodComparison && (
              <div className="p-4 rounded-2xl bg-blue-50/70 dark:bg-blue-950/30 border border-blue-200 dark:border-blue-800 text-xs flex flex-wrap items-center justify-between gap-3">
                <div>
                  <span className="font-black text-blue-950 dark:text-blue-200 block">
                    Previous Equivalent Period ({salesReport.previousPeriodComparison.previousStartDate} to {salesReport.previousPeriodComparison.previousEndDate})
                  </span>
                  <span className="text-[11px] text-blue-800 dark:text-blue-300">
                    Previous Revenue: ₹{Number(salesReport.previousPeriodComparison.previousSuccessfulRevenue ?? 0).toFixed(2)} •
                    Change: ₹{Number(salesReport.previousPeriodComparison.revenueChangeAmount ?? 0).toFixed(2)}
                    {salesReport.previousPeriodComparison.percentageComparable && ` (${salesReport.previousPeriodComparison.revenueChangePercentage}%)`}
                  </span>
                </div>
                <button
                  type="button"
                  onClick={() => handleExport('sales')}
                  disabled={exporting}
                  className="px-4 py-2 rounded-xl bg-emerald-600 hover:bg-emerald-700 text-white font-bold text-xs inline-flex items-center gap-1.5"
                >
                  <Download className="w-3.5 h-3.5" />
                  <span>Export Sales CSV</span>
                </button>
              </div>
            )}

            <div className="bg-white dark:bg-[#172033] rounded-3xl border border-slate-200 dark:border-[#334155] overflow-hidden">
              <div className="overflow-x-auto">
                <table className="w-full text-left text-xs">
                  <thead>
                    <tr className="border-b border-slate-200 dark:border-[#334155] bg-slate-50 dark:bg-[#1E293B] text-[11px] font-bold text-slate-500 uppercase">
                      <th className="py-3 px-4">Period ({groupBy})</th>
                      <th className="py-3 px-4">Range</th>
                      <th className="py-3 px-4">Orders</th>
                      <th className="py-3 px-4">Captured Payments</th>
                      <th className="py-3 px-4 text-right">Successful Revenue (₹)</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100 dark:divide-[#334155]">
                    {(salesReport.groupedRevenue || []).length === 0 ? (
                      <tr><td colSpan={5} className="py-8 text-center text-slate-400">No revenue records for selected period.</td></tr>
                    ) : (
                      salesReport.groupedRevenue.map((row, idx) => (
                        <tr key={idx}>
                          <td className="py-3 px-4 font-bold">{row.periodLabel}</td>
                          <td className="py-3 px-4 font-mono text-[11px] text-slate-500">{row.periodStart} → {row.periodEnd}</td>
                          <td className="py-3 px-4 font-bold">{row.orderCount}</td>
                          <td className="py-3 px-4 font-bold">{row.capturedPaymentCount}</td>
                          <td className="py-3 px-4 text-right font-black text-emerald-600 dark:text-emerald-400">
                            ₹{Number(row.revenue ?? 0).toFixed(2)}
                          </td>
                        </tr>
                      ))
                    )}
                  </tbody>
                </table>
              </div>
            </div>
          </div>
        )}

        {/* TAB 2: ORDER BREAKDOWN */}
        {activeTab === 'orders' && orderReport && (
          <div className="space-y-5">
            <div className="flex justify-end">
              <button
                type="button"
                onClick={() => handleExport('orders')}
                disabled={exporting}
                className="px-4 py-2 rounded-xl bg-emerald-600 hover:bg-emerald-700 text-white font-bold text-xs inline-flex items-center gap-1.5"
              >
                <Download className="w-3.5 h-3.5" />
                <span>Export Orders CSV</span>
              </button>
            </div>

            <div className="grid grid-cols-2 lg:grid-cols-4 gap-4">
              <div className="bg-white dark:bg-[#172033] p-5 rounded-3xl border border-slate-200 dark:border-[#334155]">
                <span className="text-[11px] font-bold text-slate-400 uppercase block">Total Orders</span>
                <span className="text-2xl font-black mt-1 block">{orderReport.totalOrders ?? 0}</span>
              </div>
              <div className="bg-white dark:bg-[#172033] p-5 rounded-3xl border border-slate-200 dark:border-[#334155]">
                <span className="text-[11px] font-bold text-slate-400 uppercase block">Completed</span>
                <span className="text-2xl font-black text-teal-600 dark:text-teal-400 mt-1 block">{orderReport.completedOrders ?? 0}</span>
              </div>
              <div className="bg-white dark:bg-[#172033] p-5 rounded-3xl border border-slate-200 dark:border-[#334155]">
                <span className="text-[11px] font-bold text-slate-400 uppercase block">Cancelled</span>
                <span className="text-2xl font-black text-rose-600 dark:text-rose-400 mt-1 block">{orderReport.cancelledOrders ?? 0}</span>
              </div>
              <div className="bg-white dark:bg-[#172033] p-5 rounded-3xl border border-slate-200 dark:border-[#334155]">
                <span className="text-[11px] font-bold text-slate-400 uppercase block">Payment Failures</span>
                <span className="text-2xl font-black text-rose-600 dark:text-rose-400 mt-1 block">{orderReport.paymentFailedCount ?? 0}</span>
              </div>
            </div>

            <div className="grid grid-cols-1 md:grid-cols-2 gap-5">
              <div className="bg-white dark:bg-[#172033] p-5 rounded-3xl border border-slate-200 dark:border-[#334155] space-y-3 text-xs">
                <h3 className="font-black text-sm">Breakdown by Order Status</h3>
                <div className="space-y-2">
                  {Object.entries(orderReport.ordersByOrderStatus || {}).map(([st, cnt]) => (
                    <div key={st} className="flex items-center justify-between py-1.5 border-b border-slate-100 dark:border-[#334155]">
                      <span className={`px-2.5 py-0.5 rounded-full text-[10px] font-black border ${getOrderStatusBadgeClasses(st)}`}>
                        {formatOrderStatusLabel(st)}
                      </span>
                      <span className="font-black text-sm">{cnt}</span>
                    </div>
                  ))}
                </div>
              </div>

              <div className="bg-white dark:bg-[#172033] p-5 rounded-3xl border border-slate-200 dark:border-[#334155] space-y-3 text-xs">
                <h3 className="font-black text-sm">Breakdown by Payment Status</h3>
                <div className="space-y-2">
                  {Object.entries(orderReport.ordersByPaymentStatus || {}).map(([pst, cnt]) => (
                    <div key={pst} className="flex items-center justify-between py-1.5 border-b border-slate-100 dark:border-[#334155]">
                      <span className={`px-2.5 py-0.5 rounded-full text-[10px] font-black border ${getPaymentStatusBadgeClasses(pst)}`}>
                        {pst}
                      </span>
                      <span className="font-black text-sm">{cnt}</span>
                    </div>
                  ))}
                </div>
              </div>
            </div>
          </div>
        )}

        {/* TAB 3: POPULAR FOODS */}
        {activeTab === 'popular' && popularReport && (
          <div className="space-y-4">
            <div className="flex items-center justify-between">
              <p className="text-xs text-slate-500">
                Total Units Sold: <strong>{popularReport.totalUnitsSold ?? 0}</strong> •
                Snapshot Sales: <strong>₹{Number(popularReport.totalSalesRevenue ?? 0).toFixed(2)}</strong>
              </p>
              <button
                type="button"
                onClick={() => handleExport('popular')}
                disabled={exporting}
                className="px-4 py-2 rounded-xl bg-emerald-600 hover:bg-emerald-700 text-white font-bold text-xs inline-flex items-center gap-1.5"
              >
                <Download className="w-3.5 h-3.5" />
                <span>Export Popular Foods CSV</span>
              </button>
            </div>

            <div className="bg-white dark:bg-[#172033] rounded-3xl border border-slate-200 dark:border-[#334155] overflow-hidden">
              <div className="overflow-x-auto">
                <table className="w-full text-left text-xs">
                  <thead>
                    <tr className="border-b border-slate-200 dark:border-[#334155] bg-slate-50 dark:bg-[#1E293B] text-[11px] font-bold text-slate-500 uppercase">
                      <th className="py-3 px-4">Rank</th>
                      <th className="py-3 px-4">Food Item</th>
                      <th className="py-3 px-4">Category</th>
                      <th className="py-3 px-4">Qty Sold</th>
                      <th className="py-3 px-4">Orders</th>
                      <th className="py-3 px-4 text-right">Total Sales (₹)</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100 dark:divide-[#334155]">
                    {(popularReport.items || []).length === 0 ? (
                      <tr><td colSpan={6} className="py-8 text-center text-slate-400">No paid food sales recorded in this date range.</td></tr>
                    ) : (
                      popularReport.items.map((item) => (
                        <tr key={item.rank}>
                          <td className="py-3 px-4 font-black text-blue-600">#{item.rank}</td>
                          <td className="py-3 px-4 font-bold">{item.foodName}</td>
                          <td className="py-3 px-4 text-slate-500">{item.categoryName}</td>
                          <td className="py-3 px-4 font-black">{item.totalQuantitySold}</td>
                          <td className="py-3 px-4">{item.orderCount}</td>
                          <td className="py-3 px-4 text-right font-black text-emerald-600 dark:text-emerald-400">
                            ₹{Number(item.totalSalesAmount ?? 0).toFixed(2)}
                          </td>
                        </tr>
                      ))
                    )}
                  </tbody>
                </table>
              </div>
            </div>
          </div>
        )}

        {/* TAB 4: CATEGORY PERFORMANCE */}
        {activeTab === 'category' && categoryReport && (
          <div className="bg-white dark:bg-[#172033] rounded-3xl border border-slate-200 dark:border-[#334155] overflow-hidden">
            <div className="overflow-x-auto">
              <table className="w-full text-left text-xs">
                <thead>
                  <tr className="border-b border-slate-200 dark:border-[#334155] bg-slate-50 dark:bg-[#1E293B] text-[11px] font-bold text-slate-500 uppercase">
                    <th className="py-3 px-4">Category</th>
                    <th className="py-3 px-4">Units Sold</th>
                    <th className="py-3 px-4">Orders</th>
                    <th className="py-3 px-4">Sales Amount (₹)</th>
                    <th className="py-3 px-4 text-right">Share (%)</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100 dark:divide-[#334155]">
                  {(categoryReport.categories || []).length === 0 ? (
                    <tr><td colSpan={5} className="py-8 text-center text-slate-400">No category sales recorded in this range.</td></tr>
                  ) : (
                    categoryReport.categories.map((cat) => (
                      <tr key={cat.categoryName}>
                        <td className="py-3 px-4 font-bold">{cat.categoryName}</td>
                        <td className="py-3 px-4 font-bold">{cat.quantitySold}</td>
                        <td className="py-3 px-4">{cat.orderCount}</td>
                        <td className="py-3 px-4 font-black text-emerald-600 dark:text-emerald-400">
                          ₹{Number(cat.successfulSalesAmount ?? 0).toFixed(2)}
                        </td>
                        <td className="py-3 px-4 text-right font-mono font-bold">
                          {Number(cat.percentageContribution ?? 0).toFixed(2)}%
                        </td>
                      </tr>
                    ))
                  )}
                </tbody>
              </table>
            </div>
          </div>
        )}

        {/* TAB 5: INVENTORY REPORT */}
        {activeTab === 'inventory' && inventoryReport && (
          <div className="space-y-4">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <div className="text-xs text-slate-500">
                Active Items: <strong>{inventoryReport.totalActiveItems}</strong> •
                Low Stock: <strong className="text-amber-600">{inventoryReport.lowStockCount}</strong> •
                Out of Stock: <strong className="text-rose-600">{inventoryReport.outOfStockCount}</strong> •
                Total Units Available: <strong>{inventoryReport.totalStockUnitsAvailable}</strong>
              </div>
              <button
                type="button"
                onClick={() => handleExport('inventory')}
                disabled={exporting}
                className="px-4 py-2 rounded-xl bg-emerald-600 hover:bg-emerald-700 text-white font-bold text-xs inline-flex items-center gap-1.5"
              >
                <Download className="w-3.5 h-3.5" />
                <span>Export Inventory CSV</span>
              </button>
            </div>

            <div className="bg-white dark:bg-[#172033] rounded-3xl border border-slate-200 dark:border-[#334155] overflow-hidden">
              <div className="overflow-x-auto">
                <table className="w-full text-left text-xs">
                  <thead>
                    <tr className="border-b border-slate-200 dark:border-[#334155] bg-slate-50 dark:bg-[#1E293B] text-[11px] font-bold text-slate-500 uppercase">
                      <th className="py-3 px-4">Food Item</th>
                      <th className="py-3 px-4">Category</th>
                      <th className="py-3 px-4">Price</th>
                      <th className="py-3 px-4">Current Stock</th>
                      <th className="py-3 px-4">Available Today</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100 dark:divide-[#334155]">
                    {(inventoryReport.activeFoodItems || []).map((f) => (
                      <tr key={f.id}>
                        <td className="py-3 px-4 font-bold">{f.foodName}</td>
                        <td className="py-3 px-4 text-slate-500">{f.categoryName}</td>
                        <td className="py-3 px-4 font-bold">₹{Number(f.price).toFixed(2)}</td>
                        <td className="py-3 px-4">
                          <span className={`font-black ${
                            f.availableStock <= 0 ? 'text-rose-600' : f.availableStock <= threshold ? 'text-amber-600' : 'text-emerald-600'
                          }`}>
                            {f.availableStock}
                          </span>
                        </td>
                        <td className="py-3 px-4">{f.availableToday ? 'Yes' : 'Hidden'}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </div>
          </div>
        )}

      </main>

      <Footer />
    </div>
  );
};

export default AdminReports;
