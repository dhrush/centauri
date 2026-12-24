import { useCallback } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
import { api } from '../api';
import { LoadError } from '../components/LoadError';
import { Person } from '../components/Person';
import { Status } from '../components/Status';
import { Warnings } from '../components/Warnings';
import { formatTime } from '../format';
import type { MessageDetail } from '../types';
import { useLoad } from '../useLoad';

function deliveredTime(message: MessageDetail): string {
  if (message.deliveredAt || message.deliveredAtText) {
    return formatTime(message.deliveredAt, message.deliveredAtText);
  }
  return message.status === 'DELIVERED' ? 'Time not recorded' : 'Not delivered';
}

export function MessagePage() {
  const { id = '' } = useParams();
  const navigate = useNavigate();
  const load = useCallback((token: string, signal: AbortSignal) => api.message(token, id, signal), [id]);
  const { result, retry } = useLoad(load);

  return (
    <>
      <button type="button" className="secondary" onClick={() => navigate(-1)}>
        Back
      </button>
      {result.state === 'loading' && <p role="status">Loading message…</p>}
      {result.state === 'error' && (
        // Retrying cannot help with a message that is not there.
        <LoadError message={result.error.message} onRetry={result.error.status === 404 ? undefined : retry} />
      )}
      {result.state === 'ready' && (
        <article>
          <h1>{result.data.subject ?? '(no subject)'}</h1>
          <Warnings codes={result.data.warnings} />
          <dl>
            <dt>From</dt>
            <dd>
              <Person name={result.data.fromName} address={result.data.from} />
            </dd>
            <dt>To</dt>
            <dd>
              <Person name={result.data.toName} address={result.data.to} />
            </dd>
            <dt>Status</dt>
            <dd>
              <Status status={result.data.status} />
            </dd>
            <dt>Sent</dt>
            <dd>{formatTime(result.data.sentAt, result.data.sentAtText)}</dd>
            <dt>Delivered</dt>
            <dd>{deliveredTime(result.data)}</dd>
          </dl>
          {result.data.body === null ? (
            <p className="body missing">No content</p>
          ) : (
            <p className="body">{result.data.body}</p>
          )}
        </article>
      )}
    </>
  );
}
