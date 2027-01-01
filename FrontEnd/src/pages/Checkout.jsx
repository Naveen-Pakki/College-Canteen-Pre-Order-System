import React, { useState, useMemo, useEffect, useRef } from 'react';
import { useNavigate, Link } from 'react-router-dom';
import { Navbar } from '../components/common/Navbar';
import { Footer } from '../components/common/Footer';
import { DietaryBadge } from '../components/ui/Badge';
import { useCart } from '../context/CartContext';
import { useOrders } from '../context/OrderContext';
import { useTime } from '../context/TimeContext';
import { ordersAPI, paymentAPI } from '../services/api';
import { normalizeOrderDto, calculateCombinedOrderTotals } from '../utils/orderHelpers';
import pragatiLogo from '../assets/images/pragati-university-logo.jpg';
import confetti from 'canvas-confetti';
import { Lock, AlertTriangle, QrCode, X } from 'lucide-react';

function generateIdempotencyKey() {
  if (typeof crypto !== 'undefined' && crypto.randomUUID) {
    return crypto.randomUUID();
  }
  return `pu-ord-${Date.now()}-${Math.random().toString(36).slice(2, 10)}`;
}

export const Checkout = () => {
  const { cartItems, subtotal, tax, grandTotal, refreshCart } = useCart();
  const { refreshOrders, refreshMenu } = useOrders();
  const { getItemStatus, isSimulated } = useTime();
  const navigate = useNavigate();

  // Validate cart items against current ordering windows and backend stock flags
  const invalidCartItems = useMemo(() => {
    return cartItems.filter((item) => {
      const st = getItemStatus(item);
      const backendInvalid =
        !isSimulated &&
        (!item.active || !item.availableToday || !item.stockSufficient || !item.orderingWindowOpen);
      return backendInvalid || !st.isOpen;
    });
  }, [cartItems, getItemStatus, isSimulated]);

  const [isProcessing, setIsProcessing] = useState(false);
  const [statusMessage, setStatusMessage] = useState('');
  const [pendingOrder, setPendingOrder] = useState(null);
  const [confirmedOrder, setConfirmedOrder] = useState(null);
  const [validationError, setValidationError] = useState('');

  const idempotencyKeyRef = useRef(generateIdempotencyKey());
  const prevCartSignature = useRef('');

  useEffect(() => {
    const sig = cartItems.map((i) => `${i.foodItemId}:${i.quantity}`).join('|');
    if (prevCartSignature.current && prevCartSignature.current !== sig && !pendingOrder) {
      idempotencyKeyRef.current = generateIdempotencyKey();
    }
    prevCartSignature.current = sig;
  }, [cartItems, pendingOrder]);

  const handlePayNowDemo = async (e) => {
    e.preventDefault();
    if (isProcessing) return;
    setValidationError('');

    if (!pendingOrder && cartItems.length === 0) {
      navigate('/menu');
      return;
    }

    if (!pendingOrder && invalidCartItems.length > 0) {
      setValidationError(
        `${invalidCartItems[0].name} is currently unavailable or ordering has closed. Please remove it from your tray.`
      );
      return;
    }

    setIsProcessing(true);
    setStatusMessage('Processing Payment...');

    try {
      let targetOrder = pendingOrder;
      if (!targetOrder) {
        const placedDto = await ordersAPI.placeOrder({
          idempotencyKey: idempotencyKeyRef.current,
          paymentMethod: 'DEMO_PAYMENT',
          specialInstructions: ''
        });
        targetOrder = normalizeOrderDto(placedDto);
        setPendingOrder(targetOrder);
      }

      const demoRes = await paymentAPI.processDemoPayment({
        orderId: targetOrder.id,
        outcome: 'SUCCESS',
        idempotencyKey: idempotencyKeyRef.current
      });

      const latestDto = await ordersAPI.getOrderById(targetOrder.id);
      const normalizedOrder = normalizeOrderDto(latestDto);

      await Promise.all([refreshCart(), refreshOrders(), refreshMenu()]);

      if (
        demoRes?.success &&
        normalizedOrder?.orderStatus === 'CONFIRMED' &&
        normalizedOrder?.paymentStatus === 'SUCCESS'
      ) {
        try {
          confetti({ particleCount: 80, spread: 70 });
        } catch {
          // Non-critical visual celebration
        }
        setPendingOrder(null);
        idempotencyKeyRef.current = generateIdempotencyKey();
        setConfirmedOrder(normalizedOrder);
      } else {
        setPendingOrder(null);
        idempotencyKeyRef.current = generateIdempotencyKey();
        setValidationError(
          demoRes?.message ||
            'Demo payment failed. The order was NOT confirmed and reserved stock has been restored.'
        );
      }
    } catch (err) {
      setValidationError(
        err?.message || 'Unable to process demo payment. Please review your cart and ordering windows.'
      );
      await Promise.all([refreshOrders(), refreshMenu()]);
    } finally {
      setIsProcessing(false);
      setStatusMessage('');
    }
  };

  const activeItems = pendingOrder?.items?.length ? pendingOrder.items : cartItems;
  const computedTotals = useMemo(() => calculateCombinedOrderTotals(activeItems), [activeItems]);
  const activeSubtotal = Number(pendingOrder?.subtotal ?? subtotal ?? computedTotals.subtotal);
  const activeTax = Number(pendingOrder?.tax ?? tax ?? computedTotals.tax);
  const activeGrandTotal = Number(pendingOrder?.totalAmount ?? grandTotal ?? computedTotals.totalAmount);

  return (
    <div className="min-h-screen flex flex-col bg-[var(--bg-page)] text-[var(--text-primary)] transition-colors">
      <Navbar />

      <main className="flex-1 flex items-center justify-center px-4 sm:px-6 py-10 pb-24">
        <div className="w-full max-w-md space-y-4">
          {validationError && (
            <div className="p-4 rounded-2xl bg-rose-50 dark:bg-rose-950/50 border border-rose-300 dark:border-rose-800 text-rose-900 dark:text-rose-200 text-xs font-bold flex items-center justify-between gap-3">
              <div className="flex items-center gap-2">
                <AlertTriangle className="w-4 h-4 text-rose-600 dark:text-rose-400 shrink-0" />
                <span>{validationError}</span>
              </div>
              <button
                type="button"
                onClick={() => setValidationError('')}
                className="text-rose-500 hover:text-rose-700 dark:hover:text-rose-300"
                aria-label="Dismiss error"
              >
                <X className="w-4 h-4" />
              </button>
            </div>
          )}

          {/* Centered Order Summary Card */}
          <div className="bg-white dark:bg-[#172033] rounded-3xl border border-slate-200 dark:border-[#334155] shadow-soft-lg p-6 sm:p-7 space-y-5">
            <h1 className="text-xl font-black text-slate-900 dark:text-[#F8FAFC] tracking-tight pb-3 border-b border-slate-100 dark:border-[#334155]">
              Order Summary
            </h1>

            {/* Food Items List */}
            {activeItems.length === 0 && !confirmedOrder ? (
              <div className="py-6 text-center space-y-3">
                <p className="text-sm text-slate-500 dark:text-[#94A3B8]">Your cart is empty.</p>
                <Link
                  to="/menu"
                  className="inline-flex items-center justify-center px-5 py-2.5 rounded-xl bg-emerald-600 hover:bg-emerald-700 text-white text-xs font-bold transition"
                >
                  Browse Menu
                </Link>
              </div>
            ) : (
              <>
                <div className="space-y-1 max-h-64 overflow-y-auto pr-1 divide-y divide-slate-100 dark:divide-[#334155]">
                  {activeItems.map((item) => (
                    <div key={item.id || item.foodItemId} className="flex items-center justify-between gap-3 py-2.5">
                      <div className="flex items-center gap-2.5 min-w-0">
                        <DietaryBadge isVeg={item.isVeg} showText={false} />
                        <div className="min-w-0">
                          <span className="text-xs font-bold text-slate-800 dark:text-[#F8FAFC] block truncate">
                            {item.name}
                          </span>
                          <span className="text-[11px] text-slate-500 dark:text-[#94A3B8]">
                            Qty: {item.quantity} × ₹{Number(item.price).toFixed(2)}
                          </span>
                        </div>
                      </div>
                      <span className="text-xs font-black text-slate-900 dark:text-[#F8FAFC] shrink-0">
                        ₹{(Number(item.price) * Number(item.quantity)).toFixed(2)}
                      </span>
                    </div>
                  ))}
                </div>

                {/* Subtotal, GST (2%), Total Amount */}
                <div className="pt-3 border-t border-slate-100 dark:border-[#334155] space-y-2.5 text-xs">
                  <div className="flex justify-between text-slate-600 dark:text-[#CBD5E1]">
                    <span>Subtotal</span>
                    <span className="font-bold text-slate-900 dark:text-[#F8FAFC]">
                      ₹{activeSubtotal.toFixed(2)}
                    </span>
                  </div>

                  <div className="flex justify-between text-slate-600 dark:text-[#CBD5E1]">
                    <span>GST (2%)</span>
                    <span className="font-bold text-slate-900 dark:text-[#F8FAFC]">
                      ₹{activeTax.toFixed(2)}
                    </span>
                  </div>

                  <div className="pt-3 border-t border-slate-200 dark:border-[#334155] flex items-baseline justify-between text-slate-900 dark:text-[#F8FAFC]">
                    <span className="text-base font-black">Total Amount</span>
                    <span className="text-2xl font-black text-emerald-600 dark:text-emerald-400">
                      ₹{activeGrandTotal.toFixed(2)}
                    </span>
                  </div>
                </div>

                {/* Single Pay Now (Demo) Button */}
                <button
                  type="button"
                  onClick={handlePayNowDemo}
                  disabled={
                    isProcessing ||
                    (!pendingOrder && (cartItems.length === 0 || invalidCartItems.length > 0))
                  }
                  className="w-full py-4 rounded-2xl bg-emerald-600 hover:bg-emerald-700 text-white font-black text-sm shadow-xl shadow-emerald-500/25 flex items-center justify-center gap-2 transition active:scale-98 disabled:opacity-50"
                >
                  <Lock className="w-4 h-4" />
                  <span>
                    {isProcessing
                      ? statusMessage || 'Processing Payment...'
                      : !pendingOrder && invalidCartItems.length > 0
                      ? 'Remove Closed Items First'
                      : 'Pay Now (Demo)'}
                  </span>
                </button>
              </>
            )}
          </div>
        </div>
      </main>

      {/* Order Confirmed Success Modal with Digital Ticket Link */}
      {confirmedOrder && (
        <div className="fixed inset-0 z-50 bg-slate-950/70 backdrop-blur-xs flex items-center justify-center p-4">
          <div className="bg-white dark:bg-[#172033] rounded-3xl max-w-md w-full p-6 sm:p-7 space-y-5 border border-slate-200 dark:border-[#334155] shadow-2xl animate-in zoom-in-95 duration-200 text-center">
            <div className="w-16 h-16 rounded-full bg-white p-1 border-2 border-emerald-400 shadow-md flex items-center justify-center mx-auto overflow-hidden">
              <img src={pragatiLogo} alt="Pragati University" className="w-full h-full object-contain" />
            </div>

            <div className="space-y-1">
              <h2 className="text-2xl font-black text-slate-900 dark:text-[#F8FAFC]">Order Confirmed!</h2>
              <p className="text-xs text-slate-500 dark:text-[#94A3B8]">
                Your food reservation has been sent to the Pragati University canteen kitchen.
              </p>
            </div>

            <div className="p-4 rounded-2xl bg-slate-50 dark:bg-[#1E293B] border border-slate-200 dark:border-[#334155] text-left text-xs space-y-2">
              <div className="flex justify-between">
                <span className="text-slate-500 dark:text-[#94A3B8]">Order Number:</span>
                <span className="font-mono font-bold text-slate-900 dark:text-[#F8FAFC]">{confirmedOrder.orderNumber}</span>
              </div>
              <div className="flex justify-between">
                <span className="text-slate-500 dark:text-[#94A3B8]">Pickup Token:</span>
                <span className="font-black text-emerald-600 dark:text-emerald-400 text-sm">{confirmedOrder.tokenNumber}</span>
              </div>
              <div className="flex justify-between">
                <span className="text-slate-500 dark:text-[#94A3B8]">Payment Status:</span>
                <span className="font-bold text-emerald-700 dark:text-emerald-400">{confirmedOrder.paymentStatus}</span>
              </div>
              <div className="flex justify-between">
                <span className="text-slate-500 dark:text-[#94A3B8]">Total Amount (₹):</span>
                <span className="font-black text-emerald-600 dark:text-emerald-400">
                  ₹{Number(confirmedOrder.totalAmount).toFixed(2)}
                </span>
              </div>
            </div>

            <div className="pt-2 flex flex-col sm:flex-row gap-2">
              <Link
                to={`/ticket?id=${confirmedOrder.id}`}
                className="flex-1 py-3.5 rounded-2xl bg-emerald-600 hover:bg-emerald-700 text-white font-extrabold text-xs shadow-md shadow-emerald-500/25 flex items-center justify-center gap-1.5 transition"
              >
                <QrCode className="w-4 h-4" />
                <span>View Digital Ticket</span>
              </Link>
              <Link
                to="/orders"
                className="py-3.5 px-5 rounded-2xl bg-slate-100 dark:bg-[#1E293B] hover:bg-slate-200 dark:hover:bg-[#334155] text-slate-700 dark:text-[#F8FAFC] font-extrabold text-xs transition"
              >
                Track Orders
              </Link>
            </div>
          </div>
        </div>
      )}

      <Footer />
    </div>
  );
};

export default Checkout;
