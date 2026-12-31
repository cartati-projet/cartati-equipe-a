import { HttpClient, HttpHeaders, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { CreatePaymentRequest, DailyStatement, Page, Payment, Transaction } from './models';

const ACQUIRER = '/api/acquirer/payments';
const MERCHANT = '/api/merchant';

/** Tous les appels HTTP du commerçant. Aucune donnée de carte n'est jamais placée dans une URL. */
@Injectable({ providedIn: 'root' })
export class ApiService {
  private readonly http = inject(HttpClient);

  /**
   * Crée un paiement. « idempotencyKey » identifie la demande : si la réponse se perd, on renvoie la MÊME demande avec
   * la MÊME clé et le paiement n'est exécuté (et débité) qu'une seule fois.
   */
  createPayment(request: CreatePaymentRequest, idempotencyKey: string): Observable<Payment> {
    return this.http.post<Payment>(ACQUIRER, request, { headers: new HttpHeaders({ 'Idempotency-Key': idempotencyKey }) });
  }

  submitOtp(transactionId: string, otp: string): Observable<Payment> {
    return this.http.post<Payment>(`${ACQUIRER}/${transactionId}/otp`, { otp });
  }

  payment(transactionId: string): Observable<Payment> {
    return this.http.get<Payment>(`${ACQUIRER}/${transactionId}`);
  }

  transactions(filter: { from?: string; to?: string; status?: string; page: number; size: number }): Observable<Page<Transaction>> {
    let params = new HttpParams().set('page', filter.page).set('size', filter.size);
    if (filter.from) {
      params = params.set('from', filter.from);
    }
    if (filter.to) {
      params = params.set('to', filter.to);
    }
    if (filter.status) {
      params = params.set('status', filter.status);
    }
    return this.http.get<Page<Transaction>>(`${MERCHANT}/transactions`, { params });
  }

  transaction(id: string): Observable<Transaction> {
    return this.http.get<Transaction>(`${MERCHANT}/transactions/${id}`);
  }

  capture(id: string): Observable<unknown> {
    return this.http.post(`${MERCHANT}/transactions/${id}/capture`, {});
  }

  cancel(id: string): Observable<unknown> {
    return this.http.post(`${MERCHANT}/transactions/${id}/cancel`, {});
  }

  /** « refundId » : même idée que la clé d'idempotence, un remboursement renvoyé deux fois n'est fait qu'une fois. */
  refund(id: string, amountCents: number, refundId: string): Observable<unknown> {
    return this.http.post(`${MERCHANT}/transactions/${id}/refund`, { amountCents }, {
      headers: new HttpHeaders({ 'Idempotency-Key': refundId }),
    });
  }

  dailyStatement(date: string): Observable<DailyStatement> {
    return this.http.get<DailyStatement>(`${MERCHANT}/statements/daily`, { params: new HttpParams().set('date', date) });
  }
}
