import React, { createContext, useContext, useState, useEffect, useCallback } from 'react';
import {
  authAPI,
  setAuthToken,
  getAuthToken,
  clearAuthToken,
  getRememberMePreference
} from '../services/api';

const AuthContext = createContext();

/**
 * Normalizes backend UserDto so both backend property names (fullName)
 * and existing frontend property names (name, adminId) work seamlessly.
 */
function normalizeUser(userDto) {
  if (!userDto) return null;
  const role = String(userDto.role || 'STUDENT').toUpperCase();
  return {
    ...userDto,
    id: userDto.id,
    name: userDto.fullName || userDto.name || 'Campus Member',
    fullName: userDto.fullName || userDto.name || 'Campus Member',
    registrationId: userDto.registrationId,
    adminId: role === 'ADMIN' ? userDto.registrationId : undefined,
    email: userDto.email || '',
    role,
    department: userDto.department || '',
    phone: userDto.phone || '',
    active: userDto.active !== false
  };
}

export const AuthProvider = ({ children }) => {
  const [currentUser, setCurrentUser] = useState(null);
  const [isAuthLoading, setIsAuthLoading] = useState(true);

  const clearLocalLegacySession = () => {
    try {
      localStorage.removeItem('pec_canteen_active_user');
      localStorage.removeItem('pec_jwt_token');
    } catch (e) {
      // Ignore storage errors
    }
  };

  /**
   * Hydrates the authenticated session from GET /api/auth/me on startup.
   */
  const hydrateSession = useCallback(async () => {
    clearLocalLegacySession();
    const token = getAuthToken();
    if (!token) {
      setCurrentUser(null);
      setIsAuthLoading(false);
      return;
    }

    try {
      const userDto = await authAPI.getMe();
      setCurrentUser(normalizeUser(userDto));
    } catch (err) {
      clearAuthToken();
      setCurrentUser(null);
    } finally {
      setIsAuthLoading(false);
    }
  }, []);

  useEffect(() => {
    hydrateSession();
  }, [hydrateSession]);

  /**
   * Auto-clear session when any backend request receives HTTP 401 Unauthorized.
   */
  useEffect(() => {
    const handleUnauthorized = () => {
      clearAuthToken();
      setCurrentUser(null);
      setIsAuthLoading(false);
    };
    window.addEventListener('auth:unauthorized', handleUnauthorized);
    return () => window.removeEventListener('auth:unauthorized', handleUnauthorized);
  }, []);

  /**
   * Authenticates Student or Faculty accounts via POST /api/auth/login.
   */
  const loginStudentOrFaculty = async (registrationId, password, rememberMe = getRememberMePreference()) => {
    const trimmedId = (registrationId || '').trim().toUpperCase();
    if (!trimmedId || !password) {
      return { success: false, message: 'Please enter both Registration ID and Password.' };
    }

    try {
      const authRes = await authAPI.login(trimmedId, password);
      const user = normalizeUser(authRes?.user);

      if (!authRes?.token || !user) {
        return { success: false, message: 'Unexpected response from authentication server.' };
      }

      if (user.role === 'ADMIN') {
        clearAuthToken();
        return {
          success: false,
          message: 'Administrator accounts must sign in using the Admin Canteen Desk tab.'
        };
      }

      setAuthToken(authRes.token, rememberMe);
      setCurrentUser(user);
      return { success: true, user };
    } catch (err) {
      clearAuthToken();
      return {
        success: false,
        message: err?.message || 'Invalid Registration ID or Password.'
      };
    }
  };

  /**
   * Authenticates Admin account via POST /api/auth/admin/login.
   */
  const loginAdmin = async (adminId, password, rememberMe = getRememberMePreference()) => {
    const trimmedId = (adminId || '').trim().toUpperCase();
    if (!trimmedId || !password) {
      return { success: false, message: 'Please enter Admin ID and Password.' };
    }

    try {
      const authRes = await authAPI.adminLogin(trimmedId, password);
      const user = normalizeUser(authRes?.user);

      if (!authRes?.token || !user || user.role !== 'ADMIN') {
        clearAuthToken();
        return { success: false, message: 'Access denied. Valid Administrator credentials required.' };
      }

      setAuthToken(authRes.token, rememberMe);
      setCurrentUser(user);
      return { success: true, user };
    } catch (err) {
      clearAuthToken();
      return {
        success: false,
        message: err?.message || 'Invalid Admin ID or Password.'
      };
    }
  };

  /**
   * Instant 1-Click Evaluation signing into real backend seeded test accounts.
   */
  const demoLogin = async (roleType, rememberMe = true) => {
    if (roleType === 'student') {
      return loginStudentOrFaculty('23A91A0501', 'student123', rememberMe);
    }
    if (roleType === 'faculty') {
      return loginStudentOrFaculty('FAC1024', 'faculty123', rememberMe);
    }
    if (roleType === 'admin') {
      return loginAdmin('ADMIN001', 'admin123', rememberMe);
    }
    return { success: false, message: 'Unknown evaluation role.' };
  };

  /**
   * Logs out from backend (best effort) and clears client JWT & user session.
   */
  const logout = async () => {
    try {
      if (getAuthToken()) {
        await authAPI.logout();
      }
    } catch (e) {
      // Stateless cleanup proceeds even if server unreachable
    } finally {
      clearAuthToken();
      clearLocalLegacySession();
      setCurrentUser(null);
    }
  };

  const refreshUser = async () => {
    const token = getAuthToken();
    if (!token) return null;
    const userDto = await authAPI.getMe();
    const normalized = normalizeUser(userDto);
    setCurrentUser(normalized);
    return normalized;
  };

  return (
    <AuthContext.Provider
      value={{
        currentUser,
        isAuthenticated: !!currentUser,
        isAuthLoading,
        isAdmin: currentUser?.role === 'ADMIN',
        isCustomer: currentUser?.role === 'STUDENT' || currentUser?.role === 'FACULTY',
        loginStudentOrFaculty,
        loginAdmin,
        demoLogin,
        logout,
        refreshUser
      }}
    >
      {children}
    </AuthContext.Provider>
  );
};

export const useAuth = () => useContext(AuthContext);

export default AuthContext;
