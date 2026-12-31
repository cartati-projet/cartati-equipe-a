import { ChangeDetectionStrategy, Component, computed, inject, output } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { CheckoutService } from '../core/checkout.service';
import { CHANNEL_LABEL, STATUS_LABEL, declineText } from '../core/labels';
import { formatMoney } from '../core/money';

/** Affiche où en est le paiement : envoi, code OTP, attente, résultat. Utilisé par la boutique et le terminal. */
@Component({
  selector: 'app-payment-result',
  imports: [ReactiveFormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @switch (checkout.phase()) {
      @case ('sending') {
        <div class="panel" role="status"><strong>Traitement du paiement…</strong></div>
      }
      @case ('otp') {
        <div class="panel">
          <h2>Code de confirmation</h2>
          <p class="muted">Pour ce paiement en ligne, la banque du client demande un code. Il le lit dans son application et vous le donne.</p>
          @if (checkout.error()) {
            <div class="alert error" role="alert">{{ checkout.error() }}</div>
          }
          <form [formGroup]="otpForm" (ngSubmit)="sendOtp()" class="row">
            <input type="text" inputmode="numeric" autocomplete="one-time-code" maxlength="6" formControlName="otp"
                   placeholder="6 chiffres" aria-label="Code de confirmation" style="max-width: 180px" />
            <button class="btn accent" type="submit" [disabled]="otpForm.invalid">Valider le code</button>
          </form>
        </div>
      }
      @case ('pending') {
        <div class="panel">
          <div class="alert warn" role="status">
            <strong>Paiement en attente.</strong> Le réseau n'a pas encore répondu. Le paiement n'est
            <strong>pas</strong> accepté : nous continuons à vérifier toutes les quelques secondes.
          </div>
          @if (checkout.canRetry()) {
            <button class="btn secondary" type="button" (click)="checkout.retry()">Renvoyer la même demande</button>
          }
        </div>
      }
      @case ('error') {
        <div class="panel">
          <div class="alert error" role="alert">{{ checkout.error() }}</div>
          @if (checkout.canRetry()) {
            <button class="btn secondary" type="button" (click)="checkout.retry()">Réessayer</button>
          }
        </div>
      }
      @case ('done') {
        @if (checkout.payment(); as p) {
          <div class="panel">
            <div class="alert" [class.ok]="accepted()" [class.error]="p.status === 'REFUSEE'" role="status">
              <strong>{{ headline() }}</strong>
              @if (p.declineCode) {
                <div>{{ decline() }}</div>
              }
            </div>
            <dl>
              <dt>Montant</dt><dd>{{ money() }}</dd>
              <dt>Carte</dt><dd class="mono">{{ p.cardMasked }}</dd>
              <dt>Canal</dt><dd>{{ channel() }}</dd>
              <dt>Statut</dt><dd>{{ status() }}</dd>
              <dt>Référence</dt><dd class="mono small">{{ p.transactionId }}</dd>
            </dl>
            <button class="btn" type="button" (click)="again.emit()">Nouveau paiement</button>
          </div>
        }
      }
    }
  `,
  styles: `
    dl { display: grid; grid-template-columns: max-content 1fr; gap: 0.3rem 1rem; margin: 1rem 0; }
    dt { color: var(--muted); }
    dd { margin: 0; font-weight: 600; }
  `,
})
export class PaymentResult {
  readonly checkout = inject(CheckoutService);
  readonly again = output<void>();

  private readonly fb = inject(FormBuilder).nonNullable;
  readonly otpForm = this.fb.group({ otp: ['', [Validators.required, Validators.pattern(/^\d{6}$/)]] });

  readonly accepted = computed(() => {
    const s = this.checkout.payment()?.status;
    return s === 'CAPTUREE' || s === 'AUTORISEE';
  });
  readonly headline = computed(() => {
    switch (this.checkout.payment()?.status) {
      case 'CAPTUREE':
        return 'Paiement accepté et encaissé';
      case 'AUTORISEE':
        return 'Paiement autorisé';
      case 'REFUSEE':
        return 'Paiement refusé';
      case 'ANNULEE':
        return 'Paiement annulé';
      default:
        return 'Paiement terminé';
    }
  });

  sendOtp(): void {
    if (this.otpForm.invalid) {
      return;
    }
    const code = this.otpForm.getRawValue().otp;
    this.otpForm.reset({ otp: '' });
    this.checkout.submitOtp(code);
  }

  money(): string {
    const p = this.checkout.payment();
    return p ? formatMoney(p.amountCents, p.currency) : '';
  }

  channel(): string {
    const p = this.checkout.payment();
    return p ? CHANNEL_LABEL[p.channel] : '';
  }

  status(): string {
    const p = this.checkout.payment();
    return p ? STATUS_LABEL[p.status] : '';
  }

  decline(): string {
    return declineText(this.checkout.payment()?.declineCode ?? null);
  }
}
