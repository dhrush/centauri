import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react';
import { ApiError } from './api';
import type { Session } from './types';

// sessionStorage survives a reload but not closing the tab.
const STORAGE_KEY = 'session';

interface SessionContextValue {
  session: Session | null;
  /** True after a session was ended for the user, so the login page can say why. */
  expired: boolean;
  signIn: (session: Session) => void;
  signOut: () => void;
  /** Ends the session if the error says the token was rejected. */
  handleError: (error: unknown) => void;
}

const SessionContext = createContext<SessionContextValue | null>(null);

function stored(): Session | null {
  try {
    const session = JSON.parse(sessionStorage.getItem(STORAGE_KEY) ?? 'null') as Session | null;
    return session && Date.parse(session.expiresAt) > Date.now() ? session : null;
  } catch {
    return null;
  }
}

export function SessionProvider({ children }: { children: ReactNode }) {
  const [session, setSession] = useState<Session | null>(stored);
  const [expired, setExpired] = useState(false);

  const end = useCallback((wasExpired: boolean) => {
    sessionStorage.removeItem(STORAGE_KEY);
    setSession(null);
    setExpired(wasExpired);
  }, []);

  const signIn = useCallback((next: Session) => {
    sessionStorage.setItem(STORAGE_KEY, JSON.stringify(next));
    setSession(next);
    setExpired(false);
  }, []);

  const signOut = useCallback(() => end(false), [end]);

  const handleError = useCallback(
    (error: unknown) => {
      if (error instanceof ApiError && error.status === 401) end(true);
    },
    [end],
  );

  // Leave the mailbox when the token runs out, even if the user does nothing.
  useEffect(() => {
    if (!session) return;
    const timer = setTimeout(() => end(true), Math.max(0, Date.parse(session.expiresAt) - Date.now()));
    return () => clearTimeout(timer);
  }, [session, end]);

  const value = useMemo(
    () => ({ session, expired, signIn, signOut, handleError }),
    [session, expired, signIn, signOut, handleError],
  );
  return <SessionContext.Provider value={value}>{children}</SessionContext.Provider>;
}

export function useSession(): SessionContextValue {
  const value = useContext(SessionContext);
  if (!value) throw new Error('useSession needs a SessionProvider');
  return value;
}
