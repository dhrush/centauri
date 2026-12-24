# Secure Message Exchange

Users in two organizations exchange secure messages. Java 21 and Spring Boot 3 API, React and TypeScript web app, H2 database.

## Run it

```
docker compose up --build
```

Open <http://localhost:5173>. Use `localhost`, not `127.0.0.1`: the API accepts only that origin. The first build needs internet access. Ports are bound to your own machine only, because the seed passwords are for development.

**Log in** with an `address` and `devPassword` from [seed/users.json](seed/users.json), for example `bob@riverside.direct.example` or `erin@lakeside.direct.example`. `carol@riverside.direct.example` is deactivated and cannot log in.

The seeded messages have fixed dates, so those still SENT expire at startup. Send a new message to see SENT become DELIVERED.

<details>
<summary>Run without Docker, and run the tests</summary>

Needs Java 21, Maven and Node 24.

```
cd backend && mvn spring-boot:run     # API on :8080
cd frontend && npm ci && npm run dev  # web app on :5173
```

```
cd backend && mvn test    # 32 tests
cd frontend && npm test   # 6 tests
```

The Docker build does not run the tests.
</details>

| Setting | Default | Purpose |
|---|---|---|
| `APP_AUTH_SECRET` | random at each start | Token signing key, at least 32 bytes |
| `APP_EXPIRY_AFTER` | `PT72H` | Age at which a SENT message expires |

## API

| Endpoint | Purpose |
|---|---|
| `POST /auth/login` | `address`, `password`; returns a token |
| `POST /messages` | `to`, `subject`, `body`; the sender is the signed-in user |
| `GET /messages?box=inbox\|sent` | List, newest first |
| `GET /messages/{id}` | One message; the recipient's first fetch marks it DELIVERED |

All but login need `Authorization: Bearer <token>`.

## Architecture

The diagrams are editable: open them with the draw.io extension.

### Both apps together

![Sequence of calls between the user, web container, React app, API and database](docs/diagrams/integration.drawio.svg)

### Backend

Layered packages under `com.centauri.securemessage`: `controller`, `service`, `repository`, `entity`, `dto`, `exception`, `config`, `job`, `seed`, `filter`, `util`.

![Backend layers from the HTTP request down to the database](docs/diagrams/backend.drawio.svg)

### Frontend

Pages in `pages/`, shared pieces in `components/`, one API client (`api.ts`) and one session context (`session.tsx`).

![Frontend routes, pages, hooks and API client](docs/diagrams/frontend.drawio.svg)

## Key decisions

**Access and identity**
- The sender comes from the token. There is no `from` field to spoof.
- A message you may not see returns exactly the same 404 as one that does not exist.
- The user must still be ACTIVE on every request, so deactivation cuts off existing tokens.
- Wrong password, unknown address and deactivated user get the same error, after the same password check.
- Passwords are stored as BCrypt hashes. Tokens are signed (HS256) and last one hour.

**Message status**
- Status changes are conditional updates (`... WHERE status = 'SENT'`), so a fetch and the expiry job cannot overwrite each other.
- A message expires when it is *older than* 72 hours. A recipient who opens an overdue one before the job runs gets it as EXPIRED, still readable.
- Lists and the sender's own views never change status. The web app fetches a message only when it is opened.
- The 72-hour rule is tested by moving an injected clock, so the test does not wait for time to pass.

**Sensitive content**
- Message content, passwords and tokens are kept out of logs, including with debug logging on. The loggers that would print them are held down, and a test runs with TRACE logging to check.
- Unhandled errors log the type and stack only, because messages can quote SQL values.
- Login and input errors never repeat the values that were sent.
- SSNs in subjects are masked in lists.

## Problems found in the data

Nothing missing is guessed or filled in. Problems that affect what a message means are flagged or skipped; the only unflagged changes are tidying address case and spaces, merging an identical copy and ignoring an unexpected field. Flags are warning codes returned by the API and shown in the web app.

| Record | Problem | Handling |
|---|---|---|
| m-001, m-003 | Same external ID and content, different status | One loaded, keeping DELIVERED, whatever the file order |
| m-004 | Recipient does not exist | Loaded, "recipient not found" |
| m-005 | Sent after the sender was deactivated | Loaded, flagged |
| m-006 | Test record, CANCELLED | Skipped and reported in the log |
| m-007 | Date without time, and time without zone | Original text kept and shown as recorded; listed last |
| m-008 | Patient name and SSN in the subject | Flagged; SSN masked in lists. The name is not masked |
| m-010, u-4 | Mixed case and surrounding spaces in addresses | Trimmed and lowercased |
| m-011 | No body | Loaded; shown as "No content" |
| m-012 | Delivered before it was sent | Loaded, flagged |
| m-012 | Unexpected `org` field, naming the recipient's organization | Ignored; organization comes from the user records |
| m-013 | Sender from outside both organizations | Loaded, "unverified sender" |
| u-2 | Deactivated user | Cannot log in or receive new messages |
| Older SENT messages | Fixed dates, already more than 72 hours old | Expired at startup, like any other message |
| users.json | Plain-text passwords | Hashed on load, never logged |

The loader also handles cases the current files do not contain: different messages sharing an external ID are both kept and flagged; records with unusable fields are skipped without stopping startup; a user with no password cannot log in.

## Assumptions

- `deactivatedAt` is a date only. A message sent that same day, or with no usable date, is flagged "may have been sent afterwards".
- A SENT message with no usable sent time never expires, because its age is unknown.
- You cannot send to yourself. Unknown and deactivated recipients get the same error.
- Limits: recipient 255, subject 512, body 4000 characters.

## Trade-offs under the time limit

- **In-memory database.** Data is reset on every restart.
- **Token in `sessionStorage`.** It survives a reload, but any script injected into the page could read it.
- **SSN detection** recognises only the `123-45-6789` form. The detail view shows the full subject to sender and recipient.
- **Messages are tied to addresses, not user ids.** If an address were reassigned, its new owner would see the old mail.
- **Log safety has limits.** Someone who turns up a held-down logger by name can still expose content, and the test covers only the requests it makes.
- **No paging.** Fine for this data size.
- A draft is lost if the session ends while you are writing it.

## What I would change with more time

None of these is built. In the order I would do them:

1. Rate limiting and lockout on login. There is none today.
2. A persistent database with schema migrations, and ownership by user id.
3. An audit trail of who read which message.
4. Token refresh and server-side logout, with the token in an HttpOnly cookie.
5. TLS, and a secrets store for the signing key.
6. Automated end-to-end tests, CI and a Maven wrapper.
