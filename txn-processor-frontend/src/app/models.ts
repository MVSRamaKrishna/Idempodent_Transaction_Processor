export type TransactionType = 'CREDIT' | 'DEBIT';

export interface TransactionRequest {
  transactionId: string;
  sequenceNumber?: number | null;
  accountId: string;
  transactionType: TransactionType;
  amount: number;
  currency: string;
}

export interface TransactionStatus {
  receipt: string;
  requestId: string;
  transactionId: string;
  status: string;
  attempts: number;
  error?: string | null;
  history: Array<{
    status: string;
    at: string;
    detail?: string | null;
  }>;
}

export interface ProcessingReport {
  totals: Record<string, number>;
  failures: Array<{
    requestId: string;
    transactionId?: string | null;
    reason: string;
  }>;
  sequenceGaps: string[];
  reconciliation: {
    ok: boolean;
    issues: string[];
  };
  balances: Array<{
    accountId: string;
    balance: string;
  }>;
}

export interface SubmitResponse {
  receipt: string;
  status: string;
  duplicateOf?: string | null;
  location?: string | null;
}
