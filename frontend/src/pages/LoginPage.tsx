import { useState, type FormEvent } from 'react';
import { api, ApiError } from '../api';
import { Field } from '../components/Field';
import { useSession } from '../session';

export function LoginPage() {
  const { expired, signIn } = useSession();
  const [address, setAddress] = useState('');
  const [password, setPassword] = useState('');
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [failure, setFailure] = useState('');
  const [busy, setBusy] = useState(false);

  async function submit(event: FormEvent) {
    event.preventDefault();
    const missing: Record<string, string> = {};
    if (!address.trim()) missing.address = 'Enter your address';
    if (!password) missing.password = 'Enter your password';
    setErrors(missing);
    setFailure('');
    if (Object.keys(missing).length > 0) return;

    setBusy(true);
    try {
      signIn(await api.login(address.trim(), password));
    } catch (error) {
      if (error instanceof ApiError) {
        setErrors(error.fields);
        setFailure(error.message);
      } else {
        setFailure('Something went wrong.');
      }
      setBusy(false);
    }
  }

  return (
    <main className="narrow">
      <h1>Secure Message Exchange</h1>
      {expired && (
        <p className="notice" role="status">
          Your session has ended. Sign in again.
        </p>
      )}
      {failure && (
        <p className="notice error" role="alert">
          {failure}
        </p>
      )}
      <form onSubmit={submit} noValidate>
        <Field id="address" label="Address" error={errors.address}>
          {(props) => (
            <input {...props} type="email" autoComplete="username" value={address}
              onChange={(e) => setAddress(e.target.value)} />
          )}
        </Field>
        <Field id="password" label="Password" error={errors.password}>
          {(props) => (
            <input {...props} type="password" autoComplete="current-password" value={password}
              onChange={(e) => setPassword(e.target.value)} />
          )}
        </Field>
        <button type="submit" disabled={busy}>
          {busy ? 'Signing in…' : 'Sign in'}
        </button>
      </form>
    </main>
  );
}
