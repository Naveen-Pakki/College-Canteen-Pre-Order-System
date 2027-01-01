import React, { useState } from 'react';
import { Link } from 'react-router-dom';
import { Navbar } from '../components/common/Navbar';
import { Footer } from '../components/common/Footer';
import { DietaryBadge } from '../components/ui/Badge';
import { useOrders } from '../context/OrderContext';
import { useTime } from '../context/TimeContext';
import { resolveMediaUrl } from '../services/api';
import {
  Calendar,
  Plus,
  Trash2,
  CheckCircle2,
  Search,
  Save,
  AlertCircle,
  RefreshCw
} from 'lucide-react';

export const TodaysFood = ({ embedded = false, mode = 'all' }) => {
  const {
    categories,
    menuItems,
    dailyMenuItems,
    updateItemStock,
    toggleItemAvailability,
    addToDailyMenu,
    toggleDailyMenuStatus,
    removeFromDailyMenu,
    refreshMenu
  } = useOrders();

  const { formattedDate } = useTime();

  const [searchQuery, setSearchQuery] = useState('');
  const [selectedCategory, setSelectedCategory] = useState('All');
  const [selectedFoodToAdd, setSelectedFoodToAdd] = useState('');
  const [specialNote, setSpecialNote] = useState('');
  const [stockDrafts, setStockDrafts] = useState({});
  const [savingId, setSavingId] = useState(null);
  const [feedback, setFeedback] = useState('');
  const [errorMsg, setErrorMsg] = useState('');

  const filteredItems = menuItems.filter((item) => {
    if (selectedCategory !== 'All' && item.category !== selectedCategory) return false;
    if (searchQuery.trim()) {
      const q = searchQuery.toLowerCase();
      return item.name.toLowerCase().includes(q) || item.category?.toLowerCase().includes(q);
    }
    return true;
  });

  const dailyIds = new Set(dailyMenuItems.map((dm) => dm.foodItem?.id).filter(Boolean));
  const candidatesForDailyMenu = menuItems.filter((m) => m.active && !dailyIds.has(m.id));

  const handleSaveStock = async (item) => {
    const draft = stockDrafts[item.id];
    const targetStock = draft !== undefined ? Number(draft) : Number(item.availableStock);
    if (Number.isNaN(targetStock) || targetStock < 0) {
      setErrorMsg('Stock quantity cannot be negative.');
      return;
    }

    setSavingId(item.id);
    setErrorMsg('');
    try {
      await updateItemStock(item.id, targetStock, "Updated from Today's Food inventory desk");
      setFeedback(`Updated stock for ${item.name} to ${targetStock}.`);
      setTimeout(() => setFeedback(''), 2500);
    } catch (err) {
      setErrorMsg(err?.message || 'Unable to update stock.');
    } finally {
      setSavingId(null);
    }
  };

  const handleAddDailyMenu = async (e) => {
    e.preventDefault();
    if (!selectedFoodToAdd) return;
    setErrorMsg('');
    try {
      await addToDailyMenu({
        foodItemIds: [Number(selectedFoodToAdd)],
        specialNote: specialNote.trim() || undefined
      });
      setSelectedFoodToAdd('');
      setSpecialNote('');
      setFeedback("Item added to Today's Daily Menu.");
      setTimeout(() => setFeedback(''), 2500);
    } catch (err) {
      setErrorMsg(err?.message || 'Unable to add item to daily menu.');
    }
  };

  const showDaily = mode === 'all' || mode === 'daily';
  const showStock = mode === 'all' || mode === 'stock';

  const content = (
    <div className="space-y-6">
        {!embedded && (
          <div className="flex items-center gap-2 text-xs font-semibold text-slate-400 dark:text-[#94A3B8]">
            <Link to="/admin/dashboard" className="hover:text-blue-600 dark:hover:text-blue-400">Admin</Link>
            <span>/</span>
            <span className="text-slate-800 dark:text-[#F8FAFC]">Today&apos;s Food &amp; Stock Control</span>
          </div>
        )}

        {/* Header */}
        <div className="flex flex-col sm:flex-row sm:items-center justify-between pb-4 border-b border-slate-200 dark:border-[#334155] gap-3">
          <div>
            <h2 className="text-lg sm:text-xl font-black text-slate-900 dark:text-[#F8FAFC] tracking-tight flex items-center gap-2">
              <Calendar className="w-5 h-5 text-blue-600 dark:text-blue-400" />
              <span>{mode === 'daily' ? "Today's Daily Menu" : mode === 'stock' ? 'Stock & Availability' : "Today's Daily Menu & Stock Control"}</span>
            </h2>
            <p className="text-xs text-slate-500 dark:text-[#94A3B8] mt-0.5">
              {mode === 'daily'
                ? `Schedule featured items for ${formattedDate}.`
                : `Manage real-time stock quantities and availability for ${formattedDate}.`}
            </p>
          </div>

          <div className="flex items-center gap-2">
            <button
              type="button"
              onClick={refreshMenu}
              className="px-4 py-2 rounded-xl bg-slate-100 dark:bg-[#1E293B] hover:bg-slate-200 dark:hover:bg-[#334155] text-xs font-bold inline-flex items-center gap-1.5"
            >
              <RefreshCw className="w-4 h-4" />
              <span>Sync Menu</span>
            </button>
            {!embedded && (
              <Link
                to="/admin/menu?tab=items"
                className="px-4 py-2 rounded-xl bg-blue-600 hover:bg-blue-700 text-white text-xs font-extrabold"
              >
                Full Catalog Editor →
              </Link>
            )}
          </div>
        </div>

        {feedback && (
          <div className="p-3 rounded-xl bg-emerald-50 dark:bg-emerald-950/50 border border-emerald-200 dark:border-emerald-800 text-emerald-800 dark:text-emerald-300 text-xs font-bold flex items-center gap-2">
            <CheckCircle2 className="w-4 h-4" />
            <span>{feedback}</span>
          </div>
        )}

        {errorMsg && (
          <div className="p-3 rounded-xl bg-rose-50 dark:bg-rose-950/50 border border-rose-200 dark:border-rose-800 text-rose-800 dark:text-rose-300 text-xs font-bold flex items-center gap-2">
            <AlertCircle className="w-4 h-4" />
            <span>{errorMsg}</span>
          </div>
        )}

        {/* Daily Menu Assignments Section */}
        {showDaily && (
        <section className="bg-white dark:bg-[#172033] rounded-3xl p-5 sm:p-6 border border-slate-200 dark:border-[#334155] shadow-soft space-y-4">
          <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-2 pb-3 border-b border-slate-100 dark:border-[#334155]">
            <div>
              <h2 className="font-black text-base text-slate-900 dark:text-[#F8FAFC]">
                Scheduled on Today&apos;s Menu ({dailyMenuItems.length})
              </h2>
              <p className="text-xs text-slate-500 dark:text-[#94A3B8]">
                Highlighted items featured on the Student/Faculty home portal today
              </p>
            </div>
          </div>

          <form onSubmit={handleAddDailyMenu} className="grid grid-cols-1 sm:grid-cols-4 gap-3 text-xs">
            <select
              value={selectedFoodToAdd}
              onChange={(e) => setSelectedFoodToAdd(e.target.value)}
              className="sm:col-span-2 px-3 py-2.5 rounded-xl bg-slate-50 dark:bg-[#1E293B] border border-slate-200 dark:border-[#334155]"
            >
              <option value="">-- Select food item to add to today&apos;s menu --</option>
              {candidatesForDailyMenu.map((item) => (
                <option key={item.id} value={item.id}>
                  {item.name} ({item.category}) — ₹{item.price}
                </option>
              ))}
            </select>
            <input
              type="text"
              placeholder="Optional chef special note..."
              value={specialNote}
              onChange={(e) => setSpecialNote(e.target.value)}
              className="px-3 py-2.5 rounded-xl bg-slate-50 dark:bg-[#1E293B] border border-slate-200 dark:border-[#334155]"
            />
            <button
              type="submit"
              disabled={!selectedFoodToAdd}
              className="px-4 py-2.5 rounded-xl bg-teal-600 hover:bg-teal-700 text-white font-black inline-flex items-center justify-center gap-1.5 disabled:opacity-40"
            >
              <Plus className="w-4 h-4" />
              <span>Add to Today</span>
            </button>
          </form>

          {dailyMenuItems.length > 0 && (
            <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-3">
              {dailyMenuItems.map((dm) => (
                <div
                  key={dm.id}
                  className="p-3.5 rounded-2xl bg-slate-50 dark:bg-[#1E293B] border border-slate-200 dark:border-[#334155] flex items-center justify-between gap-3 text-xs"
                >
                  <div className="min-w-0">
                    <span className="font-bold text-slate-900 dark:text-[#F8FAFC] truncate block">
                      {dm.foodItem?.name || 'Menu Item'}
                    </span>
                    <span className="text-[10px] text-slate-400">
                      {dm.specialNote || dm.foodItem?.categoryName} • Stock: {dm.foodItem?.availableStock ?? 0}
                    </span>
                  </div>
                  <div className="flex items-center gap-1.5 shrink-0">
                    <button
                      type="button"
                      onClick={() => toggleDailyMenuStatus(dm.id, !dm.available)}
                      className={`px-2 py-1 rounded-lg text-[10px] font-black border ${
                        dm.available
                          ? 'bg-emerald-100 text-emerald-800 border-emerald-200 dark:bg-emerald-950/60 dark:text-emerald-300 dark:border-emerald-800'
                          : 'bg-slate-200 text-slate-600 border-slate-300 dark:bg-slate-800 dark:text-slate-400 dark:border-slate-700'
                      }`}
                    >
                      {dm.available ? 'ON' : 'OFF'}
                    </button>
                    <button
                      type="button"
                      onClick={() => {
                        if (window.confirm(`Remove "${dm.foodItem?.name || 'this item'}" from today's menu?`)) {
                          removeFromDailyMenu(dm.id);
                        }
                      }}
                      className="p-1.5 rounded-lg text-rose-600 hover:bg-rose-50 dark:hover:bg-rose-950/40"
                      title="Remove from today's menu"
                    >
                      <Trash2 className="w-3.5 h-3.5" />
                    </button>
                  </div>
                </div>
              ))}
            </div>
          )}
        </section>
        )}

        {/* Quick Stock Control Table */}
        {showStock && (
        <div className="bg-white dark:bg-[#172033] rounded-3xl p-4 sm:p-5 border border-slate-200 dark:border-[#334155] shadow-soft space-y-4">
          <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
            <div className="relative flex-1 max-w-md">
              <Search className="w-4 h-4 absolute left-3.5 top-1/2 -translate-y-1/2 text-slate-400" />
              <input
                type="text"
                value={searchQuery}
                onChange={(e) => setSearchQuery(e.target.value)}
                placeholder="Search item for stock adjustment..."
                className="w-full pl-10 pr-4 py-2.5 text-xs bg-slate-50 dark:bg-[#1E293B] border border-slate-200 dark:border-[#334155] rounded-xl"
              />
            </div>

            <div className="flex items-center gap-2 overflow-x-auto text-xs">
              {['All', ...categories.map((c) => c.categoryName)].map((cat) => (
                <button
                  key={cat}
                  type="button"
                  onClick={() => setSelectedCategory(cat)}
                  className={`px-3 py-1.5 rounded-xl font-bold whitespace-nowrap border ${
                    selectedCategory === cat
                      ? 'bg-blue-600 text-white border-blue-600'
                      : 'bg-slate-50 dark:bg-[#1E293B] text-slate-600 dark:text-[#CBD5E1] border-slate-200 dark:border-[#334155]'
                  }`}
                >
                  {cat}
                </button>
              ))}
            </div>
          </div>

          <div className="overflow-x-auto">
            <table className="w-full text-left border-collapse text-xs">
              <thead>
                <tr className="border-b border-slate-200 dark:border-[#334155] bg-slate-50 dark:bg-[#1E293B] text-[11px] font-bold text-slate-500 uppercase">
                  <th className="py-3 px-4">Food Item</th>
                  <th className="py-3 px-4">Category</th>
                  <th className="py-3 px-4">Price</th>
                  <th className="py-3 px-4">Current Stock</th>
                  <th className="py-3 px-4">Available Today</th>
                  <th className="py-3 px-4 text-right">Update Stock</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100 dark:divide-[#334155]">
                {filteredItems.map((item) => {
                  const val = stockDrafts[item.id] !== undefined ? stockDrafts[item.id] : item.availableStock;
                  return (
                    <tr key={item.id} className="hover:bg-slate-50/50 dark:hover:bg-[#1E293B]/50">
                      <td className="py-3 px-4">
                        <div className="flex items-center gap-2.5">
                          <img
                            src={resolveMediaUrl(item.imageUrl || item.image)}
                            alt={item.name}
                            className="w-10 h-10 rounded-xl object-cover shrink-0"
                          />
                          <div className="flex items-center gap-1.5">
                            <DietaryBadge isVeg={item.isVeg} showText={false} />
                            <span className="font-bold text-slate-900 dark:text-[#F8FAFC]">{item.name}</span>
                          </div>
                        </div>
                      </td>
                      <td className="py-3 px-4 text-slate-500">{item.category}</td>
                      <td className="py-3 px-4 font-black">₹{Number(item.price).toFixed(2)}</td>
                      <td className="py-3 px-4">
                        <span className={`font-black ${
                          item.availableStock <= 0
                            ? 'text-rose-600'
                            : item.availableStock <= 10
                            ? 'text-amber-600'
                            : 'text-emerald-600'
                        }`}>
                          {item.availableStock}
                        </span>
                      </td>
                      <td className="py-3 px-4">
                        <div className="flex flex-wrap items-center gap-1.5">
                          <span className={`px-2 py-0.5 rounded-full text-[10px] font-black border ${
                            Number(item.availableStock) <= 0
                              ? 'bg-rose-100 text-rose-800 border-rose-200 dark:bg-rose-950/60 dark:text-rose-300 dark:border-rose-800'
                              : (!item.active || !item.availableToday)
                              ? 'bg-amber-100 text-amber-800 border-amber-200 dark:bg-amber-950/60 dark:text-amber-300 dark:border-amber-800'
                              : 'bg-emerald-100 text-emerald-800 border-emerald-200 dark:bg-emerald-950/60 dark:text-emerald-300 dark:border-emerald-800'
                          }`}>
                            {Number(item.availableStock) <= 0
                              ? 'SOLD OUT'
                              : (!item.active || !item.availableToday)
                              ? 'UNAVAILABLE'
                              : 'AVAILABLE'}
                          </span>
                          <button
                            type="button"
                            onClick={() => toggleItemAvailability(item.id, !item.availableToday)}
                            className={`px-2 py-0.5 rounded-full text-[10px] font-bold border ${
                              item.availableToday
                                ? 'bg-slate-50 text-slate-700 border-slate-200 hover:bg-slate-100 dark:bg-[#1E293B] dark:text-[#CBD5E1] dark:border-[#334155]'
                                : 'bg-slate-100 text-slate-500 border-slate-200 hover:bg-slate-200 dark:bg-[#1E293B] dark:text-slate-400 dark:border-[#334155]'
                            }`}
                          >
                            {item.availableToday ? 'Set Hidden' : 'Set Visible'}
                          </button>
                        </div>
                      </td>
                      <td className="py-3 px-4 text-right">
                        <div className="inline-flex items-center gap-2">
                          <input
                            type="number"
                            min="0"
                            value={val}
                            onChange={(e) => setStockDrafts({ ...stockDrafts, [item.id]: e.target.value })}
                            className="w-20 px-2.5 py-1.5 rounded-xl bg-slate-50 dark:bg-[#1E293B] border border-slate-200 dark:border-[#334155] text-center font-bold"
                          />
                          <button
                            type="button"
                            disabled={savingId === item.id}
                            onClick={() => handleSaveStock(item)}
                            className="px-3 py-1.5 rounded-xl bg-blue-600 hover:bg-blue-700 text-white font-bold text-[11px] inline-flex items-center gap-1 disabled:opacity-50"
                          >
                            <Save className="w-3 h-3" />
                            <span>{savingId === item.id ? 'Saving...' : 'Save'}</span>
                          </button>
                        </div>
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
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

export default TodaysFood;
