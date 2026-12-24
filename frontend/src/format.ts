import type { WarningCode } from './types';

const dateTime = new Intl.DateTimeFormat(undefined, {
  year: 'numeric',
  month: 'short',
  day: 'numeric',
  hour: '2-digit',
  minute: '2-digit',
  timeZoneName: 'short',
});

/**
 * A time the server could not interpret is shown exactly as recorded and labelled as such; it is never
 * converted or completed.
 */
export function formatTime(instant: string | null, recorded: string | null): string {
  if (instant) return dateTime.format(new Date(instant));
  if (recorded) return `${recorded} (as recorded; exact time unknown)`;
  return 'Time not recorded';
}

export const WARNINGS: Record<WarningCode, string> = {
  TIME_UNCERTAIN: 'Time is uncertain',
  DELIVERY_BEFORE_SENT: 'Delivery time is earlier than sent time',
  RECIPIENT_NOT_FOUND: 'Recipient not found',
  UNVERIFIED_SENDER: 'Unverified sender',
  SENDER_DEACTIVATED: 'Sent after the sender was deactivated',
  SENDER_DEACTIVATION_TIMING_UNKNOWN: 'Sender is deactivated; may have been sent afterwards',
  SSN_IN_SUBJECT: 'Subject contains a Social Security number',
  CONFLICTING_EXTERNAL_ID: 'Another message has the same external ID but different content',
  MISSING_EXTERNAL_ID: 'No external ID',
};
