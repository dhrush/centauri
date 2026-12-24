import type { MessageStatus } from '../types';

const LABELS: Record<MessageStatus, string> = {
  SENT: 'Sent, not opened',
  DELIVERED: 'Delivered',
  EXPIRED: 'Expired',
  CANCELLED: 'Cancelled',
};

export function Status({ status }: { status: MessageStatus }) {
  return <span className={`status status-${status.toLowerCase()}`}>{LABELS[status]}</span>;
}
