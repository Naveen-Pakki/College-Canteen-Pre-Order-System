import React, { useState, useMemo, useEffect, useRef } from 'react';
import { useNavigate, Link } from 'react-router-dom';
import { Navbar } from '../components/common/Navbar';
import { Footer } from '../components/common/Footer';
import { DietaryBadge } from '../components/ui/Badge';
import { useCart } from '../context/CartContext';
import { useOrders } from '../context/OrderContext';
import { useAuth } from '../context/AuthContext';
import { useTime } from '../context/TimeContext';
import { ordersAPI, paymentAPI } from '../services/api';
import { formatOrderStatusLabel, normalizeOrderDto } from '../utils/orderHelpers';
import pragatiLogo from '../assets/images/pragati-university-logo.jpg';
import confetti from 'canvas-confetti';
import {
  Calendar,
  Lock,
  ShieldCheck,
  Sparkles,
  QrCode,
  AlertTriangle,
  AlertCircle,
  X,
  RefreshCw,
  Clock,
  FlaskConical,
  CreditCard
} from 'lucide-react';

function loadRazorpayScript() {
  if (typeof window !== 'undefined' && window.Razorpay) {
    return Promise.resolve(true);
  }
  return new Promise((resolve) => {
    const existing = document.querySelector('script[src="https://checkout.razorpay.com/v1/checkout.js"]');
    if (existing) {
      existing.addEventListener('load', () => resolve(Boolean(window.Razorpay)), { once: true });
      existing.addEventListener('error', () => resolve(false), { once: true });
      return;
    }
    const script = document.createElement('script');
    script.src = 'https://checkout.razorpay.com/v1/checkout.js';
    script.async = true;
    script.onload = () => resolve(Boolean(window.Razorpay));
    script.onerror = () => resolve(false);
    document.body.appendChild(script);
  });
}

function generateIdempotencyKey() {
  if (typeof crypto !== 'undefined' && crypto.randomUUID) {
    return crypto.randomUUID();
  }
  return `pu-ord-${Date.now()}-${Math.random().toString(36).slice(2, 10)}`;
}

