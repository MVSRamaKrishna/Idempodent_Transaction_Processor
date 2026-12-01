import { Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { DatePipe } from '@angular/common';
import { Observable } from 'rxjs';

import { ApiService } from './api.service';
import {
  ProcessingReport,
  TransactionRequest,
  TransactionStatus,
  TransactionType,
} from './models';

interface SampleRecord {
  requestId: string;
  transactionId: string;
  sequenceNumber: number | null;
  accountId: string;
  transactionType: TransactionType;
  amount: number;
  currency: string;
}

@Component({
  selector: 'app-root',
  imports: [FormsModule, DatePipe],
  templateUrl: './app.html',
  styleUrl: './app.scss',
})
export class App {
  private readonly api = inject(ApiService);

  readonly form: TransactionRequest = {
    transactionId: '',
    sequenceNumber: null,
    accountId: '',
    transactionType: 'CREDIT',
    amount: 0,
    currency: 'USD',
  };

  readonly requestId = signal('');
  readonly receipt = signal('');
  readonly adminToken = signal('');
  readonly faultSpec = signal('TXN-3007:FAIL_AFTER_APPLY*5');

  readonly submitting = signal(false);
  readonly loadingStatus = signal(false);
  readonly loadingReport = signal(false);
  readonly runningSample = signal(false);

  readonly submitMessage = signal('');
  readonly submitError = signal('');
  readonly statusError = signal('');
  readonly reportError = signal('');
  readonly adminMessage = signal('');
  readonly adminError = signal('');

  readonly status = signal<TransactionStatus | null>(null);
  readonly report = signal<ProcessingReport | null>(null);

  readonly statusEntries = computed(() => {
    return this.status()?.history ?? [];
  });

  readonly reportTotals = computed(() => {
    return Object.entries(this.report()?.totals ?? {});
  });

  submit(): void {
    const key = this.requestId().trim();

    if (!key) {
      this.submitError.set('Idempotency-Key is required.');
      return;
    }

    this.submitting.set(true);
    this.submitMessage.set('');
    this.submitError.set('');

    this.api.submit(this.form, key).subscribe({
      next: (response) => {
        this.submitting.set(false);
        this.receipt.set(response.receipt);

        this.submitMessage.set(
          response.status === 'DUPLICATE'
            ? `Duplicate of receipt ${response.duplicateOf ?? response.receipt}.`
            : `Accepted with receipt ${response.receipt}; status ${response.status}.`,
        );

        this.loadStatus(response.receipt);
        this.loadReport();
      },
      error: (error) => {
        this.submitting.set(false);
        this.submitError.set(this.api.readError(error));
      },
    });
  }

  loadStatus(receipt = this.receipt()): void {
    if (!receipt.trim()) {
      this.statusError.set('Enter a receipt.');
      return;
    }

    this.loadingStatus.set(true);
    this.statusError.set('');

    this.api.getStatus(receipt.trim()).subscribe({
      next: (value) => {
        this.loadingStatus.set(false);
        this.status.set(value);
        this.receipt.set(receipt.trim());
      },
      error: (error) => {
        this.loadingStatus.set(false);
        this.status.set(null);
        this.statusError.set(this.api.readError(error));
      },
    });
  }

  loadReport(): void {
    this.loadingReport.set(true);
    this.reportError.set('');

    this.api.getReport().subscribe({
      next: (value) => {
        this.loadingReport.set(false);
        this.report.set(value);
      },
      error: (error) => {
        this.loadingReport.set(false);
        this.reportError.set(this.api.readError(error));
      },
    });
  }

  runSuggestedSample(): void {
    const records: SampleRecord[] = [
      {
        requestId: 'REQ-2',
        transactionId: 'TXN-2002',
        sequenceNumber: 2,
        accountId: 'ACC-201',
        transactionType: 'DEBIT',
        amount: 40,
        currency: 'USD',
      },
      {
        requestId: 'REQ-1',
        transactionId: 'TXN-2001',
        sequenceNumber: 1,
        accountId: 'ACC-201',
        transactionType: 'CREDIT',
        amount: 100,
        currency: 'USD',
      },
      {
        requestId: 'REQ-2-DUP',
        transactionId: 'TXN-2002',
        sequenceNumber: 2,
        accountId: 'ACC-201',
        transactionType: 'DEBIT',
        amount: 40,
        currency: 'USD',
      },
      {
        requestId: 'REQ-3',
        transactionId: 'TXN-2003',
        sequenceNumber: 3,
        accountId: 'ACC-201',
        transactionType: 'CREDIT',
        amount: 25,
        currency: 'USD',
      },
      {
        requestId: 'REQ-4',
        transactionId: 'TXN-2004',
        sequenceNumber: null,
        accountId: 'ACC-202',
        transactionType: 'DEBIT',
        amount: 0,
        currency: 'USD',
      },
      {
        requestId: 'REQ-5',
        transactionId: 'TXN-2005',
        sequenceNumber: 5,
        accountId: 'ACC-203',
        transactionType: 'CREDIT',
        amount: 500,
        currency: 'USD',
      },
    ];

    this.runningSample.set(true);
    this.adminMessage.set('Submitting suggested sample records...');

    let completed = 0;

    for (const record of records) {
      this.api.submit(record, record.requestId).subscribe({
        next: () => this.finishSample(records.length, ++completed),
        error: () => this.finishSample(records.length, ++completed),
      });
    }
  }

  private finishSample(total: number, completed: number): void {
    if (completed === total) {
      this.runningSample.set(false);
      this.adminMessage.set('Sample run complete; check the report.');
      this.loadReport();
    }
  }

  applyFaults(): void {
    this.adminCall(
      () => this.api.setFaults(this.adminToken(), this.faultSpec()),
      `Faults applied: ${this.faultSpec()}`,
    );
  }

  clearFaults(): void {
    this.adminCall(
      () => this.api.clearFaults(this.adminToken()),
      'Faults cleared.',
    );
  }

  replayFailed(): void {
    this.adminCall(
      () => this.api.replayFailed(this.adminToken()),
      (result) => `Replayed ${result.replayed} failed transaction(s).`,
    );
  }

  private adminCall(
    action: () => Observable<unknown>,
    successMessage: string | ((result: any) => string),
  ): void {
    if (!this.adminToken().trim()) {
      this.adminError.set('Admin token is required.');
      return;
    }

    this.adminError.set('');
    this.adminMessage.set('');

    action().subscribe({
      next: (result) => {
        this.adminMessage.set(
          typeof successMessage === 'function'
            ? successMessage(result)
            : successMessage,
        );

        this.loadReport();
      },
      error: (error) => {
        this.adminError.set(this.api.readError(error));
      },
    });
  }
}
