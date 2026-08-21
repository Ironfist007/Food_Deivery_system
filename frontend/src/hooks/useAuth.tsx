import { useState, useEffect, createContext, useContext, ReactNode } from 'react';
import { authApi } from '../services/api';

interface Address {
  id: number; label: string; street: string; city: string;
  state: string; pincode: string; isDefault: boolean;
}

interface User {
  id: number; name: string; email: string; phone?: string;
  role: string; addresses?: Address[];
}

interface AuthContextType {
  user: User | null;
  token: string | null;
  login: (email: string, password: string) => Promise<void>;
  register: (name: string, email: string, password: string, phone?: string,
             address?: { label?: string; street: string; city: string; state?: string; pincode: string }) => Promise<void>;
  logout: () => void;
  isAuthenticated: boolean;
  refreshUser: () => Promise<void>;
}

const AuthContext = createContext<AuthContextType | null>(null);

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser]   = useState<User | null>(null);
  const [token, setToken] = useState<string | null>(localStorage.getItem('token'));

  useEffect(() => {
    const stored = localStorage.getItem('user');
    if (stored) {
      try { setUser(JSON.parse(stored)); } catch {}
    }
  }, []);

  const persist = (t: string, u: User) => {
    setToken(t); setUser(u);
    localStorage.setItem('token', t);
    localStorage.setItem('user', JSON.stringify(u));
  };

  const login = async (email: string, password: string) => {
    const res = await authApi.login({ email, password });
    const { token: t, user: u } = res.data.data;
    persist(t, u);
  };

  const register = async (name: string, email: string, password: string, phone?: string,
    address?: { label?: string; street: string; city: string; state?: string; pincode: string }) => {
    const res = await authApi.register({ name, email, password, phone, address });
    const { token: t, user: u } = res.data.data;
    persist(t, u);
  };

  const logout = () => {
    setToken(null); setUser(null);
    localStorage.removeItem('token');
    localStorage.removeItem('user');
  };

  const refreshUser = async () => {
    if (!user) return;
    try {
      const res = await authApi.getProfile(user.id);
      const updated = res.data.data;
      setUser(updated);
      localStorage.setItem('user', JSON.stringify(updated));
    } catch {}
  };

  return (
    <AuthContext.Provider value={{ user, token, login, register, logout, isAuthenticated: !!token, refreshUser }}>
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth() {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth must be used within AuthProvider');
  return ctx;
}
