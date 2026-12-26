import React, { useEffect, useState } from 'react';
import { useSearchParams, Link } from 'react-router-dom';
import { Navbar } from '../components/common/Navbar';
import { Footer } from '../components/common/Footer';
import { OrderTicket } from '../components/order/OrderTicket';
import { useOrders } from '../context/OrderContext';
import { ordersAPI } from '../services/api';
import { ArrowLeft, AlertCircle } from 'lucide-react';

export const Ticket = () => {
  const [searchParams] = useSearchParams();
  const { orders } = useOrders();
  const orderIdParam = searchParams.get('id');

  const [ticketData, setTicketData] = useState(null);
  const [loading, setLoading] = useState(false);
  const [errorMsg, setErrorMsg] = useState('');

  useEffect(() => {
    let active = true;

    const loadTicket = async () => {
      const targetId = orderIdParam || orders[0]?.id;
      if (!targetId) {
        setTicketData(null);
        return;
      }

      setLoading(true);
      setErrorMsg('');
      try {
        const dto = await ordersAPI.getOrderTicket(targetId);
        if (active) setTicketData(dto);
      } catch (err) {
        if (active) {
          setErrorMsg(err?.message || 'Unable to load digital ticket.');
        }
      } finally {
        if (active) setLoading(false);
      }
    };

    loadTicket();
    return () => {
      active = false;
    };
  }, [orderIdParam, orders]);

  return (
    <div className="min-h-screen flex flex-col bg-[var(--bg-page)] text-[var(--text-primary)] transition-colors">
      <div className="print:hidden">
        <Navbar />
      </div>

      <main className="max-w-4xl mx-auto px-4 sm:px-6 lg:px-8 py-8 sm:py-12 flex-1 w-full space-y-6">

        <div className="print:hidden flex items-center justify-between">
          <Link
            to="/orders"
            className="text-xs font-bold text-slate-600 dark:text-[#CBD5E1] hover:text-blue-600 dark:hover:text-[#3B82F6] flex items-center gap-1.5 transition"
          >
            <ArrowLeft className="w-4 h-4" />
            <span>Back to Order History</span>
          </Link>

          <span className="text-xs text-slate-400 dark:text-[#94A3B8] font-semibold">
            Digital Campus Verification Ticket
          </span>
        </div>

        {loading ? (
          <div className="bg-white dark:bg-[#172033] rounded-3xl p-12 text-center border border-slate-200 dark:border-[#334155] max-w-md mx-auto">
            <div className="w-8 h-8 rounded-full border-4 border-blue-600/20 border-t-blue-600 animate-spin mx-auto mb-3" />
            <p className="text-xs font-bold text-slate-500 dark:text-[#94A3B8]">
              Loading verified pickup ticket...
            </p>
          </div>
        ) : errorMsg ? (
          <div className="bg-white dark:bg-[#172033] rounded-3xl p-10 text-center border border-rose-200 dark:border-rose-800 max-w-md mx-auto space-y-3">
            <AlertCircle className="w-10 h-10 text-rose-500 mx-auto" />
            <h3 className="font-extrabold text-slate-900 dark:text-[#F8FAFC]">Ticket Unavailable</h3>
            <p className="text-xs text-rose-600 dark:text-rose-400">{errorMsg}</p>
            <Link
              to="/orders"
              className="inline-block px-5 py-2.5 bg-blue-600 text-white rounded-xl text-xs font-bold"
            >
              Return to My Orders
            </Link>
          </div>
        ) : ticketData ? (
          <OrderTicket order={ticketData} />
        ) : (
          <div className="bg-white dark:bg-[#172033] rounded-3xl p-12 text-center border border-slate-200 dark:border-[#334155] max-w-md mx-auto space-y-3">
            <h3 className="font-extrabold text-slate-900 dark:text-[#F8FAFC]">No Ticket Found</h3>
            <p className="text-xs text-slate-500 dark:text-[#94A3B8]">
              Place a pre-order first to generate your campus pickup ticket.
            </p>
            <Link to="/menu" className="inline-block px-5 py-2.5 bg-blue-600 text-white rounded-xl text-xs font-bold">
              Order Food Now
            </Link>
          </div>
        )}

      </main>

      <div className="print:hidden">
        <Footer />
      </div>
    </div>
  );
};

export default Ticket;
