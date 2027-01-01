import React from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { Navbar } from '../components/common/Navbar';
import { Footer } from '../components/common/Footer';
import { TodaysFood } from './TodaysFood';
import { ManageMenu } from './ManageMenu';
import { UtensilsCrossed, PackageCheck } from 'lucide-react';

const TABS = [
  { key: 'setup', label: 'Menu Setup', icon: UtensilsCrossed },
  { key: 'stock', label: 'Stock & Availability', icon: PackageCheck }
];

export const MenuManagement = () => {
  const [searchParams, setSearchParams] = useSearchParams();
  const rawTab = searchParams.get('tab') || 'setup';
  // Legacy tab keys ('items', 'categories', 'daily-menu') map safely to 'setup'
  const activeTab = rawTab === 'stock' ? 'stock' : 'setup';

  const handleTabChange = (tabKey) => {
    const next = new URLSearchParams(searchParams);
    next.set('tab', tabKey);
    setSearchParams(next, { replace: true });
  };

  return (
    <div className="min-h-screen flex flex-col bg-[var(--bg-page)] text-[var(--text-primary)] transition-colors">
      <Navbar />

      <main className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8 py-6 sm:py-10 flex-1 w-full space-y-6 pb-24">
        <div className="flex items-center gap-2 text-xs font-semibold text-slate-400 dark:text-[#94A3B8]">
          <Link to="/admin/dashboard" className="hover:text-blue-600 dark:hover:text-blue-400">Admin</Link>
          <span>/</span>
          <span className="text-slate-800 dark:text-[#F8FAFC]">Menu Management</span>
        </div>

        {/* Page Header */}
        <div className="pb-4 border-b border-slate-200 dark:border-[#334155] space-y-1">
          <h1 className="text-2xl sm:text-3xl font-black text-slate-900 dark:text-[#F8FAFC] tracking-tight flex items-center gap-2">
            <UtensilsCrossed className="w-7 h-7 text-teal-600 dark:text-teal-400" />
            <span>Menu Management</span>
          </h1>
          <p className="text-xs text-slate-500 dark:text-[#94A3B8]">
            Configure food items, categories, and today&apos;s menu in Menu Setup, or manage quantities and status in Stock &amp; Availability.
          </p>
        </div>

        {/* Two Consolidated Tabs */}
        <div className="flex items-center gap-2 overflow-x-auto pb-1">
          {TABS.map(({ key, label, icon: Icon }) => {
            const isActive = activeTab === key;
            return (
              <button
                key={key}
                type="button"
                onClick={() => handleTabChange(key)}
                className={`px-4 py-2.5 rounded-2xl text-xs font-extrabold whitespace-nowrap inline-flex items-center gap-2 border transition ${
                  isActive
                    ? 'bg-teal-600 text-white border-teal-600 shadow-sm'
                    : 'bg-white dark:bg-[#172033] text-slate-600 dark:text-[#CBD5E1] border-slate-200 dark:border-[#334155] hover:bg-slate-50 dark:hover:bg-[#1E293B]'
                }`}
              >
                <Icon className="w-4 h-4" />
                <span>{label}</span>
              </button>
            );
          })}
        </div>

        {/* Active Tab Content */}
        {activeTab === 'setup' ? (
          <div className="space-y-8">
            <TodaysFood embedded mode="daily" />
            <ManageMenu embedded mode="all" />
          </div>
        ) : (
          <TodaysFood embedded mode="stock" />
        )}
      </main>

      <Footer />
    </div>
  );
};

export default MenuManagement;
