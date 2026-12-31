import { Injectable, inject, signal } from '@angular/core';
import { Subscription, timer } from 'rxjs';
import { ApiService } from './api.service';
import { describeError } from './errors';
import { CardInput, Channel, Payment } from './models';

export type CheckoutPhase = 'idle' | 'sending' | 'otp' | 'pending' | 'done' | 'error';

const POLL_EVERY_MS = 3000;
const POLL_FOR_MS = 60_000;

/**
 * Déroule un paiement : demande, éventuel code OTP, puis attente d'une réponse tardive.
 * Règles de sécurité :
 *  - le numéro de carte et le CVV ne vivent que le temps de l'appel, jamais stockés ni journalisés ;
 *  - un paiement sans réponse reste « en attente », JAMAIS « accepté » par défaut ;
 *  - en cas d'échec réseau, on renvoie la même demande avec la même clé d'idempotence (pas de double débit).
 */
@Injectable({ providedIn: 'root' })
export class CheckoutService {
  private readonly api = inject(ApiService);

  readonly phase = signal<CheckoutPhase>('idle');
  readonly payment = signal<Payment | null>(null);
  readonly error = signal<string | null>(null);

  private key: string | null = null;
  private lastRequest: { amountCents: number; channel: Channel; card?: CardInput; walletToken?: string } | null = null;
  private poller: Subscription | null = null;

  /** Nouvelle tentative de paiement : nouvelle clé. */
  start(amountCents: number, channel: Channel, card: CardInput): void {
    this.stopPolling();
    this.key = crypto.randomUUID();
    this.lastRequest = { amountCents, channel, card };
    this.send();
  }

  /** Paiement par portefeuille mobile : le téléphone ne donne qu'un jeton (contenu du QR code), jamais la carte. */
  startWallet(amountCents: number, walletToken: string): void {
    this.stopPolling();
    this.key = crypto.randomUUID();
    this.lastRequest = { amountCents, channel: 'WALLET', walletToken };
    this.send();
  }

  /** Réessaie la MÊME demande (même clé). Possible tant que les données sont en mémoire. */
  retry(): void {
    if (this.lastRequest && this.key) {
      this.send();
    }
  }

  canRetry(): boolean {
    return this.lastRequest !== null && this.key !== null;
  }

  private send(): void {
    const request = this.lastRequest;
    if (!request || !this.key) {
      return;
    }
    this.phase.set('sending');
    this.error.set(null);
    this.api
      .createPayment(
        {
          amountCents: request.amountCents,
          currency: 'MAD',
          channel: request.channel,
          ...(request.walletToken ? { walletToken: request.walletToken } : { card: request.card }),
        },
        this.key,
      )
      .subscribe({
        next: (payment) => this.handle(payment),
        error: (err: unknown) => {
          this.error.set(describeError(err));
          this.phase.set('error');
        },
      });
  }

  submitOtp(otp: string): void {
    const current = this.payment();
    if (!current) {
      return;
    }
    this.phase.set('sending');
    this.error.set(null);
    this.api.submitOtp(current.transactionId, otp).subscribe({
      next: (payment) => this.handle(payment),
      error: (err: unknown) => {
        this.error.set(describeError(err));
        this.phase.set('otp'); // on reste sur la saisie : le code peut être renvoyé
      },
    });
  }

  private handle(payment: Payment): void {
    this.payment.set(payment);
    if (payment.status === 'EN_ATTENTE' && payment.otpRequired) {
      this.clearCard();
      this.phase.set('otp');
    } else if (payment.status === 'EN_ATTENTE') {
      // Aucune réponse du réseau : on garde les données pour pouvoir renvoyer la même demande, et on surveille.
      this.phase.set('pending');
      this.poll(payment.transactionId);
    } else {
      this.clearCard();
      this.phase.set('done');
    }
  }

  private poll(id: string): void {
    this.stopPolling();
    const startedAt = Date.now();
    this.poller = timer(POLL_EVERY_MS, POLL_EVERY_MS).subscribe(() => {
      if (Date.now() - startedAt > POLL_FOR_MS) {
        this.stopPolling();
        return;
      }
      this.api.payment(id).subscribe({
        next: (payment) => {
          if (payment.status !== 'EN_ATTENTE' || payment.otpRequired) {
            this.stopPolling();
            this.handle(payment);
          }
        },
        error: () => undefined, // on réessaiera au prochain passage
      });
    });
  }

  /** Efface les données de carte de la mémoire (dès qu'elles ne servent plus). */
  private clearCard(): void {
    this.lastRequest = null;
    this.key = null;
  }

  stopPolling(): void {
    this.poller?.unsubscribe();
    this.poller = null;
  }

  reset(): void {
    this.stopPolling();
    this.clearCard();
    this.phase.set('idle');
    this.payment.set(null);
    this.error.set(null);
  }
}
