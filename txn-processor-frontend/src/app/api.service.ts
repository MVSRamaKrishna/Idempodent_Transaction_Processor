import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Observable, map } from 'rxjs';

import {
  ProcessingReport,
  SubmitResponse,
  TransactionRequest,
  TransactionStatus
} from './models';

@Injectable({
  providedIn: 'root'
})
export class ApiService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = '/api';

  submit(
    request: TransactionRequest,
    idempotencyKey: string
  ): Observable<SubmitResponse> {
    return this.http
      .post<SubmitResponse>(
        `${this.baseUrl}/transactions`,
        request,
        {
          headers: {
            'Idempotency-Key': idempotencyKey
          },
          observe: 'response'
        }
      )
      .pipe(
        map((response) => ({
          receipt: response.body?.receipt ?? idempotencyKey,
          status: response.body?.status ?? 'UNKNOWN',
          duplicateOf: response.body?.duplicateOf ?? null,
          location: response.headers.get('Location')
        }))
      );
  }

  getStatus(receipt: string): Observable<TransactionStatus> {
    return this.http.get<TransactionStatus>(
      `${this.baseUrl}/transactions/${encodeURIComponent(receipt)}`
    );
  }

  getReport(): Observable<ProcessingReport> {
    return this.http.get<ProcessingReport>(
      `${this.baseUrl}/report`
    );
  }

  replayFailed(adminToken: string): Observable<{ replayed: number }> {
    return this.http.post<{ replayed: number }>(
      `${this.baseUrl}/admin/replay-failed`,
      {},
      {
        headers: {
          Authorization: `Bearer ${adminToken}`
        }
      }
    );
  }

  setFaults(adminToken: string, spec: string): Observable<void> {
    return this.http.post<void>(
      `${this.baseUrl}/admin/faults`,
      {
        spec
      },
      {
        headers: {
          Authorization: `Bearer ${adminToken}`
        }
      }
    );
  }

  clearFaults(adminToken: string): Observable<void> {
    return this.http.delete<void>(
      `${this.baseUrl}/admin/faults`,
      {
        headers: {
          Authorization: `Bearer ${adminToken}`
        }
      }
    );
  }

  readError(error: HttpErrorResponse): string {
    const body = error.error as {
      error?: string;
      message?: string;
    } | null;

    if (body?.error) {
      return body.error;
    }

    if (body?.message) {
      return body.message;
    }

    return `HTTP ${error.status}: ${error.statusText || 'Request failed'}`;
  }
}