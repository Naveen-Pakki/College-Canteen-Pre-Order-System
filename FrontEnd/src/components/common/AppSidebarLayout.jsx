import React, { useState, useEffect, useRef } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { useAuth } from '../../context/AuthContext';
import { useCart } from '../../context/CartContext';
import { notificationsAPI } from '../../services/api';
import { CompactLiveClock } from './LiveTimeBar';
import { ThemeToggle } from './ThemeToggle';
import pragatiLogo from '../../assets/images/pragati-university-logo.jpg';
import {
  LayoutDashboard,
  UtensilsCrossed,
  ShoppingBag,
  ClipboardList,
  User,
  Layers,
  Users,
  BarChart3,
  Settings,
  Bell,
  CheckCheck,
  LogOut,
  Menu as MenuIcon,
  X,
  PanelLeftClose,
  PanelLeftOpen
} from 'lucide-react';

const SIDEBAR_STORAGE_KEY = 'pu_canteen_sidebar_collapsed';

export const AppSidebarLayout = ({ children }) => {
  const { currentUser, logout } = useAuth();
  const { itemCount } = useCart();
  const location = useLocation();
  const navigate = useNavigate();

  const [collapsed, setCollapsed] = useState(() => {
    try {
      return localStorage.getItem(SIDEBAR_STORAGE_KEY) === 'true';
    } catch {
      return false;
    }
  });
  const [mobileOpen, setMobileOpen] = useState(false);

  const [notifOpen, setNotifOpen] = useState(false);
  const [notifications, setNotifications] = useState([]);
  const [unreadCount, setUnreadCount] = useState(0);
  const [notifLoading, setNotifLoading] = useState(false);
  const notifRef = useRef(null);

  const isAdmin = currentUser?.role === 'ADMIN';

  const toggleCollapsed = () => {
    setCollapsed((prev) => {
      const next = !prev;
      try {
        localStorage.setItem(SIDEBAR_STORAGE_KEY, String(next));
      } catch {
        // Ignore storage errors
      }
      return next;
    });
  };

  // Close mobile drawer on route change
  useEffect(() => {
    setMobileOpen(false);
  }, [location.pathname, location.search]);

  // Close notification dropdown on outside click
  useEffect(() => {
    if (!notifOpen) return undefined;
    const handleClickOutside = (e) => {
      if (notifRef.current && !notifRef.current.contains(e.target)) {
        setNotifOpen(false);
      }
    };
    document.addEventListener('mousedown', handleClickOutside);
    return () => document.removeEventListener('mousedown', handleClickOutside);
  }, [notifOpen]);

  // Poll unread notification count cleanly when authenticated
  useEffect(() => {
    if (!currentUser) {
      setNotifications([]);
      setUnreadCount(0);
      return undefined;
    }

    let active = true;
    const fetchUnread = async () => {
      try {
        const res = await notificationsAPI.getUnreadCount();
        if (active && res && typeof res.unreadCount === 'number') {
          setUnreadCount(res.unreadCount);
        }
      } catch {
        // Ignore transient polling error
      }
    };

    fetchUnread();
    const timer = setInterval(fetchUnread, 15000);
    return () => {
      active = false;
      clearInterval(timer);
    };
  }, [currentUser?.registrationId]);

  const loadAllNotifications = async () => {
    if (!currentUser) return;
    setNotifLoading(true);
    try {
      const list = await notificationsAPI.getNotifications();
      const safeList = Array.isArray(list) ? list : [];
      const uniqueMap = new Map();
      safeList.forEach((n) => uniqueMap.set(n.id, n));
      const deduped = Array.from(uniqueMap.values());
      setNotifications(deduped);
      setUnreadCount(deduped.filter((n) => !n.isRead).length);
    } catch {
      // Ignore error cleanly
    } finally {
      setNotifLoading(false);
    }
  };

  const handleToggleNotif = () => {
    const next = !notifOpen;
    setNotifOpen(next);
    if (next) {
      loadAllNotifications();
    }
  };

  const handleMarkAsRead = async (id) => {
    try {
      await notificationsAPI.markAsRead(id);
      setNotifications((prev) => prev.map((n) => (n.id === id ? { ...n, isRead: true } : n)));
      setUnreadCount((prev) => Math.max(0, prev - 1));
    } catch {
      // Ignore
    }
  };

  const handleMarkAllRead = async () => {
    try {
      await notificationsAPI.markAllAsRead();
      setNotifications((prev) => prev.map((n) => ({ ...n, isRead: true })));
      setUnreadCount(0);
    } catch {
      // Ignore
    }
  };

  const handleSignOut = async () => {
    setMobileOpen(false);
    await logout();
    navigate('/');
  };

  // Student & Faculty navigation (identical layout, separate isolated accounts)
  const customerNavLinks = [
    { name: 'Home', path: '/menu', icon: UtensilsCrossed, matches: ['/menu', '/home'] },
    { name: 'My Cart', path: '/cart', icon: ShoppingBag, matches: ['/cart', '/checkout'], badge: itemCount > 0 ? itemCount : null },
    { name: 'My Orders', path: '/orders', icon: ClipboardList, matches: ['/orders', '/orders/track', '/ticket'] },
    { name: 'Profile', path: '/profile', icon: User, matches: ['/profile'] }
  ];

  // Admin navigation (preserved 6 sections)
  const adminNavLinks = [
    { name: 'Dashboard', path: '/admin/dashboard', icon: LayoutDashboard, matches: ['/admin/dashboard', '/admin'] },
    { name: 'Menu Management', path: '/admin/menu', icon: UtensilsCrossed, matches: ['/admin/menu', '/admin/todays-food'] },
    { name: 'Order Management', path: '/admin/orders', icon: Layers, matches: ['/admin/orders', '/admin/chef-preparation'] },
    { name: 'Users', path: '/admin/users', icon: Users, matches: ['/admin/users'] },
    { name: 'Reports', path: '/admin/reports', icon: BarChart3, matches: ['/admin/reports'] },
    { name: 'Settings', path: '/admin/settings', icon: Settings, matches: ['/admin/settings'] }
  ];

  const navLinks = isAdmin ? adminNavLinks : customerNavLinks;

  const isActive = (link) => {
    if (location.pathname === link.path) return true;
    return Array.isArray(link.matches) && link.matches.includes(location.pathname);
  };

  const activePageTitle = navLinks.find((l) => isActive(l))?.name || (isAdmin ? 'Admin Portal' : 'Canteen Portal');
  const brandHref = isAdmin ? '/admin/dashboard' : '/menu';
  const userName = currentUser?.fullName || currentUser?.name || 'User';
  const userId = currentUser?.registrationId || currentUser?.adminId || '';
  const userRole = currentUser?.role || 'STUDENT';

  const renderSidebarContent = (isMobile = false) => {
    const compact = !isMobile && collapsed;
    return (
      <div className="flex flex-col h-full">
        {/* Brand Logo Header */}
        <div className={`h-16 px-4 flex items-center border-b border-slate-200/80 dark:border-[#1E293B] shrink-0 ${compact ? 'justify-center' : 'justify-between'}`}>
          <Link
            to={brandHref}
            onClick={() => isMobile && setMobileOpen(false)}
            className="flex items-center gap-2.5 min-w-0 group"
          >
            <div className="w-9 h-9 rounded-full bg-white border border-slate-200 dark:border-[#334155] shadow-xs flex items-center justify-center p-0.5 overflow-hidden shrink-0 group-hover:scale-105 transition-transform">
              <img
                src={pragatiLogo}
                alt="Pragati University"
                className="w-full h-full object-contain"
              />
            </div>
            {!compact && (
              <div className="min-w-0">
                <div className="font-black text-base tracking-tight leading-tight whitespace-nowrap">
                  <span className="text-slate-900 dark:text-[#F8FAFC]">Pragati </span>
                  <span className="text-emerald-600 dark:text-emerald-400">University</span>
                </div>
                <span className="text-[10px] font-bold uppercase tracking-wider text-slate-400 dark:text-slate-500 block">
                  {isAdmin ? 'Admin Console' : 'Canteen Order'}
                </span>
              </div>
            )}
          </Link>

          {isMobile && (
            <button
              type="button"
              onClick={() => setMobileOpen(false)}
              className="p-1.5 rounded-xl text-slate-500 hover:bg-slate-100 dark:hover:bg-[#1E293B]"
              aria-label="Close navigation menu"
            >
              <X className="w-5 h-5" />
            </button>
          )}
        </div>

        {/* Navigation Links */}
        <nav className="flex-1 overflow-y-auto px-3 py-4 space-y-1">
          {!compact && (
            <div className="px-3 pb-2 text-[10px] font-extrabold uppercase tracking-wider text-slate-400 dark:text-slate-500">
              {isAdmin ? 'Administration' : 'Menu & Orders'}
            </div>
          )}

          {navLinks.map((link) => {
            const Icon = link.icon;
            const active = isActive(link);
            return (
              <Link
                key={link.path}
                to={link.path}
                title={compact ? link.name : undefined}
                onClick={() => isMobile && setMobileOpen(false)}
                className={`relative flex items-center rounded-xl transition-all duration-150 group ${
                  compact ? 'justify-center p-2.5' : 'justify-between px-3 py-2.5 gap-3'
                } ${
                  active
                    ? 'bg-emerald-600 text-white shadow-sm shadow-emerald-600/20 font-bold'
                    : 'text-slate-600 dark:text-[#CBD5E1] hover:bg-emerald-50/70 dark:hover:bg-[#1E293B] hover:text-emerald-700 dark:hover:text-emerald-300 font-semibold'
                }`}
              >
                <div className={`flex items-center min-w-0 ${compact ? '' : 'gap-3'}`}>
                  <Icon className={`w-4.5 h-4.5 shrink-0 ${active ? 'text-white' : 'text-slate-400 dark:text-slate-400 group-hover:text-emerald-600 dark:group-hover:text-emerald-400'}`} />
                  {!compact && (
                    <span className="text-xs sm:text-[13px] truncate">{link.name}</span>
                  )}
                </div>

                {link.badge != null && (
                  <span className={`${compact ? 'absolute -top-1 -right-1 min-w-4 h-4 px-1 text-[9px]' : 'min-w-5 h-5 px-1.5 text-[10px]'} rounded-full font-extrabold flex items-center justify-center ${
                    active ? 'bg-white text-emerald-700' : 'bg-emerald-600 text-white'
                  }`}>
                    {link.badge}
                  </span>
                )}
              </Link>
            );
          })}
        </nav>

        {/* Bottom User Profile & Sign Out */}
        <div className="p-3 border-t border-slate-200/80 dark:border-[#1E293B] space-y-2 shrink-0">
          {!compact ? (
            <div className="flex items-center gap-2.5 px-2.5 py-2 rounded-2xl bg-slate-50 dark:bg-[#172033] border border-slate-200/70 dark:border-[#334155]">
              <div className="w-9 h-9 rounded-xl bg-emerald-600 text-white font-black text-xs flex items-center justify-center shrink-0">
                {userName.charAt(0).toUpperCase()}
              </div>
              <div className="min-w-0 flex-1">
                <p className="text-xs font-extrabold text-slate-900 dark:text-[#F8FAFC] truncate">
                  {userName}
                </p>
                <div className="flex items-center gap-1.5">
                  <span className="text-[10px] font-mono text-slate-500 dark:text-[#94A3B8] truncate">
                    {userId}
                  </span>
                  <span className={`px-1.5 py-0 rounded text-[9px] font-black uppercase shrink-0 ${
                    userRole === 'ADMIN'
                      ? 'bg-emerald-100 dark:bg-emerald-950/70 text-emerald-800 dark:text-emerald-300'
                      : userRole === 'FACULTY'
                      ? 'bg-purple-100 dark:bg-purple-950/70 text-purple-800 dark:text-purple-300'
                      : 'bg-blue-100 dark:bg-blue-950/70 text-blue-800 dark:text-blue-300'
                  }`}>
                    {userRole}
                  </span>
                </div>
              </div>
            </div>
          ) : (
            <div
              className="w-9 h-9 mx-auto rounded-xl bg-emerald-600 text-white font-black text-xs flex items-center justify-center"
              title={`${userName} (${userRole})`}
            >
              {userName.charAt(0).toUpperCase()}
            </div>
          )}

          <button
            type="button"
            onClick={handleSignOut}
            title={compact ? 'Sign Out' : undefined}
            className={`w-full flex items-center rounded-xl text-xs font-bold text-rose-600 dark:text-rose-400 hover:bg-rose-50 dark:hover:bg-rose-950/35 border border-transparent hover:border-rose-200/70 dark:hover:border-rose-900/50 transition ${
              compact ? 'justify-center p-2.5' : 'px-3 py-2 gap-2.5'
            }`}
          >
            <LogOut className="w-4 h-4 shrink-0" />
            {!compact && <span>Sign Out</span>}
          </button>
        </div>
      </div>
    );
  };

  return (
    <div className="min-h-screen flex bg-[var(--bg-page)] text-[var(--text-primary)] transition-colors">
      {/* Desktop Fixed Left Sidebar */}
      <aside
        className={`hidden lg:flex flex-col fixed inset-y-0 left-0 z-40 bg-white dark:bg-[#0F172A] border-r border-slate-200/90 dark:border-[#1E293B] shadow-xs transition-[width] duration-200 ${
          collapsed ? 'w-[76px]' : 'w-64'
        }`}
      >
        {renderSidebarContent(false)}
      </aside>

      {/* Mobile Slide-Out Navigation Drawer */}
      {mobileOpen && (
        <div className="lg:hidden fixed inset-0 z-50 flex">
          <div
            className="fixed inset-0 bg-slate-950/60 backdrop-blur-xs"
            onClick={() => setMobileOpen(false)}
          />
          <aside className="relative w-72 max-w-[85vw] bg-white dark:bg-[#0F172A] border-r border-slate-200 dark:border-[#1E293B] shadow-2xl h-full z-10">
            {renderSidebarContent(true)}
          </aside>
        </div>
      )}

      {/* Right Main Area */}
      <div
        className={`flex-1 flex flex-col min-w-0 transition-[padding] duration-200 ${
          collapsed ? 'lg:pl-[76px]' : 'lg:pl-64'
        }`}
      >
        {/* Compact Sticky Top Utility Bar */}
        <header className="sticky top-0 z-30 h-16 bg-white/95 dark:bg-[#111827]/95 backdrop-blur-md border-b border-slate-200/80 dark:border-[#1E293B] px-4 sm:px-6 flex items-center justify-between gap-3 shrink-0 transition-colors">
          <div className="flex items-center gap-2.5 min-w-0">
            {/* Mobile drawer toggle */}
            <button
              type="button"
              onClick={() => setMobileOpen(true)}
              className="lg:hidden p-2 rounded-xl text-slate-600 dark:text-[#CBD5E1] hover:bg-slate-100 dark:hover:bg-[#1E293B]"
              aria-label="Open navigation menu"
            >
              <MenuIcon className="w-5 h-5" />
            </button>

            {/* Desktop collapse toggle */}
            <button
              type="button"
              onClick={toggleCollapsed}
              className="hidden lg:inline-flex p-2 rounded-xl text-slate-500 dark:text-[#CBD5E1] hover:bg-slate-100 dark:hover:bg-[#1E293B] hover:text-emerald-600 dark:hover:text-emerald-400 transition"
              title={collapsed ? 'Expand sidebar' : 'Collapse sidebar'}
              aria-label={collapsed ? 'Expand sidebar' : 'Collapse sidebar'}
            >
              {collapsed ? <PanelLeftOpen className="w-5 h-5" /> : <PanelLeftClose className="w-5 h-5" />}
            </button>

            <span className="text-sm font-black text-slate-900 dark:text-[#F8FAFC] truncate">
              {activePageTitle}
            </span>
          </div>

          <div className="flex items-center gap-2 sm:gap-2.5 shrink-0">
            {/* Live Campus Clock */}
            <div className="hidden md:block">
              <CompactLiveClock />
            </div>

            {/* Theme Toggle */}
            <ThemeToggle />

            {/* Notifications Bell */}
            <div className="relative" ref={notifRef}>
              <button
                type="button"
                onClick={handleToggleNotif}
                className="relative p-2 rounded-xl text-slate-600 dark:text-[#CBD5E1] hover:text-emerald-600 dark:hover:text-emerald-400 hover:bg-emerald-50 dark:hover:bg-[#1E293B] transition border border-transparent hover:border-emerald-100 dark:hover:border-[#334155]"
                title="Notifications"
                aria-label="Notifications"
              >
                <Bell className="w-5 h-5" />
                {unreadCount > 0 && (
                  <span className="absolute -top-0.5 -right-0.5 min-w-4.5 h-4.5 px-1 rounded-full bg-rose-600 text-white text-[9px] font-extrabold flex items-center justify-center shadow-sm">
                    {unreadCount > 99 ? '99+' : unreadCount}
                  </span>
                )}
              </button>

              {notifOpen && (
                <div className="absolute right-0 mt-2 w-80 sm:w-96 bg-white dark:bg-[#172033] rounded-2xl shadow-2xl border border-slate-200 dark:border-[#334155] z-50 overflow-hidden">
                  <div className="px-4 py-3 border-b border-slate-100 dark:border-[#334155] flex items-center justify-between">
                    <div>
                      <span className="text-xs font-black text-slate-900 dark:text-[#F8FAFC] block">
                        Canteen Notifications
                      </span>
                      <span className="text-[10px] text-slate-400 dark:text-[#94A3B8]">
                        {unreadCount} unread update(s)
                      </span>
                    </div>
                    {unreadCount > 0 && (
                      <button
                        type="button"
                        onClick={handleMarkAllRead}
                        className="text-[11px] font-bold text-emerald-600 dark:text-emerald-400 hover:underline inline-flex items-center gap-1"
                      >
                        <CheckCheck className="w-3.5 h-3.5" />
                        <span>Mark all read</span>
                      </button>
                    )}
                  </div>

                  <div className="max-h-80 overflow-y-auto divide-y divide-slate-100 dark:divide-[#334155]">
                    {notifLoading ? (
                      <div className="p-6 text-center text-xs text-slate-400">
                        Loading notifications...
                      </div>
                    ) : notifications.length === 0 ? (
                      <div className="p-6 text-center text-xs text-slate-400">
                        No notifications yet. Order &amp; payment alerts appear here.
                      </div>
                    ) : (
                      notifications.map((n) => (
                        <div
                          key={n.id}
                          className={`p-3.5 text-xs transition ${
                            n.isRead
                              ? 'bg-white dark:bg-[#172033]'
                              : 'bg-emerald-50/60 dark:bg-emerald-950/25'
                          }`}
                        >
                          <div className="flex items-start justify-between gap-2">
                            <span className="font-extrabold text-slate-900 dark:text-[#F8FAFC]">
                              {n.title}
                            </span>
                            {!n.isRead && (
                              <button
                                type="button"
                                onClick={() => handleMarkAsRead(n.id)}
                                className="text-[10px] font-bold text-emerald-600 dark:text-emerald-400 shrink-0 hover:underline"
                              >
                                Read
                              </button>
                            )}
                          </div>
                          <p className="text-[11px] text-slate-600 dark:text-[#CBD5E1] mt-0.5 leading-relaxed">
                            {n.message}
                          </p>
                          <div className="flex items-center justify-between mt-1.5 text-[10px] text-slate-400 dark:text-[#64748B]">
                            <span>{n.formattedCreatedAt || 'Just now'}</span>
                            {n.orderNumber && !isAdmin && (
                              <Link
                                to="/orders"
                                onClick={() => setNotifOpen(false)}
                                className="font-mono font-bold text-emerald-600 dark:text-emerald-400 hover:underline"
                              >
                                {n.orderNumber}
                              </Link>
                            )}
                          </div>
                        </div>
                      ))
                    )}
                  </div>
                </div>
              )}
            </div>

            {/* Quick Cart Shortcut for Student / Faculty */}
            {!isAdmin && (
              <Link
                to="/cart"
                className="relative p-2 rounded-xl text-slate-600 dark:text-[#CBD5E1] hover:text-emerald-600 dark:hover:text-emerald-400 hover:bg-emerald-50 dark:hover:bg-[#1E293B] transition border border-transparent hover:border-emerald-100 dark:hover:border-[#334155]"
                title="My Cart"
                aria-label="My Cart"
              >
                <ShoppingBag className="w-5 h-5" />
                {itemCount > 0 && (
                  <span className="absolute -top-0.5 -right-0.5 min-w-4.5 h-4.5 px-1 rounded-full bg-emerald-600 text-white text-[9px] font-extrabold flex items-center justify-center shadow-sm">
                    {itemCount}
                  </span>
                )}
              </Link>
            )}
          </div>
        </header>

        {/* Page Content */}
        <div className="flex-1 flex flex-col min-w-0">
          {children}
        </div>
      </div>
    </div>
  );
};

export default AppSidebarLayout;
