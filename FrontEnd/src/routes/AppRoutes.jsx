import React from 'react';
import { Routes, Route, Navigate } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import { AppSidebarLayout } from '../components/common/AppSidebarLayout';

// Public Entry & Auth
import Login from '../pages/Login';

// Student & Faculty Customer Portal Pages
import Menu from '../pages/Menu';
import Cart from '../pages/Cart';
import Checkout from '../pages/Checkout';
import Orders from '../pages/Orders';
import Profile from '../pages/Profile';
import Ticket from '../pages/Ticket';

// Admin Management Portal Pages
import AdminDashboard from '../admin/AdminDashboard';
import MenuManagement from '../admin/MenuManagement';
import OrderManagement from '../admin/OrderManagement';
import AdminSettings from '../admin/AdminSettings';
import AdminUsers from '../admin/AdminUsers';
import AdminReports from '../admin/AdminReports';

const FullScreenLoader = () => (
  <div className="min-h-screen flex flex-col items-center justify-center bg-[var(--bg-page)] text-[var(--text-primary)] gap-3">
    <div className="w-10 h-10 rounded-full border-4 border-blue-600/20 border-t-blue-600 animate-spin" />
    <p className="text-xs font-bold text-slate-500 dark:text-slate-400">
      Verifying institutional session...
    </p>
  </div>
);

/**
 * Enforces authenticated role-based route protection.
 * Redirects unauthenticated users to Login, and prevents Student/Faculty from
 * accessing Admin routes (and vice-versa).
 */
const ProtectedRoute = ({ allowedRoles, children }) => {
  const { currentUser, isAuthLoading } = useAuth();

  if (isAuthLoading) {
    return <FullScreenLoader />;
  }

  if (!currentUser) {
    return <Navigate to="/" replace />;
  }

  if (allowedRoles && !allowedRoles.includes(currentUser.role)) {
    return (
      <Navigate
        to={currentUser.role === 'ADMIN' ? '/admin/dashboard' : '/menu'}
        replace
      />
    );
  }

  return <AppSidebarLayout>{children}</AppSidebarLayout>;
};

export const AppRoutes = () => {
  const { currentUser, isAuthLoading } = useAuth();

  if (isAuthLoading) {
    return <FullScreenLoader />;
  }

  const defaultHome = currentUser
    ? (currentUser.role === 'ADMIN' ? '/admin/dashboard' : '/menu')
    : '/';

  return (
    <Routes>
      {/* Root / Auth Entry */}
      <Route
        path="/"
        element={
          currentUser ? <Navigate to={defaultHome} replace /> : <Login />
        }
      />

      {/* Student & Faculty Protected Routes */}
      {/* Redirect legacy /home route safely to consolidated Home (Today's Menu) */}
      <Route path="/home" element={<Navigate to="/menu" replace />} />
      <Route
        path="/menu"
        element={
          <ProtectedRoute allowedRoles={['STUDENT', 'FACULTY']}>
            <Menu />
          </ProtectedRoute>
        }
      />
      <Route
        path="/cart"
        element={
          <ProtectedRoute allowedRoles={['STUDENT', 'FACULTY']}>
            <Cart />
          </ProtectedRoute>
        }
      />
      <Route
        path="/checkout"
        element={
          <ProtectedRoute allowedRoles={['STUDENT', 'FACULTY']}>
            <Checkout />
          </ProtectedRoute>
        }
      />
      <Route
        path="/orders"
        element={
          <ProtectedRoute allowedRoles={['STUDENT', 'FACULTY']}>
            <Orders />
          </ProtectedRoute>
        }
      />
      <Route
        path="/orders/track"
        element={
          <ProtectedRoute allowedRoles={['STUDENT', 'FACULTY']}>
            <Orders />
          </ProtectedRoute>
        }
      />
      <Route
        path="/ticket"
        element={
          <ProtectedRoute allowedRoles={['STUDENT', 'FACULTY', 'ADMIN']}>
            <Ticket />
          </ProtectedRoute>
        }
      />
      <Route
        path="/profile"
        element={
          <ProtectedRoute allowedRoles={['STUDENT', 'FACULTY', 'ADMIN']}>
            <Profile />
          </ProtectedRoute>
        }
      />

      {/* Admin Protected Routes */}
      <Route
        path="/admin"
        element={
          <ProtectedRoute allowedRoles={['ADMIN']}>
            <Navigate to="/admin/dashboard" replace />
          </ProtectedRoute>
        }
      />
      <Route
        path="/admin/dashboard"
        element={
          <ProtectedRoute allowedRoles={['ADMIN']}>
            <AdminDashboard />
          </ProtectedRoute>
        }
      />
      <Route
        path="/admin/todays-food"
        element={
          <ProtectedRoute allowedRoles={['ADMIN']}>
            <Navigate to="/admin/menu?tab=stock" replace />
          </ProtectedRoute>
        }
      />
      <Route
        path="/admin/menu"
        element={
          <ProtectedRoute allowedRoles={['ADMIN']}>
            <MenuManagement />
          </ProtectedRoute>
        }
      />
      <Route
        path="/admin/orders"
        element={
          <ProtectedRoute allowedRoles={['ADMIN']}>
            <OrderManagement />
          </ProtectedRoute>
        }
      />
      <Route
        path="/admin/chef-preparation"
        element={
          <ProtectedRoute allowedRoles={['ADMIN']}>
            <Navigate to="/admin/orders?tab=chef" replace />
          </ProtectedRoute>
        }
      />
      <Route
        path="/admin/users"
        element={
          <ProtectedRoute allowedRoles={['ADMIN']}>
            <AdminUsers />
          </ProtectedRoute>
        }
      />
      <Route
        path="/admin/reports"
        element={
          <ProtectedRoute allowedRoles={['ADMIN']}>
            <AdminReports />
          </ProtectedRoute>
        }
      />
      <Route
        path="/admin/settings"
        element={
          <ProtectedRoute allowedRoles={['ADMIN']}>
            <AdminSettings />
          </ProtectedRoute>
        }
      />

      {/* Fallback Redirect */}
      <Route path="*" element={<Navigate to={defaultHome} replace />} />
    </Routes>
  );
};

export default AppRoutes;
