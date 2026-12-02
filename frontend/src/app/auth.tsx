import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useState,
  type ReactNode,
} from 'react';
import { Navigate, useLocation } from 'react-router';

import {
  api,
  clearCredentials,
  loadCredentials,
  saveCredentials,
  throwIfError,
  type Credentials,
} from '@/app/api/client';
import type { components } from '@/app/api/schema';

export type Role = 'MAKER' | 'CHECKER_N1' | 'CHECKER_N2' | 'COMPLIANCE' | 'OPERATIONS';
export type Me = components['schemas']['Me'];

type AuthContextValue = {
  user: Me | null;
  loading: boolean;
  login: (credentials: Credentials) => Promise<Me>;
  logout: () => void;
  hasAnyRole: (...roles: Role[]) => boolean;
};

const AuthContext = createContext<AuthContextValue | null>(null);

async function fetchMe(): Promise<Me> {
  return throwIfError(await api.GET('/api/me'));
}

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<Me | null>(null);
  const [loading, setLoading] = useState(() => loadCredentials() !== null);

  useEffect(() => {
    if (!loadCredentials()) {
      setLoading(false);
      return;
    }
    let cancelled = false;
    void fetchMe()
      .then((me) => {
        if (!cancelled) {
          setUser(me);
        }
      })
      .catch(() => {
        clearCredentials();
        if (!cancelled) {
          setUser(null);
        }
      })
      .finally(() => {
        if (!cancelled) {
          setLoading(false);
        }
      });
    return () => {
      cancelled = true;
    };
  }, []);

  const login = useCallback(async (credentials: Credentials) => {
    saveCredentials(credentials);
    try {
      const me = await fetchMe();
      setUser(me);
      return me;
    } catch (error) {
      clearCredentials();
      setUser(null);
      throw error;
    }
  }, []);

  const logout = useCallback(() => {
    clearCredentials();
    setUser(null);
  }, []);

  const hasAnyRole = useCallback(
    (...roles: Role[]) => roles.some((role) => user?.roles?.includes(role)),
    [user],
  );

  const value = useMemo(
    () => ({ user, loading, login, logout, hasAnyRole }),
    [user, loading, login, logout, hasAnyRole],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthContextValue {
  const value = useContext(AuthContext);
  if (!value) {
    throw new Error('useAuth doit être utilisé dans AuthProvider');
  }
  return value;
}

export function RequireAuth({ children }: { children: ReactNode }) {
  const { user, loading } = useAuth();
  const location = useLocation();

  if (loading) {
    return <p className="p-8 text-slate-600">Chargement de la session…</p>;
  }
  if (!user) {
    return <Navigate to="/" replace state={{ from: location.pathname }} />;
  }
  return children;
}

export function RequireRole({
  roles,
  children,
}: {
  roles: Role[];
  children: ReactNode;
}) {
  const { hasAnyRole, loading } = useAuth();
  if (loading) {
    return <p className="p-8 text-slate-600">Chargement de la session…</p>;
  }
  if (!hasAnyRole(...roles)) {
    return <Navigate to="/dashboard" replace />;
  }
  return children;
}

export const DEMO_USERS: Array<{
  username: string;
  password: string;
  label: string;
  roles: Role[];
}> = [
  { username: 'aissatou', password: 'kora', label: 'Aïssatou Diop', roles: ['MAKER'] },
  { username: 'kofi', password: 'kora', label: 'Kofi Mensah', roles: ['MAKER'] },
  { username: 'moussa', password: 'kora', label: 'Moussa Ba', roles: ['CHECKER_N1'] },
  {
    username: 'fatou',
    password: 'kora',
    label: 'Fatou Ndiaye',
    roles: ['CHECKER_N1', 'CHECKER_N2'],
  },
  { username: 'ibrahima', password: 'kora', label: 'Ibrahima Sarr', roles: ['COMPLIANCE'] },
  { username: 'mamadou', password: 'kora', label: 'Mamadou Fall', roles: ['OPERATIONS'] },
];
