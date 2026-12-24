# Secure Message Exchange: build plan

Read `Candidate_Brief.pdf` first. The brief wins wherever this plan differs.
Work one step at a time. After each step, run the tests, show me the diff and wait for my review.
Seed files go in `seed/users.json` and `seed/messages.json`.

## Stack
Java 21, Spring Boot 3, Maven, H2. React, TypeScript, Vite, Vitest and Testing Library.
One command to run everything (`docker-compose.yml` or a start script).

## Step 1: data model and seed loading
- Trim and lowercase all addresses, in users and messages.
- Hash `devPassword` with BCrypt. Never store or log it in plain text.
- Store message addresses as text, so unknown people can be represented.
- Keep a list of warning codes on each message and return it from the API.
- Loading twice must not create duplicates. Log record IDs and warning codes only.

| Record | Handling |
|---|---|
| m-001, m-003 (same externalId and content) | Load one, keep DELIVERED |
| m-004 (unknown recipient) | Load, warn "recipient not found" |
| m-005 (sent after sender was deactivated) | Load, warn |
| m-006 (test record, status CANCELLED) | Skip, report |
| m-007 (date only, no time zone) | Keep the original text, mark time uncertain, invent nothing |
| m-008 (patient name and SSN in subject) | Mask the SSN in list responses |
| m-011 (null body) | Load; UI shows "no content" |
| m-012 (delivered before sent; extra `org`) | Warn on delivery time; ignore `org` |
| m-013 (unknown sender) | Load, warn "unverified sender" |

## Step 2: login and security
- `POST /auth/login` returns an expiring token. Signing secret comes from the environment or is generated at startup.
- Same error for wrong password, unknown address and deactivated user.
- Check that the user is still ACTIVE on every request, so old tokens stop working.
- H2 console off. CORS limited to the frontend origin.

## Step 3: messages
- `POST /messages` (to, subject, body). Sender comes from the token only; a client `from` has no effect.
- Recipient must be an active user. Validate required fields and lengths, and return errors by field.
- `GET /messages?box=inbox|sent`, newest first.
- `GET /messages/{id}`: only sender or recipient. Not allowed and not found give an identical 404.
- Only the recipient's first fetch sets DELIVERED. Sender views and lists change nothing.
- Status changes use conditional updates (`... WHERE status = 'SENT'`), so fetches and the job cannot overwrite each other.

## Step 4: expiry
- Scheduled job marks SENT messages older than a configurable 72 hours as EXPIRED.
- Inject a `Clock` so tests never wait.
- A recipient fetching an overdue SENT message before the job runs gets it as EXPIRED. It stays readable.

## Step 5: logging
- Never log subject, body, password or token. Check SQL parameter logging and validation error messages too.

## Step 6: frontend
- Login, Inbox, Sent, detail and compose pages.
- Lists show sender or recipient, subject, time and status. Make them easy to scan.
- Show warnings and missing or uncertain data plainly.
- Compose: validation, with server errors next to the field.
- Loading, empty and error states. A 401 returns the user to login.
- Never prefetch message details, because a fetch marks the message delivered.

## Tests that must exist
Backend: failed login; deactivated user and old token; expired token; forbidden message identical to missing;
spoofed sender; first delivery and repeat fetch; expiry just before and just after 72 hours;
seed handling; no message content in logs.
Frontend: failed login; compose form error; expired session returns to login.

## Step 7: documents
- `README.md`: how to run, key decisions, data problems and handling, trade-offs, what is deferred, what next.
- `AI_USAGE.md`: tools and models, where they helped, and at least one instance where I corrected or rejected output, with the reason.
- While working, keep `AI_NOTES.md` with each correction I make. Record only things that really happened.
