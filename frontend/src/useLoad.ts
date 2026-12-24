import { useCallback, useEffect, useState } from 'react';
import { ApiError } from './api';
import { useSession } from './session';

export type Loaded<T> =
  | { state: 'loading' }
  | { state: 'error'; error: ApiError }
  | { state: 'ready'; data: T };

/** Runs an authenticated request on mount and whenever `load` changes. */
export function useLoad<T>(load: (token: string, signal: AbortSignal) => Promise<T>) {
  const { session, handleError } = useSession();
  const token = session?.token;
  const [result, setResult] = useState<Loaded<T>>({ state: 'loading' });
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    if (!token) return;
    const controller = new AbortController();
    setResult({ state: 'loading' });
    load(token, controller.signal).then(
      (data) => {
        if (!controller.signal.aborted) setResult({ state: 'ready', data });
      },
      (error: unknown) => {
        if (controller.signal.aborted) return;
        handleError(error);
        setResult({
          state: 'error',
          error: error instanceof ApiError ? error : new ApiError(0, 'Something went wrong.'),
        });
      },
    );
    return () => controller.abort();
  }, [token, load, attempt, handleError]);

  const retry = useCallback(() => setAttempt((n) => n + 1), []);
  return { result, retry };
}
