import React, { createContext, useContext, useEffect, useState, useCallback } from 'react';
import { apiClient, setAuthTokens, getRefreshToken } from '../api/client';
import type { AuthResponse, UserSessionInfo } from '../types/api';

interface AuthContextValue {
  user: UserSessionInfo | null;
  loading: boolean;
  isAdmin: boolean;
  login: (email: string, password: string) => Promise<UserSessionInfo>;
  logout: () => Promise<void>;
  refreshSession: () => Promise<void>;
}

const AuthContext = createContext<AuthContextValue | null>(null);

export const AuthProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const [user, setUser] = useState<UserSessionInfo | null>(null);
  const [loading, setLoading] = useState(true);

  const refreshSession = useCallback(async () => {
    try {
      const res = await apiClient.get<UserSessionInfo>('/auth/me');
      setUser(res.data);
    } catch {
      setUser(null);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    refreshSession();
  }, [refreshSession]);

  const login = async (email: string, password: string): Promise<UserSessionInfo> => {
    const res = await apiClient.post<AuthResponse>('/auth/login', { email, password });
    setAuthTokens(res.data.accessToken, res.data.refreshToken);
    setUser(res.data.user);
    // Intentionally mirror non-authoritative display info in localStorage ONLY to demonstrate
    // Test 8 (Local Storage Manipulation): backend NEVER trusts this data.
    try {
      localStorage.setItem(
        'sp_demo_display_cache',
        JSON.stringify({
          userCode: res.data.user.userCode,
          email: res.data.user.email,
          roles: res.data.user.roles,
          note: 'Tampering with this localStorage item will NEVER alter server-side authorization or pricing.',
        })
      );
    } catch {
      // ignore storage errors
    }
    return res.data.user;
  };

  const logout = async () => {
    try {
      await apiClient.post('/auth/logout', { refreshToken: getRefreshToken() });
    } catch {
      // ignore
    } finally {
      setAuthTokens(null, null);
      setUser(null);
      try {
        localStorage.removeItem('sp_demo_display_cache');
      } catch {
        // ignore
      }
    }
  };

  const isAdmin = Boolean(user?.roles.includes('ADMIN'));

  return (
    <AuthContext.Provider value={{ user, loading, isAdmin, login, logout, refreshSession }}>
      {children}
    </AuthContext.Provider>
  );
};

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth must be used inside AuthProvider');
  return ctx;
}
