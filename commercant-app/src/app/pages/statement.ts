import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import { ApiService } from '../core/api.service';
import { describeError } from '../core/errors';
import { STATUS_LABEL } from '../core/labels';
import { DailyStatement, PaymentStatus } from '../core/models';
import { formatMoney } from '../core/money';

/** Relevé journalier : nombre de transactions par statut, montants encaissés et remboursés. */
@Component({
  selector: 'app-statement',
  imports: [ReactiveFormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <main class="page">
      <h1>Relevé journalier</h1>
      <section class="panel">
        <form [formGroup]="form" (ngSubmit)="load()" class="row">
          <div class="field"><label for="date">Jour</label><input id="date" type="date" formControlName="date" /></div>
          <button class="btn" type="submit" [disabled]="form.invalid || loading()">Afficher</button>
        </form>
      </section>
      @if (error()) {
        <div class="alert error" role="alert">{{ error() }}</div>
      }
      @if (statement(); as s) {
        <section class="panel">
          <div class="grid cols-2">
            <div><div class="muted">Encaissé</div><div class="big-amount">{{ money(s.capturedCents) }}</div></div>
            <div><div class="muted">Remboursé</div><div class="big-amount">{{ money(s.refundedCents) }}</div></div>
            <div><div class="muted">Net</div><div class="big-amount">{{ money(s.netCents) }}</div></div>
            <div><div class="muted">Transactions</div><div class="big-amount">{{ s.transactionCount }}</div></div>
          </div>
          <table style="margin-top: 1rem">
            <thead><tr><th>Statut</th><th>Nombre</th></tr></thead>
            <tbody>
              @for (st of statuses; track st) {
                <tr><td>{{ label(st) }}</td><td>{{ s.countByStatus[st] ?? 0 }}</td></tr>
              }
            </tbody>
          </table>
        </section>
      }
    </main>
  `,
})
export class StatementPage {
  private readonly api = inject(ApiService);
  private readonly fb = inject(FormBuilder).nonNullable;

  readonly statuses: PaymentStatus[] = ['CAPTUREE', 'AUTORISEE', 'EN_ATTENTE', 'REFUSEE', 'ANNULEE', 'REMBOURSEE'];
  readonly form = this.fb.group({ date: [new Date().toISOString().slice(0, 10)] });
  readonly statement = signal<DailyStatement | null>(null);
  readonly loading = signal(false);
  readonly error = signal<string | null>(null);

  constructor() {
    this.load();
  }

  load(): void {
    const date = this.form.controls.date.value;
    if (!date) {
      return;
    }
    this.loading.set(true);
    this.error.set(null);
    this.api.dailyStatement(date).subscribe({
      next: (s) => {
        this.statement.set(s);
        this.loading.set(false);
      },
      error: (err: unknown) => {
        this.error.set(describeError(err));
        this.loading.set(false);
      },
    });
  }

  money(cents: number): string {
    return formatMoney(cents);
  }

  label(s: PaymentStatus): string {
    return STATUS_LABEL[s];
  }
}
