import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { CheckoutService } from '../core/checkout.service';
import { formatMoney } from '../core/money';
import { CardInput } from '../core/models';
import { CardForm } from '../shared/card-form';
import { PaymentResult } from '../shared/payment-result';

interface Product {
  id: string;
  name: string;
  priceCents: number;
}

/** Les articles de la boutique de démonstration (prix en centimes entiers). */
export const PRODUCTS: readonly Product[] = [
  { id: 'cafe', name: 'Café en grains 1 kg', priceCents: 14_900 },
  { id: 'the', name: 'Coffret de thé à la menthe', priceCents: 8_950 },
  { id: 'huile', name: "Huile d'argan 250 ml", priceCents: 12_000 },
  { id: 'babouches', name: 'Babouches en cuir', priceCents: 24_500 },
];

/**
 * Boutique en ligne de démonstration avec sa page de paiement. Le paiement est en ligne : la banque du client demande
 * un code de confirmation (OTP) avant d'accepter.
 */
@Component({
  selector: 'app-boutique',
  imports: [CardForm, PaymentResult],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <main class="page">
      <h1>Boutique de démonstration</h1>
      <p class="muted">Une boutique fictive pour essayer le paiement en ligne de bout en bout.</p>

      @if (checkout.phase() === 'idle') {
        <div class="grid cards">
          @for (p of products; track p.id) {
            <section class="panel">
              <h2>{{ p.name }}</h2>
              <div class="big-amount">{{ money(p.priceCents) }}</div>
              <div class="row" style="margin-top: 0.8rem">
                <button class="btn secondary small" type="button" (click)="change(p.id, -1)" [disabled]="qty(p.id) === 0" [attr.aria-label]="'Retirer ' + p.name">−</button>
                <strong aria-live="polite">{{ qty(p.id) }}</strong>
                <button class="btn secondary small" type="button" (click)="change(p.id, 1)" [attr.aria-label]="'Ajouter ' + p.name">+</button>
              </div>
            </section>
          }
        </div>

        <section class="panel">
          <div class="row between">
            <h2>Panier</h2>
            <div class="big-amount">{{ money(total()) }}</div>
          </div>
          @if (total() === 0) {
            <p class="muted">Ajoutez des articles pour payer.</p>
          } @else {
            <h3>Paiement par carte</h3>
            <app-card-form [label]="'Payer ' + money(total())" (pay)="pay($event)" />
          }
        </section>
      } @else {
        <app-payment-result (again)="again()" />
      }
    </main>
  `,
})
export class BoutiquePage {
  readonly checkout = inject(CheckoutService);
  readonly products = PRODUCTS;
  private readonly quantities = signal<Record<string, number>>({});

  /** Total en centimes entiers. */
  readonly total = computed(() =>
    this.products.reduce((sum, p) => sum + p.priceCents * (this.quantities()[p.id] ?? 0), 0),
  );

  qty(id: string): number {
    return this.quantities()[id] ?? 0;
  }

  change(id: string, delta: number): void {
    this.quantities.update((q) => ({ ...q, [id]: Math.max(0, Math.min(20, (q[id] ?? 0) + delta)) }));
  }

  money(cents: number): string {
    return formatMoney(cents);
  }

  pay(card: CardInput): void {
    if (this.total() > 0) {
      this.checkout.start(this.total(), 'ONLINE', card);
    }
  }

  again(): void {
    this.checkout.reset();
    this.quantities.set({});
  }
}
