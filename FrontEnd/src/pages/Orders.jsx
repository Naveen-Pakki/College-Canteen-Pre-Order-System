import React, { useState, useEffect, useCallback } from 'react';
import { Link } from 'react-router-dom';
import { Navbar } from '../components/common/Navbar';
import { Footer } from '../components/common/Footer';
import { useOrders } from '../context/OrderContext';
import { ordersAPI } from '../services/api';
import {
  CUSTOMER_PROGRESS_FLOW,
  TERMINAL_ORDER_STATUSES,
  formatOrderStatusLabel,
  getOrderStatusBadgeClasses,
  getPaymentStatusBadgeClasses,
  normalizeOrderStatus
} from '../utils/orderHelpers';
import {
  QrCode,
  CheckCircle2,
  Clock,
  UtensilsCrossed,
  ChefHat,
  Search,
  PackageCheck,
  RefreshCw,
  X,
  AlertCircle,
  Ban
} from 'lucide-react';

export const Orders = () => {
  const { orders, isOrdersLoading, ordersError, refreshOrders } = useOrders();
  const [searchQuery, setSearchQuery] = useState('');
  const [statusFilter, setStatusFilter] = useState('ALL');
  const [trackingOrderId, setTrackingOrderId] = useState(null);
  const [trackingDetails, setTrackingDetails] = useState(null);
  const [trackingLoading, setTrackingLoading] = useState(false);
  const [trackingError, setTrackingError] = useState('');
  const [actionError, setActionError] = useState('');
  const [cancellingId, setCancellingId] = useState(null);

  const hasActiveOrders = orders.some(
    (o) => !TERMINAL_ORDER_STATUSES.has(normalizeOrderStatus(o.orderStatus || o.status))
  );

  // Automatic background order refresh every 15s while non-terminal orders exist
  useEffect(() => {
    if (!hasActiveOrders) return undefined;
    const intervalId = setInterval(() => {
      refreshOrders();
    }, 15000);
    return () => clearInterval(intervalId);
  }, [hasActiveOrders, refreshOrders]);

  const fetchTrackingDetails = useCallback(async (orderId, showSpinner = false) => {
    if (!orderId) return;
    if (showSpinner) setTrackingLoading(true);
    setTrackingError('');
    try {
      const dto = await ordersAPI.getOrderTracking(orderId);
      setTrackingDetails(dto);
    } catch (err) {
      setTrackingError(err?.message || 'Unable to load live tracking details.');
    } finally {
      if (showSpinner) setTrackingLoading(false);
    }
  }, []);

  // Poll live tracking endpoint using backend-recommended interval; stop on terminal state
  useEffect(() => {
    if (!trackingOrderId) return undefined;
    fetchTrackingDetails(trackingOrderId, true);
    return undefined;
  }, [trackingOrderId, fetchTrackingDetails]);

  useEffect(() => {
    if (!trackingOrderId || !trackingDetails) return undefined;
    const pollSeconds = Number(trackingDetails.recommendedPollingIntervalSeconds ?? 0);
    if (pollSeconds <= 0) {
      return undefined; // Terminal state reached: stop polling
    }

    const timer = setInterval(() => {
      fetchTrackingDetails(trackingOrderId, false);
      refreshOrders();
    }, Math.max(5, pollSeconds) * 1000);

    return () => clearInterval(timer);
  }, [trackingOrderId, trackingDetails, fetchTrackingDetails, refreshOrders]);

  const handleCancelOrder = async (order) => {
    if (!order || cancellingId) return;
    if (!window.confirm(`Cancel order ${order.orderNumber}? Reserved stock will be released.`)) {
      return;
    }
    setCancellingId(order.id);
    setActionError('');
    try {
      await ordersAPI.cancelOrder(order.id, 'Cancelled by customer');
      await refreshOrders();
      if (trackingOrderId === order.id) {
        await fetchTrackingDetails(order.id, false);
      }
    } catch (err) {
      setActionError(err?.message || 'Unable to cancel this order.');
    } finally {
      setCancellingId(null);
    }
  };

  const filteredOrders = orders.filter((ord) => {
    const normStatus = normalizeOrderStatus(ord.orderStatus || ord.status);
    if (statusFilter !== 'ALL' && normStatus !== statusFilter) return false;
    if (searchQuery.trim()) {
      const q = searchQuery.toLowerCase();
      const matchNum = (ord.orderNumber || '').toLowerCase().includes(q);
      const matchToken = (ord.tokenNumber || '').toLowerCase().includes(q);
      const matchItems = ord.items?.some((it) => (it.name || '').toLowerCase().includes(q));
      if (!matchNum && !matchToken && !matchItems) return false;
    }
    return true;
  });

  const getStageIcon = (stage) => {
    switch (stage) {
      case 'CONFIRMED':
        return CheckCircle2;
      case 'PREPARING':
        return ChefHat;
      case 'READY_FOR_PICKUP':
        return PackageCheck;
      case 'COMPLETED':
        return UtensilsCrossed;
      default:
        return Clock;
    }
  };

  const filterChips = [
    { key: 'ALL', label: 'All Orders' },
    { key: 'CONFIRMED', label: 'Confirmed' },
    { key: 'PREPARING', label: 'Preparing' },
    { key: 'READY_FOR_PICKUP', label: 'Ready for Pickup' },
    { key: 'COMPLETED', label: 'Completed' },
    { key: 'PENDING_PAYMENT', label: 'Pending Payment' },
    { key: 'CANCELLED', label: 'Cancelled' }
  ];

  return (
    <div className="min-h-screen flex flex-col bg-[var(--bg-page)] text-[var(--text-primary)] transition-colors">
      <Navbar />

      <main className="max-w-5xl mx-auto px-4 sm:px-6 lg:px-8 py-8 sm:py-10 flex-1 w-full space-y-6">

        {/* Page Header */}
        <div className="flex flex-col sm:flex-row sm:items-center justify-between pb-4 border-b border-slate-200/80 dark:border-[#334155] gap-3">
          <div>
            <h1 className="text-2xl sm:text-3xl font-black text-slate-900 dark:text-[#F8FAFC] tracking-tight">
              My Orders &amp; Live Tracking
            </h1>
            <p className="text-xs text-slate-500 dark:text-[#94A3B8] mt-0.5">
              Live status updates from Pragati University canteen kitchen. Only Canteen Admin advances order stages.
            </p>
          </div>

          <div className="flex items-center gap-2">
            <button
              type="button"
              onClick={() => refreshOrders()}
              disabled={isOrdersLoading}
              className="px-3.5 py-2.5 bg-slate-100 dark:bg-[#1E293B] hover:bg-slate-200 dark:hover:bg-[#334155] text-slate-700 dark:text-[#CBD5E1] font-bold text-xs rounded-xl inline-flex items-center gap-1.5 transition"
            >
              <RefreshCw className={`w-3.5 h-3.5 ${isOrdersLoading ? 'animate-spin' : ''}`} />
              <span>Refresh</span>
            </button>
            <Link
              to="/menu"
              className="px-4 py-2.5 bg-blue-600 hover:bg-blue-700 text-white font-bold text-xs rounded-xl shadow-md transition"
            >
              + New Food Order
            </Link>
          </div>
        </div>

        {(ordersError || actionError) && (
          <div className="p-3.5 rounded-2xl bg-rose-50 dark:bg-rose-950/50 border border-rose-200 dark:border-rose-800 text-rose-800 dark:text-rose-300 text-xs font-bold flex items-center gap-2">
            <AlertCircle className="w-4 h-4 shrink-0" />
            <span>{actionError || ordersError}</span>
          </div>
        )}

        {/* Search & Status Filter */}
        <div className="space-y-3">
          <div className="relative max-w-md">
            <Search className="w-4 h-4 absolute left-3.5 top-1/2 -translate-y-1/2 text-slate-400 dark:text-[#94A3B8]" />
            <input
              type="text"
              value={searchQuery}
              onChange={(e) => setSearchQuery(e.target.value)}
              placeholder="Search by Order Number, Token, or Food item..."
              className="w-full pl-10 pr-4 py-2.5 text-xs bg-white dark:bg-[#172033] border border-slate-200 dark:border-[#334155] text-slate-900 dark:text-[#F8FAFC] rounded-2xl focus:outline-none focus:ring-2 focus:ring-blue-500/20"
            />
          </div>

          <div className="flex items-center gap-2 overflow-x-auto pb-1">
            {filterChips.map((chip) => (
              <button
                key={chip.key}
                type="button"
                onClick={() => setStatusFilter(chip.key)}
                className={`px-3 py-1.5 rounded-xl text-xs font-bold whitespace-nowrap border transition ${
                  statusFilter === chip.key
                    ? 'bg-blue-600 text-white border-blue-600'
                    : 'bg-white dark:bg-[#172033] text-slate-600 dark:text-[#CBD5E1] border-slate-200 dark:border-[#334155]'
                }`}
              >
                {chip.label}
              </button>
            ))}
          </div>
        </div>

        {/* Orders List */}
        {isOrdersLoading && orders.length === 0 ? (
          <div className="space-y-4">
            {[1, 2].map((idx) => (
              <div key={idx} className="h-44 rounded-3xl bg-white dark:bg-[#172033] border border-slate-200 dark:border-[#334155] animate-pulse" />
            ))}
          </div>
        ) : filteredOrders.length === 0 ? (
          <div className="bg-white dark:bg-[#172033] rounded-3xl p-12 text-center border border-slate-200 dark:border-[#334155] shadow-soft max-w-md mx-auto space-y-3">
            <Clock className="w-10 h-10 text-slate-400 mx-auto" />
            <h3 className="font-extrabold text-slate-900 dark:text-[#F8FAFC] text-base">No matching orders found</h3>
            <p className="text-xs text-slate-500 dark:text-[#94A3B8]">
              {orders.length === 0
                ? 'You have not placed any food orders yet.'
                : 'No orders match the selected search or status filter.'}
            </p>
            <Link
              to="/menu"
              className="inline-block px-5 py-2.5 bg-blue-600 text-white rounded-xl text-xs font-bold shadow-md shadow-blue-500/20"
            >
              Explore Canteen Menu
            </Link>
          </div>
        ) : (
          <div className="space-y-6">
            {filteredOrders.map((ord) => {
              const normStatus = normalizeOrderStatus(ord.orderStatus || ord.status);
              const currentIdx = CUSTOMER_PROGRESS_FLOW.indexOf(normStatus);
              const isCustomerProgressState = currentIdx !== -1;
              const isReady = normStatus === 'READY_FOR_PICKUP';
              const isTerminalIssue =
                normStatus === 'CANCELLED' ||
                normStatus === 'PAYMENT_FAILED' ||
                normStatus === 'EXPIRED';
              const isCancellable =
                normStatus === 'PENDING_PAYMENT' || normStatus === 'CONFIRMED';

              return (
                <div
                  key={ord.id}
                  className={`bg-white dark:bg-[#172033] rounded-3xl border shadow-soft overflow-hidden transition-all ${
                    isReady
                      ? 'border-emerald-300 dark:border-emerald-700 ring-2 ring-emerald-500/10'
                      : isTerminalIssue
                      ? 'border-rose-200/80 dark:border-rose-900/60'
                      : 'border-slate-200/90 dark:border-[#334155]'
                  }`}
                >
                  {/* Top Bar: Order Number, Token, Date, Status */}
                  <div className="bg-slate-50/80 dark:bg-[#1E293B] p-4 sm:p-5 border-b border-slate-100 dark:border-[#334155] flex flex-wrap items-center justify-between gap-3">
                    <div className="flex items-center gap-3">
                      <span className="px-3 py-1 bg-slate-900 dark:bg-[#0B1120] text-white rounded-xl font-black text-xs font-mono">
                        Token: {ord.tokenNumber}
                      </span>
                      <div>
                        <span className="text-xs font-mono font-bold text-slate-800 dark:text-[#F8FAFC] block">
                          {ord.orderNumber}
                        </span>
                        <span className="text-[11px] text-slate-400 dark:text-[#94A3B8] font-medium">
                          {ord.date}
                        </span>
                      </div>
                    </div>

                    <div className="flex flex-wrap items-center gap-2">
                      <span className={`px-2.5 py-0.5 rounded-full text-[10px] font-black uppercase border ${getPaymentStatusBadgeClasses(ord.paymentStatus)}`}>
                        Payment: {ord.paymentStatus}
                      </span>
                      <span className={`px-3 py-1 rounded-full text-xs font-black uppercase border ${getOrderStatusBadgeClasses(normStatus)}`}>
                        {formatOrderStatusLabel(normStatus)}
                      </span>
                    </div>
                  </div>

                  {/* Body Content */}
                  <div className="p-5 sm:p-6 space-y-6">

                    {/* Standard 4-stage Customer Progress Stepper OR Non-happy-path Banner */}
                    {isCustomerProgressState ? (
                      <div className="relative pt-1">
                        <div className="hidden sm:block absolute top-5 left-8 right-8 h-1 bg-slate-200 dark:bg-[#334155] rounded-full z-0">
                          <div
                            className="h-full bg-blue-600 rounded-full transition-all duration-500"
                            style={{
                              width: `${(currentIdx / (CUSTOMER_PROGRESS_FLOW.length - 1)) * 100}%`
                            }}
                          />
                        </div>

                        <div className="grid grid-cols-2 sm:grid-cols-4 gap-4 relative z-10 text-center">
                          {CUSTOMER_PROGRESS_FLOW.map((stage, idx) => {
                            const IconComp = getStageIcon(stage);
                            const isCompleted = idx <= currentIdx;
                            const isCurrent = idx === currentIdx;

                            return (
                              <div key={stage} className="flex flex-col items-center gap-1.5">
                                <div className={`w-10 h-10 rounded-full flex items-center justify-center transition-all border-2 ${
                                  isCompleted
                                    ? isCurrent
                                      ? 'bg-blue-600 text-white border-blue-600 shadow-lg shadow-blue-500/30 ring-4 ring-blue-100 dark:ring-blue-900/50 scale-105'
                                      : 'bg-teal-600 text-white border-teal-600'
                                    : 'bg-white dark:bg-[#1E293B] text-slate-400 dark:text-[#64748B] border-slate-200 dark:border-[#334155]'
                                }`}>
                                  <IconComp className="w-4 h-4" />
                                </div>
                                <span className={`text-[11px] font-bold tracking-tight ${
                                  isCurrent
                                    ? 'text-blue-700 dark:text-blue-400 font-black'
                                    : isCompleted
                                    ? 'text-slate-800 dark:text-[#F8FAFC]'
                                    : 'text-slate-400 dark:text-[#64748B]'
                                }`}>
                                  {formatOrderStatusLabel(stage)}
                                </span>
                              </div>
                            );
                          })}
                        </div>
                      </div>
                    ) : normStatus === 'PENDING_PAYMENT' ? (
                      <div className="p-3.5 rounded-2xl bg-amber-50 dark:bg-amber-950/40 border border-amber-200 dark:border-amber-800 text-xs text-amber-900 dark:text-amber-200 flex items-center gap-2.5">
                        <Clock className="w-4 h-4 text-amber-600 dark:text-amber-400 shrink-0" />
                        <span>
                          Awaiting Razorpay payment capture confirmation before the kitchen begins preparation.
                        </span>
                      </div>
                    ) : (
                      <div className="p-3.5 rounded-2xl bg-rose-50 dark:bg-rose-950/40 border border-rose-200 dark:border-rose-800 text-xs text-rose-900 dark:text-rose-200 flex items-center gap-2.5">
                        <Ban className="w-4 h-4 text-rose-600 dark:text-rose-400 shrink-0" />
                        <span>
                          Order status is <strong>{formatOrderStatusLabel(normStatus)}</strong>.
                          {ord.cancellationReason ? ` Reason: ${ord.cancellationReason}` : ''}
                        </span>
                      </div>
                    )}

                    {/* Ready For Pickup Alert */}
                    {isReady && (
                      <div className="p-4 rounded-2xl bg-emerald-50 dark:bg-emerald-950/40 border border-emerald-200 dark:border-emerald-800 flex items-center justify-between gap-4">
                        <div className="flex items-center gap-3">
                          <CheckCircle2 className="w-6 h-6 text-emerald-600 dark:text-emerald-400 shrink-0" />
                          <div>
                            <h4 className="font-black text-emerald-950 dark:text-emerald-200 text-xs sm:text-sm">
                              Your food is READY FOR PICKUP!
                            </h4>
                            <p className="text-[11px] text-emerald-800 dark:text-emerald-300">
                              Collect your meal anytime at the Pragati University canteen counter. Present Token{' '}
                              <span className="font-mono font-bold">{ord.tokenNumber}</span>.
                            </p>
                          </div>
                        </div>
                      </div>
                    )}

                    {/* Food Items Summary & Total */}
                    <div className="grid grid-cols-1 md:grid-cols-12 gap-4 items-center pt-3 border-t border-slate-100 dark:border-[#334155]">
                      <div className="md:col-span-6 space-y-1.5 text-xs">
                        <span className="text-[10px] font-bold text-slate-400 dark:text-[#94A3B8] uppercase tracking-wider block">
                          Items Reserved
                        </span>
                        <div className="flex flex-wrap gap-2">
                          {ord.items?.map((it, idx) => (
                            <span
                              key={it.id || idx}
                              className="px-2.5 py-1 bg-slate-100 dark:bg-[#1E293B] border border-slate-200 dark:border-[#334155] rounded-lg font-bold text-slate-800 dark:text-[#F8FAFC]"
                            >
                              {it.name} <span className="text-blue-600 dark:text-blue-400">×{it.quantity}</span>
                            </span>
                          ))}
                        </div>
                      </div>

                      <div className="md:col-span-6 flex flex-wrap items-center justify-between md:justify-end gap-3">
                        <div className="text-left md:text-right mr-1">
                          <span className="text-[10px] font-bold text-slate-400 dark:text-[#94A3B8] block uppercase">Total</span>
                          <span className="font-black text-slate-900 dark:text-[#F8FAFC] text-lg">
                            ₹{Number(ord.totalAmount).toFixed(2)}
                          </span>
                        </div>

                        <button
                          type="button"
                          onClick={() => setTrackingOrderId(ord.id)}
                          className="px-3.5 py-2.5 rounded-xl bg-slate-100 dark:bg-[#1E293B] hover:bg-slate-200 dark:hover:bg-[#334155] text-slate-800 dark:text-[#F8FAFC] font-extrabold text-xs inline-flex items-center gap-1.5 transition"
                        >
                          <Clock className="w-3.5 h-3.5" />
                          <span>Live Timeline</span>
                        </button>

                        <Link
                          to={`/ticket?id=${ord.id}`}
                          className="px-4 py-2.5 rounded-xl bg-blue-600 hover:bg-blue-700 text-white font-extrabold text-xs shadow-md shadow-blue-500/20 flex items-center gap-1.5 transition"
                        >
                          <QrCode className="w-4 h-4" />
                          <span>Ticket</span>
                        </Link>

                        {isCancellable && (
                          <button
                            type="button"
                            disabled={cancellingId === ord.id}
                            onClick={() => handleCancelOrder(ord)}
                            className="px-3 py-2.5 rounded-xl border border-rose-300 dark:border-rose-800 text-rose-600 dark:text-rose-400 hover:bg-rose-50 dark:hover:bg-rose-950/40 font-bold text-xs transition disabled:opacity-50"
                          >
                            {cancellingId === ord.id ? 'Cancelling...' : 'Cancel'}
                          </button>
                        )}
                      </div>
                    </div>

                  </div>

                </div>
              );
            })}
          </div>
        )}

      </main>

      {/* Live Order Tracking & Status Timeline Modal */}
      {trackingOrderId && (
        <div className="fixed inset-0 z-50 bg-slate-950/70 backdrop-blur-xs flex items-center justify-center p-4">
          <div className="bg-white dark:bg-[#172033] rounded-3xl max-w-lg w-full p-6 border border-slate-200 dark:border-[#334155] shadow-2xl space-y-5 max-h-[85vh] overflow-y-auto">
            <div className="flex items-center justify-between pb-3 border-b border-slate-100 dark:border-[#334155]">
              <div>
                <h3 className="font-black text-lg text-slate-900 dark:text-[#F8FAFC]">
                  Order Status Timeline
                </h3>
                {trackingDetails && (
                  <p className="text-xs font-mono text-blue-600 dark:text-blue-400">
                    {trackingDetails.orderNumber} • Token {trackingDetails.tokenNumber}
                  </p>
                )}
              </div>
              <button
                type="button"
                onClick={() => {
                  setTrackingOrderId(null);
                  setTrackingDetails(null);
                }}
                className="p-2 rounded-xl hover:bg-slate-100 dark:hover:bg-[#1E293B] text-slate-500"
              >
                <X className="w-5 h-5" />
              </button>
            </div>

            {trackingLoading ? (
              <div className="py-10 text-center text-xs text-slate-500">
                Loading chronological status timeline...
              </div>
            ) : trackingError ? (
              <div className="p-3 rounded-xl bg-rose-50 dark:bg-rose-950/50 text-rose-700 dark:text-rose-300 text-xs font-bold">
                {trackingError}
              </div>
            ) : trackingDetails ? (
              <div className="space-y-4">
                <div className="p-3.5 rounded-2xl bg-slate-50 dark:bg-[#1E293B] border border-slate-200 dark:border-[#334155] text-xs space-y-1">
                  <div className="flex items-center justify-between">
                    <span className="font-bold text-slate-700 dark:text-[#CBD5E1]">Current Status</span>
                    <span className={`px-2.5 py-0.5 rounded-full text-[10px] font-black uppercase border ${getOrderStatusBadgeClasses(trackingDetails.orderStatus)}`}>
                      {formatOrderStatusLabel(trackingDetails.orderStatus)}
                    </span>
                  </div>
                  <p className="text-slate-600 dark:text-[#94A3B8] text-[11px]">
                    {trackingDetails.currentStageDescription}
                  </p>
                  <p className="text-[10px] text-slate-400 dark:text-[#64748B]">
                    {trackingDetails.recommendedPollingIntervalSeconds > 0
                      ? `Live auto-refresh active (every ${trackingDetails.recommendedPollingIntervalSeconds}s)`
                      : 'Order reached terminal state — live polling stopped.'}
                  </p>
                </div>

                {/* Audit Timeline */}
                <div className="space-y-3">
                  <h4 className="text-xs font-black uppercase tracking-wider text-slate-500 dark:text-[#94A3B8]">
                    Chronological History
                  </h4>
                  {(!trackingDetails.timeline || trackingDetails.timeline.length === 0) ? (
                    <p className="text-xs text-slate-400">No transitions recorded yet.</p>
                  ) : (
                    <div className="space-y-2.5">
                      {trackingDetails.timeline.map((ev) => (
                        <div
                          key={ev.id}
                          className="p-3 rounded-2xl border border-slate-100 dark:border-[#334155] bg-white dark:bg-[#111827] text-xs flex items-start justify-between gap-3"
                        >
                          <div>
                            <p className="font-extrabold text-slate-900 dark:text-[#F8FAFC]">
                              {ev.previousStatus ? `${formatOrderStatusLabel(ev.previousStatus)} → ` : ''}
                              {formatOrderStatusLabel(ev.newStatus)}
                            </p>
                            {ev.remarks && (
                              <p className="text-[11px] text-slate-500 dark:text-[#94A3B8] mt-0.5">
                                {ev.remarks}
                              </p>
                            )}
                            <p className="text-[10px] text-slate-400 dark:text-[#64748B] mt-0.5">
                              By: {ev.changedBy} ({ev.changedByRole})
                            </p>
                          </div>
                          <span className="text-[10px] font-mono text-slate-400 dark:text-[#94A3B8] shrink-0">
                            {ev.formattedChangedAt}
                          </span>
                        </div>
                      ))}
                    </div>
                  )}
                </div>
              </div>
            ) : null}
          </div>
        </div>
      )}

      <Footer />
    </div>
  );
};

export default Orders;