export const Checkout = () => {
  const { cartItems, subtotal, tax, grandTotal, refreshCart } = useCart();
  const { refreshOrders, refreshMenu } = useOrders();
  const { currentUser } = useAuth();
  const { getItemStatus, formattedDate, formattedTime, isSimulated } = useTime();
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

  const [paymentConfig, setPaymentConfig] = useState({
    demoPaymentEnabled: true,
    razorpayEnabled: false,
    demoNotice: 'Demo Mode – No real money will be charged.'
  });
  const [selectedPaymentOption, setSelectedPaymentOption] = useState('DEMO'); // 'DEMO' | 'RAZORPAY'
  const [specialInstructions, setSpecialInstructions] = useState('');
  const [isProcessing, setIsProcessing] = useState(false);
  const [statusMessage, setStatusMessage] = useState('');
  const [pendingOrder, setPendingOrder] = useState(null);
  const [pendingCaptureOrder, setPendingCaptureOrder] = useState(null);
  const [confirmedOrder, setConfirmedOrder] = useState(null);
  const [validationError, setValidationError] = useState('');

  const idempotencyKeyRef = useRef(generateIdempotencyKey());
  const prevCartSignature = useRef('');

  useEffect(() => {
    let active = true;
    paymentAPI.getPaymentConfig()
      .then((cfg) => {
        if (!active || !cfg) return;
        setPaymentConfig({
          demoPaymentEnabled: cfg.demoPaymentEnabled !== false,
          razorpayEnabled: Boolean(cfg.razorpayEnabled),
          demoNotice: cfg.demoNotice || 'Demo Mode – No real money will be charged.'
        });
        if (cfg.demoPaymentEnabled !== false) {
          setSelectedPaymentOption('DEMO');
        } else if (cfg.razorpayEnabled) {
          setSelectedPaymentOption('RAZORPAY');
        }
      })
      .catch(() => {
        // Default safely to Demo Payment mode
      });
    return () => {
      active = false;
    };
  }, []);

  useEffect(() => {
    const sig = cartItems.map((i) => `${i.foodItemId}:${i.quantity}`).join('|');
    if (prevCartSignature.current && prevCartSignature.current !== sig && !pendingOrder) {
      idempotencyKeyRef.current = generateIdempotencyKey();
    }
    prevCartSignature.current = sig;
  }, [cartItems, pendingOrder]);

  // Existing Razorpay Verification Handler (preserved intact, disabled while razorpayEnabled is false)
  const verifyAndFinalizePayment = async (orderId, rzpResponse) => {
    setIsProcessing(true);
    setStatusMessage('Verifying Razorpay signature with server...');
    setValidationError('');

    try {
      const verifyResult = await paymentAPI.verifyPayment({
        internalOrderId: orderId,
        razorpayOrderId: rzpResponse.razorpay_order_id,
        razorpayPaymentId: rzpResponse.razorpay_payment_id,
        razorpaySignature: rzpResponse.razorpay_signature
      });

      const [paymentStatusDto, orderDto] = await Promise.all([
        ordersAPI.getOrderPaymentStatus(orderId),
        ordersAPI.getOrderById(orderId)
      ]);

      const normalizedOrder = normalizeOrderDto(orderDto);
      const isConfirmed =
        verifyResult?.verified &&
        (normalizedOrder?.orderStatus === 'CONFIRMED' ||
          paymentStatusDto?.paymentStatus === 'SUCCESS');

      await Promise.all([refreshCart(), refreshOrders(), refreshMenu()]);

      if (isConfirmed) {
        try {
          confetti({ particleCount: 80, spread: 70 });
        } catch (err) {
          // Non-critical visual celebration
        }
        setPendingOrder(null);
        setPendingCaptureOrder(null);
        setConfirmedOrder(normalizedOrder);
      } else {
        setPendingOrder(null);
        setPendingCaptureOrder(normalizedOrder);
        setStatusMessage(
          verifyResult?.message ||
            'Payment signature verified. Awaiting final capture confirmation from Razorpay.'
        );
      }
    } catch (err) {
      setValidationError(
        err?.message ||
          'Payment signature verification failed. Order has not been confirmed.'
      );
      await refreshOrders();
    } finally {
      setIsProcessing(false);
      setStatusMessage('');
    }
  };

  // Existing Razorpay Checkout Trigger (preserved intact, disabled while razorpayEnabled is false)
  const handleOpenRazorpayCheckout = async (orderToPay) => {
    if (!paymentConfig.razorpayEnabled) {
      setValidationError('Razorpay gateway is temporarily disabled. Please use Demo Payment.');
      return;
    }

    setIsProcessing(true);
    setStatusMessage('Initiating Razorpay checkout session...');
    setValidationError('');

    try {
      const sdkLoaded = await loadRazorpayScript();
      if (!sdkLoaded || !window.Razorpay) {
        throw new Error(
          'Razorpay Checkout SDK could not be loaded. Please check your internet connection and disable script blockers.'
        );
      }

      const rzpData = await paymentAPI.createRazorpayOrder(orderToPay.id);

      const options = {
        key: rzpData.keyId,
        amount: rzpData.amountInPaise,
        currency: rzpData.currency || 'INR',
        name: 'Pragati University Canteen',
        description: `Order ${rzpData.orderNumber}`,
        order_id: rzpData.razorpayOrderId,
        prefill: {
          name: rzpData.userName || currentUser?.fullName || '',
          email: rzpData.userEmail || currentUser?.email || '',
          contact: rzpData.userPhone || currentUser?.phone || ''
        },
        notes: {
          internalOrderId: String(rzpData.orderId),
          orderNumber: rzpData.orderNumber,
          registrationId: currentUser?.registrationId || ''
        },
        theme: {
          color: '#2563EB'
        },
        handler: async (response) => {
          await verifyAndFinalizePayment(rzpData.orderId, response);
        },
        modal: {
          ondismiss: () => {
            setIsProcessing(false);
            setStatusMessage('');
            setValidationError(
              `Checkout cancelled for order ${orderToPay.orderNumber}. You can retry payment or cancel the pending reservation.`
            );
          }
        }
      };

      const rzpInstance = new window.Razorpay(options);
      rzpInstance.on('payment.failed', (failureResp) => {
        setIsProcessing(false);
        setStatusMessage('');
        const reason =
          failureResp?.error?.description ||
          failureResp?.error?.reason ||
          'Payment failed in Razorpay Checkout.';
        setValidationError(`Payment Failed: ${reason}`);
      });

      setIsProcessing(false);
      setStatusMessage('');
      rzpInstance.open();
    } catch (err) {
      setIsProcessing(false);
      setStatusMessage('');
      setValidationError(
        err?.message ||
          'Unable to create Razorpay payment order. Check backend credentials and connectivity.'
      );
    }
  };

  /**
   * Temporary Demo Payment handler:
   * Places order (if not already created for this attempt), submits outcome ('SUCCESS' | 'FAILED')
   * to the authoritative backend endpoint POST /api/payments/demo, and fetches verified order state.
   */
  const executeDemoPaymentFlow = async (outcome = 'SUCCESS') => {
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
    setStatusMessage(
      outcome === 'FAILED'
        ? 'Simulating failed demo payment via backend...'
        : 'Processing Demo Payment via backend...'
    );

    try {
      let targetOrder = pendingOrder;
      if (!targetOrder) {
        const placedDto = await ordersAPI.placeOrder({
          idempotencyKey: idempotencyKeyRef.current,
          paymentMethod: 'DEMO_PAYMENT',
          specialInstructions: specialInstructions.trim()
        });
        targetOrder = normalizeOrderDto(placedDto);
        setPendingOrder(targetOrder);
      }

      const demoRes = await paymentAPI.processDemoPayment({
        orderId: targetOrder.id,
        outcome,
        idempotencyKey: idempotencyKeyRef.current,
        failureReason: outcome === 'FAILED' ? 'Simulated demo payment failure selected by tester.' : undefined
      });

      // Fetch authoritative order state from backend (never trust frontend state alone)
      const latestDto = await ordersAPI.getOrderById(targetOrder.id);
      const normalizedOrder = normalizeOrderDto(latestDto);

      await Promise.all([refreshCart(), refreshOrders(), refreshMenu()]);

      if (demoRes?.success && normalizedOrder?.orderStatus === 'CONFIRMED' && normalizedOrder?.paymentStatus === 'SUCCESS') {
        try {
          confetti({ particleCount: 80, spread: 70 });
        } catch (err) {
          // Non-critical
        }
        setPendingOrder(null);
        setPendingCaptureOrder(null);
        idempotencyKeyRef.current = generateIdempotencyKey();
        setConfirmedOrder(normalizedOrder);
      } else {
        setPendingOrder(null);
        idempotencyKeyRef.current = generateIdempotencyKey();
        setValidationError(
          demoRes?.message ||
            'Demo payment failed. The order was NOT confirmed and any reserved stock has been restored.'
        );
      }
    } catch (err) {
      setValidationError(
        err?.message ||
          'Unable to process demo payment. Please review your tray and ordering windows.'
      );
      await Promise.all([refreshOrders(), refreshMenu()]);
    } finally {
      setIsProcessing(false);
      setStatusMessage('');
    }
  };

  const handlePay = async (e) => {
    e.preventDefault();
    if (isProcessing) return;

    if (selectedPaymentOption === 'DEMO' && paymentConfig.demoPaymentEnabled) {
      await executeDemoPaymentFlow('SUCCESS');
      return;
    }

    if (!paymentConfig.razorpayEnabled) {
      setValidationError('Razorpay gateway is temporarily disabled. Please select Demo Payment.');
      return;
    }

    setValidationError('');
    if (pendingOrder) {
      await handleOpenRazorpayCheckout(pendingOrder);
      return;
    }

    if (cartItems.length === 0) {
      navigate('/menu');
      return;
    }

    if (invalidCartItems.length > 0) {
      setValidationError(
        `${invalidCartItems[0].name} is currently unavailable or ordering has closed. Please remove it from your tray.`
      );
      return;
    }

    setIsProcessing(true);
    setStatusMessage('Reserving stock and creating order...');
    try {
      const placedDto = await ordersAPI.placeOrder({
        idempotencyKey: idempotencyKeyRef.current,
        paymentMethod: 'RAZORPAY_ONLINE',
        specialInstructions: specialInstructions.trim()
      });
      const placedOrder = normalizeOrderDto(placedDto);
      setPendingOrder(placedOrder);
      await Promise.all([refreshCart(), refreshOrders(), refreshMenu()]);
      await handleOpenRazorpayCheckout(placedOrder);
    } catch (err) {
      setIsProcessing(false);
      setStatusMessage('');
      setValidationError(
        err?.message ||
          'Unable to place order. Please review your tray and ordering windows.'
      );
    }
  };

  const handleCancelPendingOrder = async () => {
    if (!pendingOrder || isProcessing) return;
    setIsProcessing(true);
    setStatusMessage('Cancelling unpaid order & restoring stock...');
    setValidationError('');
    try {
      await ordersAPI.cancelOrder(pendingOrder.id, 'Customer cancelled checkout');
      setPendingOrder(null);
      idempotencyKeyRef.current = generateIdempotencyKey();
      await Promise.all([refreshOrders(), refreshMenu()]);
      navigate('/orders');
    } catch (err) {
      setValidationError(err?.message || 'Unable to cancel pending order.');
    } finally {
      setIsProcessing(false);
      setStatusMessage('');
    }
  };

  const activeItems = pendingOrder?.items?.length ? pendingOrder.items : cartItems;
  const activeSubtotal = pendingOrder ? pendingOrder.subtotal : subtotal;
  const activeTax = pendingOrder ? pendingOrder.tax : tax;
  const activeGrandTotal = pendingOrder ? pendingOrder.totalAmount : grandTotal;

  return (
    <div className="min-h-screen flex flex-col bg-[var(--bg-page)] text-[var(--text-primary)] transition-colors">
      <Navbar />

      <main className="max-w-6xl mx-auto px-4 sm:px-6 lg:px-8 py-6 sm:py-10 flex-1 w-full space-y-6 pb-24">

        {/* Breadcrumb Header */}
        <div>
          <div className="flex items-center gap-2 text-xs font-semibold text-slate-400 dark:text-[#94A3B8] mb-1">
            <Link to="/cart" className="hover:text-blue-600 dark:hover:text-[#3B82F6]">Cart</Link>
            <span>/</span>
            <span className="text-slate-800 dark:text-[#F8FAFC]">Checkout</span>
          </div>
          <h1 className="text-2xl sm:text-3xl font-black text-slate-900 dark:text-[#F8FAFC] tracking-tight">
            Checkout &amp; Payment
          </h1>
          <p className="text-xs text-slate-500 dark:text-[#94A3B8] mt-0.5">
            Complete your food reservation. Orders are verified through the Pragati University canteen backend.
          </p>
        </div>

        {/* Validation / Payment Error Alert */}
        {validationError && (
          <div className="p-4 rounded-2xl bg-rose-50 dark:bg-rose-950/50 border-2 border-rose-300 dark:border-rose-800 text-rose-900 dark:text-rose-200 text-xs font-bold flex items-center justify-between gap-3">
            <div className="flex items-center gap-2">
              <AlertTriangle className="w-5 h-5 text-rose-600 dark:text-rose-400 shrink-0" />
              <span>{validationError}</span>
            </div>
            <button
              type="button"
              onClick={() => setValidationError('')}
              className="text-rose-500 hover:text-rose-700 dark:hover:text-rose-300"
            >
              <X className="w-4 h-4" />
            </button>
          </div>
        )}

        {/* Pending Capture Alert (Razorpay deferred webhook state) */}
        {pendingCaptureOrder && (
          <div className="p-4 rounded-2xl bg-amber-50 dark:bg-amber-950/40 border border-amber-300 dark:border-amber-700 text-amber-950 dark:text-amber-200 text-xs flex flex-col sm:flex-row sm:items-center justify-between gap-3">
            <div className="flex items-center gap-2.5">
              <RefreshCw className="w-5 h-5 text-amber-600 dark:text-amber-400 shrink-0 animate-spin" />
              <div>
                <p className="font-bold">Payment Verification Received for {pendingCaptureOrder.orderNumber}</p>
                <p className="text-[11px] opacity-90">
                  {statusMessage || 'Awaiting final payment capture confirmation.'}
                </p>
              </div>
            </div>
            <Link
              to="/orders"
              className="px-4 py-2 rounded-xl bg-amber-600 hover:bg-amber-700 text-white font-bold text-xs shrink-0 text-center"
            >
              Check Live Status →
            </Link>
          </div>
        )}

        {/* Pending Unpaid Order Reservation Banner */}
        {pendingOrder && (
          <div className="p-4 rounded-2xl bg-blue-50 dark:bg-blue-950/40 border border-blue-200 dark:border-blue-800 text-blue-900 dark:text-blue-200 text-xs flex flex-col sm:flex-row sm:items-center justify-between gap-3">
            <div className="flex items-start gap-2.5">
              <Clock className="w-5 h-5 text-blue-600 dark:text-blue-400 shrink-0 mt-0.5" />
              <div>
                <p className="font-extrabold">
                  Order {pendingOrder.orderNumber} Reserved ({formatOrderStatusLabel(pendingOrder.orderStatus)})
                </p>
                <p className="text-[11px] opacity-90">
                  Your stock is reserved temporarily while awaiting payment confirmation. Click &quot;Pay Now&quot; or cancel to release stock.
                </p>
              </div>
            </div>
            <button
              type="button"
              onClick={handleCancelPendingOrder}
              disabled={isProcessing}
              className="px-3.5 py-2 rounded-xl bg-white dark:bg-[#1E293B] border border-rose-300 dark:border-rose-700 text-rose-600 dark:text-rose-400 font-bold text-[11px] hover:bg-rose-50 dark:hover:bg-rose-950/40 shrink-0 transition"
            >
              Cancel Reservation
            </button>
          </div>
        )}

        {!pendingOrder && invalidCartItems.length > 0 && (
          <div className="p-4 rounded-2xl bg-amber-50 dark:bg-amber-950/40 border border-amber-300 dark:border-amber-700 text-amber-950 dark:text-amber-200 text-xs font-bold flex items-center justify-between gap-3">
            <div className="flex items-center gap-2">
              <AlertCircle className="w-5 h-5 text-amber-600 dark:text-amber-400 shrink-0" />
              <span>
                Ordering for {invalidCartItems.map((i) => i.name).join(', ')} is currently closed or exceeds stock. Please return to tray to review.
              </span>
            </div>
            <Link
              to="/cart"
              className="px-3 py-1.5 rounded-xl bg-amber-600 hover:bg-amber-700 text-white font-bold shrink-0 text-[11px]"
            >
              Go to Tray
            </Link>
          </div>
        )}

        <div className="grid grid-cols-1 lg:grid-cols-12 gap-8 items-start">

          {/* Left Form: Date, Collection Policy & Payment Method (7 cols) */}
          <div className="lg:col-span-7 space-y-6">

            {/* 1. Order Date & Food Collection Policy */}
            <div className="bg-white dark:bg-[#172033] rounded-3xl p-6 border border-slate-200 dark:border-[#334155] shadow-soft space-y-4">
              <div className="flex items-center gap-2 pb-2 border-b border-slate-100 dark:border-[#334155]">
                <div className="w-8 h-8 rounded-xl bg-blue-50 dark:bg-[#1E293B] text-blue-600 dark:text-[#3B82F6] flex items-center justify-center font-bold text-xs">
                  1
                </div>
                <div>
                  <h3 className="font-extrabold text-slate-900 dark:text-[#F8FAFC] text-sm sm:text-base">
                    Order Details &amp; Food Collection
                  </h3>
                  <p className="text-[11px] text-slate-500 dark:text-[#94A3B8]">
                    Orders are freshly prepared for today&apos;s campus operations
                  </p>
                </div>
              </div>

              <div className="grid grid-cols-1 sm:grid-cols-2 gap-3 text-xs">
                <div className="p-3.5 rounded-2xl bg-slate-50 dark:bg-[#1E293B] border border-slate-200 dark:border-[#334155] flex items-center gap-3">
                  <Calendar className="w-5 h-5 text-blue-600 dark:text-[#3B82F6] shrink-0" />
                  <div>
                    <span className="text-[10px] font-bold text-slate-400 dark:text-[#94A3B8] uppercase block">Order Date</span>
                    <span className="font-extrabold text-slate-900 dark:text-[#F8FAFC]">{formattedDate}</span>
                  </div>
                </div>

                <div className="p-3.5 rounded-2xl bg-emerald-50/70 dark:bg-emerald-950/30 border border-emerald-200 dark:border-emerald-800 flex items-center gap-3">
                  <Sparkles className="w-5 h-5 text-emerald-600 dark:text-emerald-400 shrink-0" />
                  <div>
                    <span className="text-[10px] font-bold text-emerald-700 dark:text-emerald-400 uppercase block">Collection</span>
                    <span className="font-extrabold text-emerald-950 dark:text-emerald-200">Anytime once Ready</span>
                  </div>
                </div>
              </div>

              {!pendingOrder && (
                <div>
                  <label className="block text-xs font-bold text-slate-700 dark:text-[#CBD5E1] mb-1.5">
                    Kitchen Notes / Special Instructions (Optional)
                  </label>
                  <input
                    type="text"
                    maxLength={500}
                    value={specialInstructions}
                    onChange={(e) => setSpecialInstructions(e.target.value)}
                    placeholder="e.g., Less spicy, no onions, pack separately..."
                    className="w-full px-3.5 py-2.5 text-xs rounded-xl bg-slate-50 dark:bg-[#1E293B] border border-slate-200 dark:border-[#334155] text-slate-900 dark:text-[#F8FAFC] focus:outline-none focus:ring-2 focus:ring-blue-500/20"
                  />
                </div>
              )}
            </div>

            {/* 2. Payment Method Selection (Temporary Demo Payment active, Razorpay preserved & disabled) */}
            <div className="bg-white dark:bg-[#172033] rounded-3xl p-6 border border-slate-200 dark:border-[#334155] shadow-soft space-y-4">
              <div className="flex items-center justify-between pb-2 border-b border-slate-100 dark:border-[#334155]">
                <div className="flex items-center gap-2">
                  <div className="w-8 h-8 rounded-xl bg-emerald-50 dark:bg-[#1E293B] text-emerald-600 dark:text-emerald-400 flex items-center justify-center font-bold text-xs">
                    2
                  </div>
                  <div>
                    <h3 className="font-extrabold text-slate-900 dark:text-[#F8FAFC] text-sm sm:text-base">
                      Payment Method
                    </h3>
                    <p className="text-[11px] text-slate-500 dark:text-[#94A3B8]">
                      Verified server-side payment confirmation through Pragati Canteen backend
                    </p>
                  </div>
                </div>

                <span className="px-3 py-1 rounded-xl bg-emerald-100 dark:bg-emerald-950/60 text-emerald-800 dark:text-emerald-300 text-[11px] font-black border border-emerald-200 dark:border-emerald-800">
                  Demo Mode Active
                </span>
              </div>

              {/* Payment Options */}
              <div className="space-y-3">
                {/* Option 1: Demo Payment (Active) */}
                <button
                  type="button"
                  onClick={() => setSelectedPaymentOption('DEMO')}
                  className={`w-full text-left p-4 rounded-2xl border-2 transition flex items-start justify-between gap-3 ${
                    selectedPaymentOption === 'DEMO'
                      ? 'border-emerald-500 bg-emerald-50/70 dark:bg-emerald-950/30'
                      : 'border-slate-200 dark:border-[#334155] bg-slate-50 dark:bg-[#1E293B]'
                  }`}
                >
                  <div className="flex items-start gap-3">
                    <div className="w-9 h-9 rounded-xl bg-emerald-600 text-white flex items-center justify-center shrink-0 mt-0.5">
                      <FlaskConical className="w-4 h-4" />
                    </div>
                    <div>
                      <div className="flex items-center gap-2">
                        <span className="font-black text-sm text-slate-900 dark:text-[#F8FAFC]">
                          Demo Payment
                        </span>
                        <span className="px-2 py-0.5 rounded-full text-[10px] font-black uppercase bg-emerald-600 text-white">
                          Recommended for Testing
                        </span>
                      </div>
                      <p className="text-xs font-bold text-amber-800 dark:text-amber-300 mt-1">
                        {paymentConfig.demoNotice}
                      </p>
                      <p className="text-[11px] text-slate-600 dark:text-[#94A3B8] mt-1 leading-relaxed">
                        Processes payment confirmation strictly on the backend, confirms your order, generates a live pickup ticket, and reserves inventory automatically. ({formattedTime})
                      </p>
                    </div>
                  </div>
                </button>

                {/* Option 2: Razorpay Gateway (Intact but Disabled for now) */}
                <div
                  className={`p-4 rounded-2xl border flex items-center justify-between gap-3 ${
                    paymentConfig.razorpayEnabled
                      ? 'border-slate-200 dark:border-[#334155] bg-white dark:bg-[#1E293B]'
                      : 'border-slate-200/80 dark:border-[#334155] bg-slate-100/80 dark:bg-[#111827]/70 opacity-70'
                  }`}
                >
                  <div className="flex items-center gap-3">
                    <div className="w-9 h-9 rounded-xl bg-slate-200 dark:bg-[#1E293B] text-slate-600 dark:text-[#94A3B8] flex items-center justify-center shrink-0">
                      <CreditCard className="w-4 h-4" />
                    </div>
                    <div>
                      <div className="flex items-center gap-2">
                        <span className="font-bold text-xs sm:text-sm text-slate-700 dark:text-[#CBD5E1]">
                          Razorpay Online Gateway
                        </span>
                        <span className="px-2 py-0.5 rounded-full text-[10px] font-black uppercase bg-slate-200 dark:bg-slate-800 text-slate-600 dark:text-slate-300">
                          {paymentConfig.razorpayEnabled ? 'Available' : 'Temporarily Disabled'}
                        </span>
                      </div>
                      <p className="text-[11px] text-slate-500 dark:text-[#94A3B8] mt-0.5">
                        Direct UPI / Card / NetBanking checkout will be re-enabled when live merchant keys are activated.
                      </p>
                    </div>
                  </div>

                  {paymentConfig.razorpayEnabled && (
                    <button
                      type="button"
                      onClick={() => setSelectedPaymentOption('RAZORPAY')}
                      className={`px-3 py-1.5 rounded-xl text-xs font-bold ${
                        selectedPaymentOption === 'RAZORPAY'
                          ? 'bg-blue-600 text-white'
                          : 'bg-slate-200 dark:bg-slate-700 text-slate-700 dark:text-slate-200'
                      }`}
                    >
                      Select
                    </button>
                  )}
                </div>
              </div>

              {/* Explicit Demo Mode Notice Banner */}
              <div className="p-4 rounded-2xl bg-amber-50 dark:bg-amber-950/30 border border-amber-200 dark:border-amber-800 flex items-start gap-2.5">
                <ShieldCheck className="w-5 h-5 text-amber-600 dark:text-amber-400 shrink-0 mt-0.5" />
                <div className="text-xs space-y-1">
                  <p className="font-black text-amber-950 dark:text-amber-200">
                    Demo Mode – No real money will be charged.
                  </p>
                  <p className="text-[11px] text-amber-800 dark:text-amber-300">
                    Need to verify failure handling? You can also simulate a declined payment below to confirm the order stays unconfirmed and stock restores safely.
                  </p>
                </div>
              </div>
            </div>

          </div>

          {/* Right Summary Column (5 cols) */}
          <div className="lg:col-span-5 sticky top-24 space-y-4">
            <div className="bg-white dark:bg-[#172033] rounded-3xl border border-slate-200 dark:border-[#334155] shadow-soft-lg p-6 space-y-5">

              <div className="flex items-center justify-between pb-3 border-b border-slate-100 dark:border-[#334155]">
                <h3 className="text-lg font-black text-slate-900 dark:text-[#F8FAFC] tracking-tight">
                  Order Summary
                </h3>
                <span className="text-xs font-semibold text-slate-400 dark:text-[#94A3B8]">
                  {activeItems.reduce((acc, i) => acc + i.quantity, 0)} Items
                </span>
              </div>

              {/* Itemized Order List */}
              <div className="space-y-2 max-h-52 overflow-y-auto text-xs pr-1 divide-y divide-slate-100 dark:divide-[#334155]">
                {activeItems.map((item) => (
                  <div key={item.id || item.foodItemId} className="flex justify-between items-center py-2.5">
                    <div className="flex items-center gap-2">
                      <DietaryBadge isVeg={item.isVeg} showText={false} />
                      <div>
                        <span className="font-bold text-slate-800 dark:text-[#F8FAFC] block">{item.name}</span>
                        <span className="text-[11px] text-slate-500 dark:text-[#94A3B8]">
                          Qty: {item.quantity} × ₹{Number(item.price).toFixed(2)}
                        </span>
                      </div>
                    </div>
                    <span className="font-black text-slate-900 dark:text-[#F8FAFC]">
                      ₹{(Number(item.price) * Number(item.quantity)).toFixed(2)}
                    </span>
                  </div>
                ))}
              </div>

              {/* Collection Rule Info */}
              <div className="p-3 rounded-2xl bg-blue-50/70 dark:bg-[#1E293B] border border-blue-200 dark:border-[#334155] text-xs flex items-center gap-2">
                <Sparkles className="w-4 h-4 text-blue-600 dark:text-[#3B82F6] shrink-0" />
                <span className="text-slate-600 dark:text-[#CBD5E1] text-[11px]">
                  Collect anytime once marked <strong>READY FOR PICKUP</strong>
                </span>
              </div>

              {/* Authoritative Backend Price Calculation */}
              <div className="pt-2 border-t border-slate-100 dark:border-[#334155] space-y-2 text-xs">
                <div className="flex justify-between text-slate-600 dark:text-[#CBD5E1]">
                  <span>Subtotal</span>
                  <span className="font-bold text-slate-900 dark:text-[#F8FAFC]">₹{Number(activeSubtotal).toFixed(2)}</span>
                </div>
                <div className="flex justify-between text-slate-600 dark:text-[#CBD5E1]">
                  <span>Canteen GST (5%)</span>
                  <span className="font-bold text-slate-900 dark:text-[#F8FAFC]">₹{Number(activeTax).toFixed(2)}</span>
                </div>
                <div className="pt-3 border-t border-slate-200 dark:border-[#334155] flex items-baseline justify-between text-slate-900 dark:text-[#F8FAFC]">
                  <span className="text-base font-black">Total Amount</span>
                  <span className="text-2xl font-black text-emerald-600 dark:text-emerald-400">
                    ₹{Number(activeGrandTotal).toFixed(2)}
                  </span>
                </div>
              </div>

              {/* Demo Mode Reminder in Summary */}
              <div className="text-center text-[11px] font-bold text-amber-800 dark:text-amber-300 bg-amber-50 dark:bg-amber-950/40 border border-amber-200 dark:border-amber-800 rounded-xl py-2 px-3">
                Demo Mode – No real money will be charged.
              </div>

              {/* Pay Now Button */}
              <div className="space-y-2.5">
                <button
                  type="button"
                  onClick={handlePay}
                  disabled={
                    isProcessing ||
                    (!pendingOrder && (cartItems.length === 0 || invalidCartItems.length > 0))
                  }
                  className="w-full py-4 rounded-2xl bg-emerald-600 hover:bg-emerald-700 text-white font-black text-sm shadow-xl shadow-emerald-500/25 flex items-center justify-center gap-2 transition active:scale-98 disabled:opacity-50"
                >
                  {isProcessing ? (
                    <span>{statusMessage || 'Processing Payment...'}</span>
                  ) : !pendingOrder && invalidCartItems.length > 0 ? (
                    <span>Remove Closed Items First</span>
                  ) : (
                    <>
                      <Lock className="w-4 h-4" />
                      <span>Pay Now (₹{Number(activeGrandTotal).toFixed(2)})</span>
                    </>
                  )}
                </button>

                {selectedPaymentOption === 'DEMO' && paymentConfig.demoPaymentEnabled && (
                  <button
                    type="button"
                    onClick={() => executeDemoPaymentFlow('FAILED')}
                    disabled={
                      isProcessing ||
                      (!pendingOrder && (cartItems.length === 0 || invalidCartItems.length > 0))
                    }
                    className="w-full py-2.5 rounded-xl border border-rose-200 dark:border-rose-800 text-rose-700 dark:text-rose-300 hover:bg-rose-50 dark:hover:bg-rose-950/30 font-bold text-xs transition disabled:opacity-40"
                  >
                    Simulate Failed Payment (Test)
                  </button>
                )}
              </div>

              <div className="text-center text-[10px] text-slate-400 dark:text-[#94A3B8] flex items-center justify-center gap-1">
                <ShieldCheck className="w-3.5 h-3.5 text-emerald-500" />
                <span>Pragati University • Backend-Verified Demo Checkout</span>
              </div>
            </div>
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
              <span className="px-3 py-1 rounded-full bg-emerald-100 dark:bg-emerald-950/60 text-emerald-800 dark:text-emerald-300 text-[10px] font-black uppercase tracking-wider">
                Demo Payment Verified &amp; Confirmed
              </span>
              <h2 className="text-2xl font-black text-slate-900 dark:text-[#F8FAFC]">Order Confirmed!</h2>
              <p className="text-xs text-slate-500 dark:text-[#94A3B8]">
                Your food reservation has been sent to the Pragati University canteen kitchen.
              </p>
            </div>

            {/* Order Confirmation Summary */}
            <div className="p-4 rounded-2xl bg-slate-50 dark:bg-[#1E293B] border border-slate-200 dark:border-[#334155] text-left text-xs space-y-2">
              <div className="flex justify-between">
                <span className="text-slate-500 dark:text-[#94A3B8]">Order Number:</span>
                <span className="font-mono font-bold text-slate-900 dark:text-[#F8FAFC]">{confirmedOrder.orderNumber}</span>
              </div>
              <div className="flex justify-between">
                <span className="text-slate-500 dark:text-[#94A3B8]">Pickup Token:</span>
                <span className="font-black text-blue-600 dark:text-blue-400 text-sm">{confirmedOrder.tokenNumber}</span>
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

            <div className="p-3 rounded-2xl bg-blue-50 dark:bg-blue-950/40 border border-blue-200 dark:border-blue-800 text-blue-900 dark:text-blue-200 text-xs font-semibold text-center">
              Collect your order at the canteen anytime after it is marked READY FOR PICKUP. Show this digital ticket or QR code.
            </div>

            <div className="pt-2 flex flex-col sm:flex-row gap-2">
              <Link
                to={`/ticket?id=${confirmedOrder.id}`}
                className="flex-1 py-3.5 rounded-2xl bg-blue-600 hover:bg-blue-700 text-white font-extrabold text-xs shadow-md shadow-blue-500/25 flex items-center justify-center gap-1.5 transition"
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
