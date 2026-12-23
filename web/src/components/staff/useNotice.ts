import { useCallback, useEffect, useRef, useState } from 'react';
import { ApiError, GENERIC } from '../../lib/staffApi';

/**
 * The success message and the error message of a staff screen. A success
 * message goes away after 6 seconds. A 401 goes to {@code onSignedOut}.
 */
export function useNotice(onSignedOut: (e: ApiError) => void) {
  const [notice, setNotice] = useState('');
  const [error, setError] = useState('');
  const timer = useRef<number | undefined>(undefined);

  useEffect(() => () => window.clearTimeout(timer.current), []);

  const say = useCallback((text: string) => {
    setError('');
    setNotice(text);
    window.clearTimeout(timer.current);
    timer.current = window.setTimeout(() => setNotice(''), 6000);
  }, []);

  const fail = useCallback(
    (e: unknown) => {
      if (e instanceof ApiError && e.status === 401) {
        onSignedOut(e);
        return;
      }
      setNotice('');
      setError(e instanceof ApiError ? e.message : GENERIC);
    },
    [onSignedOut],
  );

  return { notice, error, say, fail };
}
