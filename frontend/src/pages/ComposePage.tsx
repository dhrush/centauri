import { useState, type FormEvent } from 'react';
import { useNavigate } from 'react-router-dom';
import { api, ApiError } from '../api';
import { Field } from '../components/Field';
import { useSession } from '../session';

// The same limits the server enforces.
const LIMITS = { to: 255, subject: 512, body: 4000 } as const;
type Name = keyof typeof LIMITS;

function validate(values: Record<Name, string>): Partial<Record<Name, string>> {
  const errors: Partial<Record<Name, string>> = {};
  for (const name of Object.keys(LIMITS) as Name[]) {
    if (!values[name].trim()) errors[name] = 'This field is required';
    else if (values[name].length > LIMITS[name]) errors[name] = `Use ${LIMITS[name]} characters or fewer`;
  }
  return errors;
}

export function ComposePage() {
  const { session, handleError } = useSession();
  const navigate = useNavigate();
  const [values, setValues] = useState<Record<Name, string>>({ to: '', subject: '', body: '' });
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [failure, setFailure] = useState('');
  const [busy, setBusy] = useState(false);

  function change(name: Name, value: string) {
    setValues((current) => ({ ...current, [name]: value }));
    setErrors(({ [name]: _cleared, ...rest }) => rest);
  }

  async function submit(event: FormEvent) {
    event.preventDefault();
    if (!session) return;
    const found = validate(values);
    setErrors(found);
    setFailure('');
    if (Object.keys(found).length > 0) return;

    setBusy(true);
    try {
      await api.send(session.token, values);
      navigate('/sent', { state: { sent: true } });
    } catch (error) {
      handleError(error);
      const known = error instanceof ApiError ? error : null;
      setErrors(known?.fields ?? {});
      setFailure(known?.message ?? 'Something went wrong.');
      setBusy(false);
    }
  }

  return (
    <>
      <h1>New message</h1>
      {failure && (
        <p className="notice error" role="alert">
          {failure}
        </p>
      )}
      <form onSubmit={submit} noValidate>
        <Field id="to" label="To" error={errors.to}>
          {(props) => <input {...props} type="email" value={values.to} onChange={(e) => change('to', e.target.value)} />}
        </Field>
        <Field id="subject" label="Subject" error={errors.subject}>
          {(props) => <input {...props} value={values.subject} onChange={(e) => change('subject', e.target.value)} />}
        </Field>
        <Field id="body" label="Message" error={errors.body}>
          {(props) => (
            <textarea {...props} rows={10} value={values.body} onChange={(e) => change('body', e.target.value)} />
          )}
        </Field>
        <button type="submit" disabled={busy}>
          {busy ? 'Sending…' : 'Send'}
        </button>
      </form>
    </>
  );
}
