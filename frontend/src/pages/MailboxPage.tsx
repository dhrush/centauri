import { useCallback } from 'react';
import { Link, useLocation } from 'react-router-dom';
import { api } from '../api';
import { LoadError } from '../components/LoadError';
import { Person } from '../components/Person';
import { Status } from '../components/Status';
import { Warnings } from '../components/Warnings';
import { formatTime } from '../format';
import type { Box } from '../types';
import { useLoad } from '../useLoad';

export function MailboxPage({ box }: { box: Box }) {
  const load = useCallback((token: string, signal: AbortSignal) => api.list(token, box, signal), [box]);
  const { result, retry } = useLoad(load);
  const justSent = (useLocation().state as { sent?: boolean } | null)?.sent;
  const inbox = box === 'inbox';

  return (
    <>
      <div className="heading">
        <h1>{inbox ? 'Inbox' : 'Sent'}</h1>
        <button type="button" className="secondary" onClick={retry}>
          Refresh
        </button>
      </div>
      {justSent && (
        <p className="notice success" role="status">
          Message sent.
        </p>
      )}
      {result.state === 'loading' && <p role="status">Loading messages…</p>}
      {result.state === 'error' && <LoadError message={result.error.message} onRetry={retry} />}
      {result.state === 'ready' && result.data.length === 0 && (
        <p className="notice">{inbox ? 'Your inbox is empty.' : 'You have not sent any messages.'}</p>
      )}
      {result.state === 'ready' && result.data.length > 0 && (
        <table>
          <thead>
            <tr>
              <th>{inbox ? 'From' : 'To'}</th>
              <th>Subject</th>
              <th>Sent</th>
              <th>Status</th>
            </tr>
          </thead>
          <tbody>
            {result.data.map((message) => (
              <tr key={message.id}>
                <td>
                  {inbox ? (
                    <Person name={message.fromName} address={message.from} />
                  ) : (
                    <Person name={message.toName} address={message.to} />
                  )}
                </td>
                <td>
                  {/* A plain link: nothing is fetched until it is followed. */}
                  <Link to={`/messages/${message.id}`}>{message.subject ?? '(no subject)'}</Link>
                  <Warnings codes={message.warnings} />
                </td>
                <td>{formatTime(message.sentAt, message.sentAtText)}</td>
                <td>
                  <Status status={message.status} />
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
    </>
  );
}
