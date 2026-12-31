import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ApiService } from '../core/api.service';
import { describeError } from '../core/errors';
import { CHANNEL_LABEL, STATUS_LABEL, declineText, statusChip } from '../core/labels';
import { formatMoney, parseMoneyToCents } from '../core/money';
import { PaymentStatus, Transaction } from '../core/models';

const PAGE_SIZE = 20;

/**
 * Liste des transactions du commerçant et actions : encaisser (capture), annuler, rembourser.
 * Chaque action utilise une clé d'idempotence créée une seule fois par tentative : un clic répété ou une nouvelle
 * tentative après une coupure réseau ne rembourse donc jamais deux fois.
 */
@Component({
  selector: 'app-transactions',
  imports: [ReactiveFormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <main class="page">
      <h1>Mes transactions</h1>
      <section class="panel">
        <form [formGroup]="filters" (ngSubmit)="search()" class="row">
          <div class="field"><label for="from">Du</label><input id="from" type="date" formControlName="from" /></div>
          <div class="field"><label for="to">Au</label><input id="to" type="date" formControlName="to" /></div>
          <div class="field">
            <label for="status">Statut</label>
            <select id="status" formControlName="status">
              <option value="">Tous</option>
              @for (s of statuses; track s) {
                <option [value]="s">{{ label(s) }}</option>
              }
            </select>
          </div>
          <button class="btn secondary" type="submit">Filtrer</button>
        </form>
      </section>

      @if (message()) {
        <div class="alert ok" role="status">{{ message() }}</div>
      }
      @if (error()) {
        <div class="alert error" role="alert">{{ error() }}</div>
      }

      <section class="panel" style="overflow-x: auto">
        @if (loading()) {
          <p class="muted" role="status">Chargement…</p>
        } @else if (items().length === 0) {
          <p class="muted">Aucune transaction.</p>
        } @else {
          <table>
            <thead>
              <tr><th>Date</th><th>Carte</th><th>Canal</th><th>Montant</th><th>Statut</th><th></th></tr>
            </thead>
            <tbody>
              @for (t of items(); track t.transactionId) {
                <tr>
                  <td>{{ date(t.createdAt) }}</td>
                  <td class="mono">{{ t.cardMasked }}</td>
                  <td>{{ channel(t) }}</td>
                  <td>{{ money(t.amountCents) }}</td>
                  <td>
                    <span class="chip" [class]="chip(t.status)">{{ label(t.status) }}</span>
                    @if (t.declineCode) {
                      <div class="small muted">{{ decline(t) }}</div>
                    }
                  </td>
                  <td><button class="btn small secondary" type="button" (click)="select(t)">Détail</button></td>
                </tr>
              }
            </tbody>
          </table>
          <div class="row between" style="margin-top: 0.8rem">
            <button class="btn small secondary" type="button" (click)="go(-1)" [disabled]="page() === 0">Précédent</button>
            <span class="muted">Page {{ page() + 1 }} · {{ total() }} transaction(s)</span>
            <button class="btn small secondary" type="button" (click)="go(1)" [disabled]="(page() + 1) * size >= total()">Suivant</button>
          </div>
        }
      </section>

      @if (selected(); as t) {
        <section class="panel" aria-label="Détail de la transaction">
          <h2>Détail</h2>
          <p class="mono small">{{ t.transactionId }}</p>
          <p>
            {{ money(t.amountCents) }} · <span class="chip" [class]="chip(t.status)">{{ label(t.status) }}</span>
            @if (t.refundedCents > 0) {
              · remboursé : {{ money(t.refundedCents) }}
            }
          </p>
          <div class="row">
            @if (t.status === 'AUTORISEE') {
              <button class="btn" type="button" [disabled]="busy()" (click)="capture(t)">Encaisser</button>
            }
            @if (t.status === 'AUTORISEE' || t.status === 'EN_ATTENTE') {
              <button class="btn danger" type="button" [disabled]="busy()" (click)="cancel(t)">Annuler</button>
            }
          </div>
          @if (t.status === 'CAPTUREE') {
            <form [formGroup]="refundForm" (ngSubmit)="refund(t)" class="row" style="margin-top: 0.8rem">
              <div class="field">
                <label for="refund">Rembourser (MAD)</label>
                <input id="refund" type="text" inputmode="decimal" formControlName="amount" placeholder="Ex. 50,00" />
              </div>
              <button class="btn secondary" type="submit" [disabled]="busy() || refundForm.invalid">Rembourser</button>
            </form>
            <p class="hint">Reste remboursable : {{ money(t.amountCents - t.refundedCents) }}</p>
          }
        </section>
      }
    </main>
  `,
})
export class TransactionsPage {
  private readonly api = inject(ApiService);
  private readonly fb = inject(FormBuilder).nonNullable;

  readonly size = PAGE_SIZE;
  readonly statuses: PaymentStatus[] = ['EN_ATTENTE', 'AUTORISEE', 'CAPTUREE', 'REFUSEE', 'ANNULEE', 'REMBOURSEE'];

  readonly filters = this.fb.group({ from: [''], to: [''], status: [''] });
  readonly refundForm = this.fb.group({ amount: ['', [Validators.required, Validators.pattern(/^\s*\d{1,9}([.,]\d{1,2})?\s*$/)]] });

  readonly items = signal<Transaction[]>([]);
  readonly total = signal(0);
  readonly page = signal(0);
  readonly loading = signal(false);
  readonly busy = signal(false);
  readonly error = signal<string | null>(null);
  readonly message = signal<string | null>(null);
  readonly selected = signal<Transaction | null>(null);

  /** Clé d'idempotence de l'action en cours, réutilisée tant que l'action n'a pas abouti. */
  private refundKey: { id: string; amountCents: number; key: string } | null = null;

  constructor() {
    this.load();
  }

  search(): void {
    this.page.set(0);
    this.load();
  }

  go(delta: number): void {
    this.page.update((p) => Math.max(0, p + delta));
    this.load();
  }

  private load(): void {
    this.loading.set(true);
    this.error.set(null);
    const f = this.filters.getRawValue();
    this.api
      .transactions({ from: f.from || undefined, to: f.to || undefined, status: f.status || undefined, page: this.page(), size: PAGE_SIZE })
      .subscribe({
        next: (result) => {
          this.items.set(result.items);
          this.total.set(result.totalItems);
          this.loading.set(false);
        },
        error: (err: unknown) => {
          this.error.set(describeError(err));
          this.loading.set(false);
        },
      });
  }

  select(t: Transaction): void {
    this.message.set(null);
    this.refundForm.reset({ amount: '' });
    this.selected.set(t);
  }

  capture(t: Transaction): void {
    this.act(t, this.api.capture(t.transactionId), 'Paiement encaissé.');
  }

  cancel(t: Transaction): void {
    this.act(t, this.api.cancel(t.transactionId), 'Paiement annulé.');
  }

  refund(t: Transaction): void {
    const cents = parseMoneyToCents(this.refundForm.controls.amount.value);
    if (cents === null || cents < 1) {
      this.error.set('Montant de remboursement invalide.');
      return;
    }
    if (cents > t.amountCents - t.refundedCents) {
      this.error.set('Le remboursement dépasse le montant encore remboursable.');
      return;
    }
    // Même transaction + même montant = même demande = même clé : une nouvelle tentative ne rembourse pas deux fois.
    if (!this.refundKey || this.refundKey.id !== t.transactionId || this.refundKey.amountCents !== cents) {
      this.refundKey = { id: t.transactionId, amountCents: cents, key: crypto.randomUUID() };
    }
    this.act(t, this.api.refund(t.transactionId, cents, this.refundKey.key), 'Remboursement effectué.', () => {
      this.refundKey = null;
    });
  }

  private act(t: Transaction, call: ReturnType<ApiService['capture']>, done: string, onSuccess?: () => void): void {
    this.busy.set(true);
    this.error.set(null);
    this.message.set(null);
    call.subscribe({
      next: () => {
        onSuccess?.();
        this.busy.set(false);
        this.message.set(done);
        this.refreshOne(t.transactionId);
        this.load();
      },
      error: (err: unknown) => {
        this.busy.set(false);
        this.error.set(describeError(err));
      },
    });
  }

  private refreshOne(id: string): void {
    this.api.transaction(id).subscribe({ next: (t) => this.selected.set(t), error: () => undefined });
  }

  money(cents: number): string {
    return formatMoney(cents);
  }

  label(s: PaymentStatus): string {
    return STATUS_LABEL[s];
  }

  chip(s: PaymentStatus): string {
    return statusChip(s);
  }

  channel(t: Transaction): string {
    return CHANNEL_LABEL[t.channel];
  }

  decline(t: Transaction): string {
    return declineText(t.declineCode);
  }

  date(iso: string): string {
    return new Date(iso).toLocaleString('fr-FR', { dateStyle: 'short', timeStyle: 'short' });
  }
}
