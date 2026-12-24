import { Navigate, NavLink, Route, Routes } from 'react-router-dom';
import { ComposePage } from './pages/ComposePage';
import { LoginPage } from './pages/LoginPage';
import { MailboxPage } from './pages/MailboxPage';
import { MessagePage } from './pages/MessagePage';
import { useSession } from './session';

export function App() {
  const { session, signOut } = useSession();

  if (!session) {
    return (
      <Routes>
        <Route path="/login" element={<LoginPage />} />
        <Route path="*" element={<Navigate to="/login" replace />} />
      </Routes>
    );
  }

  return (
    <>
      <header>
        <nav>
          <NavLink to="/inbox">Inbox</NavLink>
          <NavLink to="/sent">Sent</NavLink>
          <NavLink to="/compose">New message</NavLink>
        </nav>
        <span>{session.displayName ?? session.address}</span>
        <button type="button" className="secondary" onClick={signOut}>
          Sign out
        </button>
      </header>
      <main>
        <Routes>
          {/* Keys stop one box's rows showing under the other's heading. */}
          <Route path="/inbox" element={<MailboxPage key="inbox" box="inbox" />} />
          <Route path="/sent" element={<MailboxPage key="sent" box="sent" />} />
          <Route path="/messages/:id" element={<MessagePage />} />
          <Route path="/compose" element={<ComposePage />} />
          <Route path="*" element={<Navigate to="/inbox" replace />} />
        </Routes>
      </main>
    </>
  );
}
