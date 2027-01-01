import React, { useMemo, useState, useEffect } from 'react';
import { Link } from 'react-router-dom';
import { Navbar } from '../components/common/Navbar';
import { Footer } from '../components/common/Footer';
import { useOrders } from '../context/OrderContext';
import { normalizeOrderStatus } from '../utils/orderHelpers';
import {
  ChefHat,
  Clock,
  CheckCircle2,
  Flame,
  PackageCheck,
  QrCode,
  ShieldCheck,
  X,
  RefreshCw,
  AlertCircle
} from 'lucide-react';

export const ChefPreparation = ({ embedded = false }) => {
  const { orders, menuItems, updateOrderStatus, refreshOrders, isOrdersLoading } = useOrders();
  const [verifyingOrder, setVerifyingOrder] = useState(null);
  const [verificationSuccess, setVerificationSuccess] = useState(false);
  const [updatingId, setUpdatingId] = useState(null);
  const [errorMsg, setErrorMsg] = useState('');

  // Auto-refresh active kitchen board every 15s
  useEffect(() => {
    const timer = setInterval(() => {
      refreshOrders();
    }, 15000);
    return () => clearInterval(timer);
  }, [refreshOrders]);

  const toPrepareOrders = orders.filter((o) => normalizeOrderStatus(o.orderStatus || o.status) === 'CONFIRMED');
  const preparingOrders = orders.filter((o) => normalizeOrderStatus(o.orderStatus || o.status) === 'PREPARING');
  const readyOrders = orders.filter((o) => normalizeOrderStatus(o.orderStatus || o.status) === 'READY_FOR_PICKUP');

  // Aggregated portion demand across queued & preparing orders
  const kitchenDemandSummary = useMemo(() => {
    const demandMap = {};
    [...toPrepareOrders, ...preparingOrders].forEach((ord) => {
      ord.items?.forEach((it) => {
        const key = it.foodItemId || it.name;
        if (!demandMap[key]) {
          const menuItem = menuItems.find((m) => Number(m.id) === Number(it.foodItemId));
          demandMap[key] = {
            id: key,
            name: it.name,
            category: menuItem?.category || 'Kitchen Item',
            orderedCount: 0,
            remainingStock: menuItem?.availableStock ?? 0
          };
        }
        demandMap[key].orderedCount += it.quantity;
      });
    });
    return Object.values(demandMap);
  }, [toPrepareOrders, preparingOrders, menuItems]);

  const handleStageUpdate = async (orderId, targetStatus) => {
    setUpdatingId(orderId);
    setErrorMsg('');
    try {
      await updateOrderStatus(orderId, targetStatus, `Kitchen desk updated status to ${targetStatus}`);
    } catch (err) {
      setErrorMsg(err?.message || 'Unable to update kitchen order status.');
    } finally {
      setUpdatingId(null);
    }
  };

  const handleCompleteOrder = async (orderId) => {
    setUpdatingId(orderId);
    setErrorMsg('');
    try {
      await updateOrderStatus(orderId, 'COMPLETED', 'Digital ticket verified & food handed over');
      setVerificationSuccess(true);
      setTimeout(() => {
        setVerificationSuccess(false);
        setVerifyingOrder(null);
      }, 1200);
    } catch (err) {
      setErrorMsg(err?.message || 'Unable to complete order handover.');
    } finally {
      setUpdatingId(null);
    }
  };

  const content = (
    <div className="space-y-6">
        {!embedded && (
          <div className="flex items-center gap-2 text-xs font-semibold text-slate-400 dark:text-[#94A3B8]">
            <Link to="/admin/dashboard" className="hover:text-blue-600 dark:hover:text-blue-400">Admin</Link>
            <span>/</span>
            <span className="text-slate-800 dark:text-[#F8FAFC]">Chef &amp; Kitchen Preparation Desk</span>
          </div>
        )}

        {/* Header */}
        <div className="flex flex-col sm:flex-row sm:items-center justify-between pb-4 border-b border-slate-200 dark:border-[#334155] gap-3">
          <div>
            <h2 className="text-lg sm:text-xl font-black text-slate-900 dark:text-[#F8FAFC] tracking-tight flex items-center gap-2">
              <ChefHat className="w-5 h-5 text-blue-600 dark:text-blue-400" />
              <span>Chef &amp; Kitchen Preparation Board</span>
            </h2>
            <p className="text-xs text-slate-500 dark:text-[#94A3B8] mt-0.5">
              Live cooking workflow: Orders to Prepare → Currently Preparing → Ready for Pickup → Completed Handover.
            </p>
          </div>

          <div className="flex flex-wrap items-center gap-2 text-xs font-bold">
            <span className="px-3 py-1.5 rounded-xl bg-blue-50 dark:bg-blue-950/50 text-blue-800 dark:text-blue-300 border border-blue-200 dark:border-blue-800">
              To Prepare: <strong>{toPrepareOrders.length}</strong>
            </span>
            <span className="px-3 py-1.5 rounded-xl bg-amber-50 dark:bg-amber-950/50 text-amber-800 dark:text-amber-300 border border-amber-200 dark:border-amber-800">
              Cooking: <strong>{preparingOrders.length}</strong>
            </span>
            <span className="px-3 py-1.5 rounded-xl bg-emerald-50 dark:bg-emerald-950/50 text-emerald-800 dark:text-emerald-300 border border-emerald-200 dark:border-emerald-800">
              Ready: <strong>{readyOrders.length}</strong>
            </span>
            <button
              type="button"
              onClick={() => refreshOrders()}
              disabled={isOrdersLoading}
              className="px-3 py-1.5 rounded-xl bg-slate-100 dark:bg-[#1E293B] border border-slate-200 dark:border-[#334155] inline-flex items-center gap-1"
            >
              <RefreshCw className={`w-3.5 h-3.5 ${isOrdersLoading ? 'animate-spin' : ''}`} />
              <span>Sync</span>
            </button>
          </div>
        </div>

        {errorMsg && (
          <div className="p-3 rounded-xl bg-rose-50 dark:bg-rose-950/50 border border-rose-200 dark:border-rose-800 text-rose-800 dark:text-rose-300 text-xs font-bold flex items-center gap-2">
            <AlertCircle className="w-4 h-4 shrink-0" />
            <span>{errorMsg}</span>
          </div>
        )}

        {/* Portion Demand Aggregator */}
        {kitchenDemandSummary.length > 0 && (
          <div className="bg-white dark:bg-[#172033] rounded-3xl p-5 border border-slate-200 dark:border-[#334155] shadow-soft space-y-3">
            <h2 className="text-sm font-black flex items-center gap-2">
              <Flame className="w-4 h-4 text-amber-500" />
              <span>Active Portion Demand (Confirmed + Preparing)</span>
            </h2>
            <div className="flex flex-wrap gap-2.5 text-xs">
              {kitchenDemandSummary.map((d) => (
                <div
                  key={d.id}
                  className="px-3.5 py-2 rounded-2xl bg-slate-50 dark:bg-[#1E293B] border border-slate-200 dark:border-[#334155]"
                >
                  <span className="font-bold">{d.name}: </span>
                  <span className="font-black text-blue-600 dark:text-blue-400">×{d.orderedCount}</span>
                </div>
              ))}
            </div>
          </div>
        )}

        {/* 3-Column Kitchen Board */}
        <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">

          {/* Column 1: Confirmed / To Prepare */}
          <div className="bg-white dark:bg-[#172033] rounded-3xl p-5 border border-blue-200 dark:border-blue-900/60 shadow-soft space-y-4">
            <div className="flex items-center justify-between pb-3 border-b border-slate-100 dark:border-[#334155]">
              <h3 className="font-black text-sm flex items-center gap-2 text-blue-700 dark:text-blue-400">
                <Clock className="w-4 h-4" />
                <span>1. Orders to Prepare</span>
              </h3>
              <span className="px-2.5 py-0.5 rounded-full bg-blue-100 dark:bg-blue-950/60 text-blue-800 dark:text-blue-300 text-xs font-black">
                {toPrepareOrders.length}
              </span>
            </div>

            <div className="space-y-3">
              {toPrepareOrders.length === 0 ? (
                <p className="text-xs text-slate-400 py-8 text-center">No pending orders to cook.</p>
              ) : (
                toPrepareOrders.map((ord) => (
                  <div key={ord.id} className="p-4 rounded-2xl bg-slate-50 dark:bg-[#1E293B] border border-slate-200 dark:border-[#334155] space-y-3 text-xs">
                    <div className="flex items-center justify-between">
                      <span className="font-mono font-black text-blue-700 dark:text-blue-400">{ord.tokenNumber}</span>
                      <span className="text-[10px] text-slate-400">{ord.orderNumber}</span>
                    </div>
                    <div>
                      <span className="font-bold block">{ord.userName} ({ord.userRegistrationId})</span>
                      {ord.specialInstructions && (
                        <span className="text-[11px] text-amber-600 dark:text-amber-400 font-semibold block mt-0.5">
                          Note: {ord.specialInstructions}
                        </span>
                      )}
                    </div>
                    <ul className="space-y-1 border-t border-slate-200 dark:border-[#334155] pt-2">
                      {ord.items?.map((it, idx) => (
                        <li key={idx} className="font-bold">
                          • {it.name} <span className="text-blue-600 dark:text-blue-400">×{it.quantity}</span>
                        </li>
                      ))}
                    </ul>
                    <button
                      type="button"
                      disabled={updatingId === ord.id}
                      onClick={() => handleStageUpdate(ord.id, 'PREPARING')}
                      className="w-full py-2.5 rounded-xl bg-amber-500 hover:bg-amber-600 text-white font-black transition disabled:opacity-50"
                    >
                      {updatingId === ord.id ? 'Starting...' : 'Start Preparing →'}
                    </button>
                  </div>
                ))
              )}
            </div>
          </div>

          {/* Column 2: Currently Preparing */}
          <div className="bg-white dark:bg-[#172033] rounded-3xl p-5 border border-amber-200 dark:border-amber-900/60 shadow-soft space-y-4">
            <div className="flex items-center justify-between pb-3 border-b border-slate-100 dark:border-[#334155]">
              <h3 className="font-black text-sm flex items-center gap-2 text-amber-700 dark:text-amber-400">
                <Flame className="w-4 h-4" />
                <span>2. Currently Preparing</span>
              </h3>
              <span className="px-2.5 py-0.5 rounded-full bg-amber-100 dark:bg-amber-950/60 text-amber-800 dark:text-amber-300 text-xs font-black">
                {preparingOrders.length}
              </span>
            </div>

            <div className="space-y-3">
              {preparingOrders.length === 0 ? (
                <p className="text-xs text-slate-400 py-8 text-center">No dishes on stove currently.</p>
              ) : (
                preparingOrders.map((ord) => (
                  <div key={ord.id} className="p-4 rounded-2xl bg-amber-50/50 dark:bg-amber-950/20 border border-amber-200 dark:border-amber-800 space-y-3 text-xs">
                    <div className="flex items-center justify-between">
                      <span className="font-mono font-black text-amber-800 dark:text-amber-300">{ord.tokenNumber}</span>
                      <span className="text-[10px] text-slate-400">{ord.orderNumber}</span>
                    </div>
                    <span className="font-bold block">{ord.userName} ({ord.userRegistrationId})</span>
                    <ul className="space-y-1 border-t border-amber-200/70 dark:border-amber-800/50 pt-2">
                      {ord.items?.map((it, idx) => (
                        <li key={idx} className="font-bold">
                          • {it.name} <span className="text-amber-700 dark:text-amber-400">×{it.quantity}</span>
                        </li>
                      ))}
                    </ul>
                    <button
                      type="button"
                      disabled={updatingId === ord.id}
                      onClick={() => handleStageUpdate(ord.id, 'READY_FOR_PICKUP')}
                      className="w-full py-2.5 rounded-xl bg-emerald-600 hover:bg-emerald-700 text-white font-black transition disabled:opacity-50"
                    >
                      {updatingId === ord.id ? 'Updating...' : 'Mark Ready for Pickup →'}
                    </button>
                  </div>
                ))
              )}
            </div>
          </div>

          {/* Column 3: Ready for Pickup */}
          <div className="bg-white dark:bg-[#172033] rounded-3xl p-5 border border-emerald-200 dark:border-emerald-900/60 shadow-soft space-y-4">
            <div className="flex items-center justify-between pb-3 border-b border-slate-100 dark:border-[#334155]">
              <h3 className="font-black text-sm flex items-center gap-2 text-emerald-700 dark:text-emerald-400">
                <PackageCheck className="w-4 h-4" />
                <span>3. Ready for Pickup</span>
              </h3>
              <span className="px-2.5 py-0.5 rounded-full bg-emerald-100 dark:bg-emerald-950/60 text-emerald-800 dark:text-emerald-300 text-xs font-black">
                {readyOrders.length}
              </span>
            </div>

            <div className="space-y-3">
              {readyOrders.length === 0 ? (
                <p className="text-xs text-slate-400 py-8 text-center">No trays waiting at pickup counter.</p>
              ) : (
                readyOrders.map((ord) => (
                  <div key={ord.id} className="p-4 rounded-2xl bg-emerald-50/50 dark:bg-emerald-950/20 border border-emerald-200 dark:border-emerald-800 space-y-3 text-xs">
                    <div className="flex items-center justify-between">
                      <span className="font-mono font-black text-emerald-800 dark:text-emerald-300">{ord.tokenNumber}</span>
                      <span className="text-[10px] text-slate-400">{ord.orderNumber}</span>
                    </div>
                    <span className="font-bold block">{ord.userName} ({ord.userRegistrationId})</span>
                    <ul className="space-y-1 border-t border-emerald-200/70 dark:border-emerald-800/50 pt-2">
                      {ord.items?.map((it, idx) => (
                        <li key={idx} className="font-bold">
                          • {it.name} <span className="text-emerald-700 dark:text-emerald-400">×{it.quantity}</span>
                        </li>
                      ))}
                    </ul>
                    <button
                      type="button"
                      onClick={() => setVerifyingOrder(ord)}
                      className="w-full py-2.5 rounded-xl bg-blue-600 hover:bg-blue-700 text-white font-black inline-flex items-center justify-center gap-1.5 transition"
                    >
                      <QrCode className="w-4 h-4" />
                      <span>Verify Ticket &amp; Handover</span>
                    </button>
                  </div>
                ))
              )}
            </div>
          </div>

        </div>

      {/* Ticket Verification Handover Modal */}
      {verifyingOrder && (
        <div className="fixed inset-0 z-50 bg-slate-950/70 backdrop-blur-xs flex items-center justify-center p-4">
          <div className="bg-white dark:bg-[#172033] rounded-3xl max-w-md w-full p-6 border border-slate-200 dark:border-[#334155] shadow-2xl space-y-4 text-xs">
            <div className="flex items-center justify-between pb-3 border-b border-slate-100 dark:border-[#334155]">
              <h3 className="font-black text-base flex items-center gap-2">
                <ShieldCheck className="w-5 h-5 text-emerald-600" />
                <span>Confirm Food Handover</span>
              </h3>
              <button
                type="button"
                onClick={() => setVerifyingOrder(null)}
                className="p-1.5 rounded-xl hover:bg-slate-100 dark:hover:bg-[#1E293B]"
              >
                <X className="w-4 h-4" />
              </button>
            </div>

            {verificationSuccess ? (
              <div className="py-6 text-center space-y-2">
                <CheckCircle2 className="w-12 h-12 text-emerald-500 mx-auto" />
                <p className="font-black text-base text-emerald-700 dark:text-emerald-400">
                  Order Marked COMPLETED!
                </p>
              </div>
            ) : (
              <>
                <div className="p-4 rounded-2xl bg-slate-50 dark:bg-[#1E293B] space-y-1.5">
                  <div className="flex justify-between">
                    <span className="text-slate-400">Pickup Token</span>
                    <span className="font-black text-blue-600 text-sm">{verifyingOrder.tokenNumber}</span>
                  </div>
                  <div className="flex justify-between">
                    <span className="text-slate-400">Order #</span>
                    <span className="font-mono font-bold">{verifyingOrder.orderNumber}</span>
                  </div>
                  <div className="flex justify-between">
                    <span className="text-slate-400">Member</span>
                    <span className="font-bold">{verifyingOrder.userName} ({verifyingOrder.userRegistrationId})</span>
                  </div>
                </div>

                <div className="flex gap-2 pt-2">
                  <button
                    type="button"
                    onClick={() => setVerifyingOrder(null)}
                    className="flex-1 py-2.5 rounded-xl bg-slate-100 dark:bg-[#1E293B] font-bold"
                  >
                    Cancel
                  </button>
                  <button
                    type="button"
                    disabled={updatingId === verifyingOrder.id}
                    onClick={() => handleCompleteOrder(verifyingOrder.id)}
                    className="flex-1 py-2.5 rounded-xl bg-emerald-600 hover:bg-emerald-700 text-white font-black disabled:opacity-50"
                  >
                    {updatingId === verifyingOrder.id ? 'Completing...' : 'Complete Handover ✓'}
                  </button>
                </div>
              </>
            )}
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
      <main className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8 py-6 sm:py-10 flex-1 w-full pb-24">
        {content}
      </main>
      <Footer />
    </div>
  );
};

export default ChefPreparation;
