import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { describe, expect, it, vi } from 'vitest';
import { App } from '../App';
import { SessionProvider } from '../session';
import type { MessageSummary } from '../types';

const json = (body: unknown, status = 200) => new Response(JSON.stringify(body), { status });

/** Answers each call with the next response and records what was asked for. */
function server(...responses: Response[]) {
  const fetch = vi.fn(async (_url: string, _init?: RequestInit) => responses.shift() ?? json({}, 500));
  vi.stubGlobal('fetch', fetch);
  return fetch;
}

function signedIn() {
  sessionStorage.setItem(
    'session',
    JSON.stringify({
      token: 'test-token',
      expiresAt: new Date(Date.now() + 3_600_000).toISOString(),
      address: 'bob@riverside.direct.example',
      displayName: 'Bob Baker',
    }),
  );
}

function open(path: string) {
  render(
    <MemoryRouter initialEntries={[path]}>
      <SessionProvider>
        <App />
      </SessionProvider>
    </MemoryRouter>,
  );
}

const incomplete: MessageSummary = {
  id: 7,
  from: 'referrals@clinic.other.example',
  fromName: null,
  to: 'bob@riverside.direct.example',
  toName: 'Bob Baker',
  subject: 'Discharge summary',
  status: 'DELIVERED',
  sentAt: null,
  sentAtText: '2026-11-15',
  timeUncertain: true,
  warnings: ['TIME_UNCERTAIN', 'UNVERIFIED_SENDER'],
};

describe('sign in', () => {
  it('shows why a login failed and stays on the form', async () => {
    server(json({ message: 'Invalid address or password', fields: {} }, 401));
    open('/login');

    await userEvent.type(screen.getByLabelText('Address'), 'bob@riverside.direct.example');
    await userEvent.type(screen.getByLabelText('Password'), 'wrong');
    await userEvent.click(screen.getByRole('button', { name: 'Sign in' }));

    expect(await screen.findByRole('alert')).toHaveTextContent('Invalid address or password');
    expect(screen.getByRole('button', { name: 'Sign in' })).toBeEnabled();
    expect(screen.queryByText(/session has ended/)).not.toBeInTheDocument();
  });

  it('returns to login when the server rejects the token', async () => {
    signedIn();
    server(new Response(null, { status: 401 }));
    open('/inbox');

    expect(await screen.findByText('Your session has ended. Sign in again.')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Sign in' })).toBeInTheDocument();
    expect(sessionStorage.getItem('session')).toBeNull();
  });
});

describe('compose', () => {
  it('validates before sending anything', async () => {
    signedIn();
    const fetch = server();
    open('/compose');

    await userEvent.click(screen.getByRole('button', { name: 'Send' }));

    expect(screen.getByLabelText('To')).toHaveAccessibleDescription('This field is required');
    expect(screen.getByLabelText('Subject')).toHaveAccessibleDescription('This field is required');
    expect(screen.getByLabelText('Message')).toHaveAccessibleDescription('This field is required');
    expect(fetch).not.toHaveBeenCalled();
  });

  it('puts a server error next to its field and keeps what was typed', async () => {
    signedIn();
    server(json({ message: 'Invalid request', fields: { to: 'is not an active user' } }, 400));
    open('/compose');

    await userEvent.type(screen.getByLabelText('To'), 'carol@riverside.direct.example');
    await userEvent.type(screen.getByLabelText('Subject'), 'Hello');
    await userEvent.type(screen.getByLabelText('Message'), 'Text');
    await userEvent.click(screen.getByRole('button', { name: 'Send' }));

    await screen.findByRole('alert');
    expect(screen.getByLabelText('To')).toHaveAccessibleDescription('is not an active user');
    expect(screen.getByLabelText('Subject')).not.toHaveAccessibleDescription();
    expect(screen.getByLabelText('Message')).toHaveValue('Text');
  });
});

describe('mailbox', () => {
  it('says what is uncertain and fetches no message until one is opened', async () => {
    signedIn();
    const fetch = server(json([incomplete]), json({ ...incomplete, body: null, deliveredAt: null, deliveredAtText: null }));
    open('/inbox');

    const link = await screen.findByRole('link', { name: 'Discharge summary' });
    expect(screen.getByText('2026-11-15 (as recorded; exact time unknown)')).toBeInTheDocument();
    expect(screen.getByText('Unverified sender')).toBeInTheDocument();
    expect(screen.getByText('No matching name')).toBeInTheDocument();
    await userEvent.hover(link);
    expect(fetch).toHaveBeenCalledTimes(1);

    await userEvent.click(link);

    expect(await screen.findByText('No content')).toBeInTheDocument();
    expect(fetch).toHaveBeenCalledTimes(2);
    expect(fetch.mock.calls[1]?.[0]).toMatch(/\/messages\/7$/);
  });

  it('says when a box is empty', async () => {
    signedIn();
    server(json([]));
    open('/sent');

    expect(await screen.findByText('You have not sent any messages.')).toBeInTheDocument();
  });
});
