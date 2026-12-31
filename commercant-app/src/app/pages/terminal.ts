import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { CheckoutService } from '../core/checkout.service';
import { formatMoney, parseMoneyToCents } from '../core/money';
import { CardInput } from '../core/models';
import { CardForm } from '../shared/card-form';
import { PaymentResult } from '../shared/payment-result';

/**
 * Terminal de paiement simulé : le commerçant saisit le montant, puis la carte est « présentée » (saisie).
 * Mode portefeuille mobile : le client présente son téléphone ; le QR code contient un jeton (pas la carte). La lecture
 * du QR code est simulée par un champ où l'on colle ce jeton.
 */
@Component({
  selector: 'app-terminal',
  imports: [ReactiveFormsModule, CardForm, PaymentResult],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <main class="page">
      <h1>Terminal de paiement</h1>

      @if (checkout.phase() === 'idle') {
        <section class="panel">
          <form [formGroup]="form">
            <div class="field">
              <label for="amount">Montant (MAD)</label>
              <input id="amount" type="text" inputmode="decimal" formControlName="amount" placeholder="Ex. 150,00"
                     style="max-width: 220px" />
              @if (form.controls.amount.touched && amountCents() === null) {
                <div class="field-error">Saisissez un montant valide, par exemple 150 ou 150,50.</div>
              }
            </div>
            <fieldset class="field">
              <legend>Mode de paiement</legend>
              <label><input type="radio" formControlName="mode" value="TERMINAL" /> Carte (puce ou saisie)</label>
              <label><input type="radio" formControlName="mode" value="WALLET" /> Portefeuille mobile (QR code)</label>
            </fieldset>
          </form>
          @if (form.controls.mode.value === 'WALLET') {
            <div class="alert warn">
              Lecture du QR code simulée : collez le contenu du QR code affiché par le téléphone du client
              (un code qui commence par « wt_ »). Le téléphone ne transmet jamais le numéro de la carte.
            </div>
            @if (amountCents() !== null) {
              <div class="field">
                <label for="token">Contenu du QR code</label>
                <input id="token" type="password" autocomplete="off" [value]="walletToken()"
                       (input)="walletToken.set($any($event.target).value)" placeholder="wt_…" />
                @if (walletToken() && !tokenValid()) {
                  <div class="field-error">Ce code n'est pas un jeton de portefeuille valide.</div>
                }
              </div>
              <button class="btn accent" type="button" [disabled]="!tokenValid()" (click)="payWallet()">
                Encaisser {{ money() }}
              </button>
            }
          } @else if (amountCents() !== null) {
            <app-card-form [label]="'Encaisser ' + money()" (pay)="pay($event)" />
          }
        </section>
      } @else {
        <app-payment-result (again)="again()" />
      }
    </main>
  `,
})
export class TerminalPage {
  readonly checkout = inject(CheckoutService);
  private readonly fb = inject(FormBuilder).nonNullable;

  readonly form = this.fb.group({
    amount: ['', [Validators.required]],
    mode: ['TERMINAL' as 'TERMINAL' | 'WALLET'],
  });

  private readonly amountText = signal('');

  constructor() {
    this.form.controls.amount.valueChanges.subscribe((v) => this.amountText.set(v));
  }

  readonly amountCents = computed(() => {
    const cents = parseMoneyToCents(this.amountText());
    return cents !== null && cents >= 1 ? cents : null;
  });

  readonly walletToken = signal('');
  readonly tokenValid = computed(() => /^wt_[A-Za-z0-9_-]{20,90}$/.test(this.walletToken().trim()));

  payWallet(): void {
    const cents = this.amountCents();
    if (cents !== null && this.tokenValid()) {
      const token = this.walletToken().trim();
      this.walletToken.set(''); // le jeton ne reste pas affiché
      this.checkout.startWallet(cents, token);
    }
  }

  money(): string {
    const cents = this.amountCents();
    return cents === null ? '' : formatMoney(cents);
  }

  pay(card: CardInput): void {
    const cents = this.amountCents();
    if (cents !== null) {
      this.checkout.start(cents, this.form.controls.mode.value, card);
    }
  }

  again(): void {
    this.checkout.reset();
    this.walletToken.set('');
    this.form.reset({ amount: '', mode: 'TERMINAL' });
  }
}
