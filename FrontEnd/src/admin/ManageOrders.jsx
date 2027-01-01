import React, { useState, useEffect, useCallback } from 'react';
import { Link } from 'react-router-dom';
import { Navbar } from '../components/common/Navbar';
import { Footer } from '../components/common/Footer';
import { useOrders } from '../context/OrderContext';
import { adminAPI } from '../services/api';
import {
  formatOrderStatusLabel,
  getOrderStatusBadgeClasses,
  getPaymentStatusBadgeClasses,
  getNextOrderStage,
  normalizeOrderDto,
  normalizeOrderStatus
} from '../utils/orderHelpers';
import {
  Layers,
  Search,
  RefreshCw,
  X,
  ChefHat,
  Eye,
  ChevronLeft,
  ChevronRight,
  Clock,
  AlertCircle
} from 'lucide-react';

export const ManageOrders = ({ embedded = false }) => {
  const { updateOrderStatus, expireUnpaidOrders } = useOrders();

  const [orders, setOrders] = useState([]);
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(1);
  const [totalElements, setTotalElements] = useState(0);

  const [searchQuery, setSearchQuery] = useState('');
  const [statusFilter, setStatusFilter] = useState('');
  const [paymentStatusFilter, setPaymentStatusFilter] = useState('');
  const [startDate, setStartDate] = useState('');
  const [endDate, setEndDate] = useState('');

  const [loading, setLoading] = useState(true);
  const [updatingId, setUpdatingId] = useState(null);
  const [sweeping, setSweeping] = useState(false);
  const [selectedOrder, setSelectedOrder] = useState(null);
  const [statusBanner, setStatusBanner] = useState('');
  const [errorMsg, setErrorMsg] = useState('');

  const loadOrders = useCallback(async () => {
    setLoading(true);
    setErrorMsg('');
    try {
      const pageData = await adminAPI.getOrders({
        status: statusFilter || undefined,
        paymentStatus: paymentStatusFilter || undefined,
        startDate: startDate || undefined,
        endDate: endDate || undefined,
        search: searchQuery.trim() || undefined,
        page,
        size: 15,
        sortBy: 'orderDate',
        direction: 'desc'
      });
      const content = Array.isArray(pageData?.content) ? pageData.content.map(normalizeOrderDto) : [];
      setOrders(content);
      setTotalPages(Math.max(1, Number(pageData?.totalPages ?? 1)));
      setTotalElements(Number(pageData?.totalElements ?? content.length));
    } catch (err) {
      setErrorMsg(err?.message || 'Unable to load orders ledger.');
    } finally {
      setLoading(false);
    }
  }, [statusFilter, paymentStatusFilter, startDate, endDate, searchQuery, page]);

  useEffect(() => {
    loadOrders();
  }, [loadOrders]);

  const handleStatusChange = async (orderId, targetStatus, reason = '') => {
    setUpdatingId(orderId);
    setErrorMsg('');
    try {
      const updated = await updateOrderStatus(orderId, targetStatus, `Updated by Admin`, reason);
      setOrders((prev) => prev.map((o) => (Number(o.id) === Number(orderId) ? updated : o)));
      if (selectedOrder && Number(selectedOrder.id) === Number(orderId)) {
        setSelectedOrder(updated);
      }
      setStatusBanner(`Order updated to ${formatOrderStatusLabel(targetStatus)}.`);
      setTimeout(() => setStatusBanner(''), 2500);
    } catch (err) {
      setErrorMsg(err?.message || 'Unable to update order status.');
    } finally {
      setUpdatingId(null);
    }
  };

  const handleExpireSweep = async () => {
    if (sweeping) return;
    setSweeping(true);
    setErrorMsg('');
    try {
      const res = await expireUnpaidOrders();
      await loadOrders();
      setStatusBanner(`Expired orders sweep complete: ${res?.expiredCount ?? 0} unpaid order(s) expired & stock restored.`);
      setTimeout(() => setStatusBanner(''), 3500);
    } catch (err) {
      setErrorMsg(err?.message || 'Unable to sweep expired orders.');
    } finally {
      setSweeping(false);
    }
  };

  const handleInspectOrder = async (orderId) => {
    try {
      const dto = await adminAPI.getOrderById(orderId);
      setSelectedOrder(normalizeOrderDto(dto));
    } catch (err) {
      setErrorMsg(err?.message || 'Unable to load order details.');
    }
  };

  const content = (
    <div className="space-y-6">
        {!embedded && (
          <div className="flex items-center gap-2 text-xs font-semibold text-slate-400 dark:text-[#94A3B8]">
            <Link to="/admin/dashboard" className="hover:text-blue-600 dark:hover:text-blue-400">Admin</Link>
            <span>/</span>
            <span className="text-slate-800 dark:text-[#F8FAFC]">Orders Ledger</span>
          </div>
        )}

        {/* Header */}
        <div className="flex flex-col sm:flex-row sm:items-center justify-between pb-4 border-b border-slate-200 dark:border-[#334155] gap-3">
          <div>
            <h2 className="text-lg sm:text-xl font-black text-slate-900 dark:text-[#F8FAFC] tracking-tight flex items-center gap-2">
              <Layers className="w-5 h-5 text-purple-600 dark:text-purple-400" />
              <span>All Orders ({totalElements})</span>
            </h2>
            <p className="text-xs text-slate-500 dark:text-[#94A3B8] mt-0.5">
              Filter by order status, payment status, date range, or student/faculty ID and advance preparation workflows.
            </p>
          </div>

          <div className="flex flex-wrap items-center gap-2">
            <button
              type="button"
              onClick={handleExpireSweep}
              disabled={sweeping}
              className="px-3.5 py-2 bg-amber-50 dark:bg-amber-950/40 hover:bg-amber-100 text-amber-800 dark:text-amber-300 font-bold text-xs rounded-xl border border-amber-200 dark:border-amber-800 inline-flex items-center gap-1.5"
            >
              <Clock className="w-3.5 h-3.5" />
              <span>{sweeping ? 'Sweeping...' : 'Expire Unpaid'}</span>
            </button>
            {!embedded && (
              <Link
                to="/admin/orders?tab=chef"
                className="px-4 py-2 bg-blue-50 dark:bg-[#1E293B] hover:bg-blue-100 text-blue-700 dark:text-blue-300 font-bold text-xs rounded-xl border border-blue-200 dark:border-[#334155] flex items-center gap-1.5 transition"
              >
                <ChefHat className="w-4 h-4" />
                <span>Chef Prep Desk →</span>
              </Link>
            )}
          </div>
        </div>

        {statusBanner && (
          <div className="p-3 rounded-xl bg-emerald-50 dark:bg-emerald-950/50 border border-emerald-200 dark:border-emerald-800 text-emerald-800 dark:text-emerald-300 text-xs font-bold">
            {statusBanner}
          </div>
        )}

        {errorMsg && (
          <div className="p-3 rounded-xl bg-rose-50 dark:bg-rose-950/50 border border-rose-200 dark:border-rose-800 text-rose-800 dark:text-rose-300 text-xs font-bold flex items-center gap-2">
            <AlertCircle className="w-4 h-4 shrink-0" />
            <span>{errorMsg}</span>
          </div>
        )}

        {/* Filter Bar */}
        <div className="bg-white dark:bg-[#172033] rounded-3xl p-4 sm:p-5 border border-slate-200 dark:border-[#334155] shadow-soft grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-5 gap-3 text-xs">
          <div className="relative">
            <Search className="w-4 h-4 absolute left-3 top-1/2 -translate-y-1/2 text-slate-400" />
            <input
              type="text"
              value={searchQuery}
              onChange={(e) => {
                setPage(0);
                setSearchQuery(e.target.value);
              }}
              placeholder="Order #, Token, Reg ID, Name..."
              className="w-full pl-9 pr-3 py-2 bg-slate-50 dark:bg-[#1E293B] border border-slate-200 dark:border-[#334155] rounded-xl"
            />
          </div>

          <select
            value={statusFilter}
            onChange={(e) => {
              setPage(0);
              setStatusFilter(e.target.value);
            }}
            className="px-3 py-2 bg-slate-50 dark:bg-[#1E293B] border border-slate-200 dark:border-[#334155] rounded-xl font-semibold"
          >
            <option value="">All Order Statuses</option>
            <option value="PENDING_PAYMENT">PENDING PAYMENT</option>
            <option value="CONFIRMED">CONFIRMED</option>
            <option value="PREPARING">PREPARING</option>
            <option value="READY_FOR_PICKUP">READY FOR PICKUP</option>
            <option value="COMPLETED">COMPLETED</option>
            <option value="CANCELLED">CANCELLED</option>
            <option value="PAYMENT_FAILED">PAYMENT FAILED</option>
            <option value="EXPIRED">EXPIRED</option>
          </select>

          <select
            value={paymentStatusFilter}
            onChange={(e) => {
              setPage(0);
              setPaymentStatusFilter(e.target.value);
            }}
            className="px-3 py-2 bg-slate-50 dark:bg-[#1E293B] border border-slate-200 dark:border-[#334155] rounded-xl font-semibold"
          >
            <option value="">All Payment Statuses</option>
            <option value="SUCCESS">SUCCESS</option>
            <option value="PENDING">PENDING</option>
            <option value="FAILED">FAILED</option>
            <option value="REFUNDED">REFUNDED</option>
          </select>

          <input
            type="date"
            value={startDate}
            onChange={(e) => {
              setPage(0);
              setStartDate(e.target.value);
            }}
            className="px-3 py-2 bg-slate-50 dark:bg-[#1E293B] border border-slate-200 dark:border-[#334155] rounded-xl"
            title="Start Date"
          />

          <input
            type="date"
            value={endDate}
            onChange={(e) => {
              setPage(0);
              setEndDate(e.target.value);
            }}
            className="px-3 py-2 bg-slate-50 dark:bg-[#1E293B] border border-slate-200 dark:border-[#334155] rounded-xl"
            title="End Date"
          />
        </div>

        {/* Orders Table */}
        <div className="bg-white dark:bg-[#172033] rounded-3xl border border-slate-200 dark:border-[#334155] shadow-soft overflow-hidden">
          <div className="overflow-x-auto">
            <table className="w-full text-left border-collapse text-xs">
              <thead>
                <tr className="border-b border-slate-200 dark:border-[#334155] bg-slate-50 dark:bg-[#1E293B] text-[11px] font-bold text-slate-500 uppercase">
                  <th className="py-3.5 px-4">Order &amp; Token</th>
                  <th className="py-3.5 px-4">College Member</th>
                  <th className="py-3.5 px-4">Items</th>
                  <th className="py-3.5 px-4">Total</th>
                  <th className="py-3.5 px-4">Payment</th>
                  <th className="py-3.5 px-4">Order Status</th>
                  <th className="py-3.5 px-4 text-right">Actions</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100 dark:divide-[#334155]">
                {loading && orders.length === 0 ? (
                  <tr><td colSpan={7} className="py-10 text-center text-slate-400">Loading orders...</td></tr>
                ) : orders.length === 0 ? (
                  <tr><td colSpan={7} className="py-10 text-center text-slate-400">No orders matched your filters.</td></tr>
                ) : (
                  orders.map((ord) => {
                    const normStatus = normalizeOrderStatus(ord.orderStatus || ord.status);
                    const nextStage = getNextOrderStage(normStatus);
                    const canCancel = normStatus === 'PENDING_PAYMENT' || normStatus === 'CONFIRMED' || normStatus === 'PREPARING';
                    return (
                      <tr key={ord.id} className="hover:bg-slate-50/50 dark:hover:bg-[#1E293B]/50">
                        <td className="py-3.5 px-4">
                          <span className="font-mono font-bold text-slate-900 dark:text-[#F8FAFC] block">
                            {ord.orderNumber}
                          </span>
                          <span className="text-[10px] font-mono text-blue-600 dark:text-blue-400 font-bold">
                            {ord.tokenNumber} • {ord.date}
                          </span>
                        </td>
                        <td className="py-3.5 px-4">
                          <span className="font-bold text-slate-900 dark:text-[#F8FAFC] block">{ord.userName}</span>
                          <span className="text-[10px] font-mono text-slate-500">
                            {ord.userRegistrationId} ({ord.userRole})
                          </span>
                        </td>
                        <td className="py-3.5 px-4 max-w-[200px]">
                          <span className="truncate block">
                            {ord.items?.map((i) => `${i.name} ×${i.quantity}`).join(', ')}
                          </span>
                        </td>
                        <td className="py-3.5 px-4 font-black">
                          ₹{Number(ord.totalAmount).toFixed(2)}
                        </td>
                        <td className="py-3.5 px-4">
                          <span className={`px-2 py-0.5 rounded-full text-[10px] font-black border ${getPaymentStatusBadgeClasses(ord.paymentStatus)}`}>
                            {ord.paymentStatus}
                          </span>
                        </td>
                        <td className="py-3.5 px-4">
                          <span className={`px-2.5 py-0.5 rounded-full text-[10px] font-black border ${getOrderStatusBadgeClasses(normStatus)}`}>
                            {formatOrderStatusLabel(normStatus)}
                          </span>
                        </td>
                        <td className="py-3.5 px-4 text-right">
                          <div className="inline-flex items-center gap-1.5">
                            <button
                              type="button"
                              onClick={() => handleInspectOrder(ord.id)}
                              className="p-1.5 rounded-xl bg-slate-100 dark:bg-[#1E293B] hover:bg-slate-200 dark:hover:bg-[#334155]"
                              title="Inspect Order Details"
                            >
                              <Eye className="w-3.5 h-3.5" />
                            </button>

                            {nextStage && (
                              <button
                                type="button"
                                disabled={updatingId === ord.id}
                                onClick={() => handleStatusChange(ord.id, nextStage)}
                                className="px-2.5 py-1.5 rounded-xl bg-teal-50 dark:bg-teal-950/50 text-teal-800 dark:text-teal-300 border border-teal-300 dark:border-teal-800 font-bold text-[10px] inline-flex items-center gap-1 disabled:opacity-50"
                              >
                                <RefreshCw className={`w-3 h-3 ${updatingId === ord.id ? 'animate-spin' : ''}`} />
                                <span>→ {formatOrderStatusLabel(nextStage)}</span>
                              </button>
                            )}

                            {canCancel && (
                              <button
                                type="button"
                                disabled={updatingId === ord.id}
                                onClick={() => {
                                  if (window.confirm(`Cancel order ${ord.orderNumber}?`)) {
                                    handleStatusChange(ord.id, 'CANCELLED', 'Cancelled by Admin');
                                  }
                                }}
                                className="px-2 py-1.5 rounded-xl text-rose-600 dark:text-rose-400 border border-rose-200 dark:border-rose-800 hover:bg-rose-50 dark:hover:bg-rose-950/40 font-bold text-[10px]"
                              >
                                Cancel
                              </button>
                            )}
                          </div>
                        </td>
                      </tr>
                    );
                  })
                )}
              </tbody>
            </table>
          </div>

          <div className="px-5 py-3 border-t border-slate-100 dark:border-[#334155] flex items-center justify-between text-xs">
            <span className="text-slate-500">Page <strong>{page + 1}</strong> of <strong>{totalPages}</strong></span>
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

      {/* ORDER INSPECTION MODAL */}
      {selectedOrder && (
        <div className="fixed inset-0 z-50 bg-slate-950/70 backdrop-blur-xs flex items-center justify-center p-4">
          <div className="bg-white dark:bg-[#172033] rounded-3xl max-w-lg w-full p-6 border border-slate-200 dark:border-[#334155] shadow-2xl space-y-4 max-h-[85vh] overflow-y-auto text-xs">
            <div className="flex items-center justify-between pb-3 border-b border-slate-100 dark:border-[#334155]">
              <div>
                <h3 className="font-black text-base text-slate-900 dark:text-[#F8FAFC]">{selectedOrder.orderNumber}</h3>
                <span className="font-mono text-[11px] text-blue-600">Token {selectedOrder.tokenNumber}</span>
              </div>
              <button
                type="button"
                onClick={() => setSelectedOrder(null)}
                className="p-2 rounded-xl hover:bg-slate-100 dark:hover:bg-[#1E293B]"
              >
                <X className="w-4 h-4" />
              </button>
            </div>

            <div className="grid grid-cols-2 gap-3 p-3.5 rounded-2xl bg-slate-50 dark:bg-[#1E293B]">
              <div>
                <span className="text-[10px] text-slate-400 uppercase block font-bold">Customer</span>
                <span className="font-bold block">{selectedOrder.userName}</span>
                <span className="font-mono text-[10px]">{selectedOrder.userRegistrationId} ({selectedOrder.userRole})</span>
              </div>
              <div>
                <span className="text-[10px] text-slate-400 uppercase block font-bold">Status</span>
                <span className={`inline-block mt-0.5 px-2 py-0.5 rounded-full text-[10px] font-black border ${getOrderStatusBadgeClasses(selectedOrder.orderStatus)}`}>
                  {formatOrderStatusLabel(selectedOrder.orderStatus)}
                </span>
                <span className="block text-[10px] mt-1">Payment: <strong>{selectedOrder.paymentStatus}</strong></span>
              </div>
            </div>

            {selectedOrder.specialInstructions && (
              <div className="p-3 rounded-xl bg-amber-50 dark:bg-amber-950/30 border border-amber-200 dark:border-amber-800">
                <strong>Kitchen Note:</strong> {selectedOrder.specialInstructions}
              </div>
            )}

            <div className="divide-y divide-slate-100 dark:divide-[#334155]">
              {selectedOrder.items?.map((it, idx) => (
                <div key={idx} className="py-2 flex justify-between">
                  <span>{it.name} × {it.quantity}</span>
                  <span className="font-bold">₹{Number(it.itemSubtotal || it.price * it.quantity).toFixed(2)}</span>
                </div>
              ))}
            </div>

            <div className="pt-2 border-t border-slate-200 dark:border-[#334155] flex justify-between font-black text-sm">
              <span>Grand Total</span>
              <span>₹{Number(selectedOrder.totalAmount).toFixed(2)}</span>
            </div>
          </div>
        </div>
      )}
    </div>
  );

  if (embedded) {
    return content;
  }

  return (
    <div className="min-h-screen flex flex-col bg-[var(--bg-page)] text-[var(--text-primary)] transition-colors">
      <Navbar />
      <main className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8 py-8 sm:py-10 flex-1 w-full pb-24">
        {content}
      </main>
      <Footer />
    </div>
  );
};

export default ManageOrders;
