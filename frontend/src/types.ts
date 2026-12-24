export type MessageStatus = 'SENT' | 'DELIVERED' | 'EXPIRED' | 'CANCELLED';

export type WarningCode =
  | 'TIME_UNCERTAIN'
  | 'DELIVERY_BEFORE_SENT'
  | 'RECIPIENT_NOT_FOUND'
  | 'UNVERIFIED_SENDER'
  | 'SENDER_DEACTIVATED'
  | 'SENDER_DEACTIVATION_TIMING_UNKNOWN'
  | 'SSN_IN_SUBJECT'
  | 'CONFLICTING_EXTERNAL_ID'
  | 'MISSING_EXTERNAL_ID';

export interface MessageSummary {
  id: number;
  from: string | null;
  fromName: string | null;
  to: string | null;
  toName: string | null;
  subject: string | null;
  status: MessageStatus;
  sentAt: string | null;
  sentAtText: string | null;
  timeUncertain: boolean;
  warnings: WarningCode[];
}

export interface MessageDetail extends MessageSummary {
  body: string | null;
  deliveredAt: string | null;
  deliveredAtText: string | null;
}

export interface Session {
  token: string;
  expiresAt: string;
  address: string;
  displayName: string | null;
}

export type Box = 'inbox' | 'sent';
