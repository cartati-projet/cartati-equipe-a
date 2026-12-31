import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { BoutiquePage, PRODUCTS } from './boutique';
import { StatementPage } from './statement';
import { TerminalPage } from './terminal';
import { TransactionsPage } from './transactions';

function providers() {
  return [provideHttpClient(), provideHttpClientTesting(), provideRouter([])];
}

describe('BoutiquePage', () => {
  it('computes the basket in integer cents', async () => {
    TestBed.configureTestingModule({ providers: providers() });
    const fixture = TestBed.createComponent(BoutiquePage);
    const page = fixture.componentInstance;
    page.change(PRODUCTS[0].id, 2);
    page.change(PRODUCTS[1].id, 1);
    expect(page.total()).toBe(2 * 14_900 + 8_950);
    page.change(PRODUCTS[1].id, -5);
    expect(page.qty(PRODUCTS[1].id)).toBe(0);
  });
});

describe('TransactionsPage', () => {
  it('lists transactions and shows the status', async () => {
    TestBed.configureTestingModule({ providers: providers() });
    const ctrl = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(TransactionsPage);
    fixture.detectChanges();
    ctrl.expectOne((r) => r.url === '/api/merchant/transactions').flush({
      items: [{ transactionId: 't1', status: 'CAPTUREE', declineCode: null, amountCents: 12550, refundedCents: 0, currency: 'MAD',
        channel: 'ONLINE', cardMasked: '400000******0002', createdAt: '2026-12-01T10:00:00Z', updatedAt: '2026-12-01T10:00:00Z' }],
      page: 0, size: 20, totalItems: 1,
    });
    await fixture.whenStable();
    fixture.detectChanges();
    const text = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(text).toContain('Encaissé');
    expect(text).toContain('400000******0002');
  });

  it('reuses the same refund key when the same refund is retried', () => {
    TestBed.configureTestingModule({ providers: providers() });
    const ctrl = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(TransactionsPage);
    ctrl.expectOne((r) => r.url === '/api/merchant/transactions').flush({ items: [], page: 0, size: 20, totalItems: 0 });
    const page = fixture.componentInstance;
    const t = { transactionId: 't1', status: 'CAPTUREE', declineCode: null, amountCents: 10000, refundedCents: 0, currency: 'MAD',
      channel: 'ONLINE', cardMasked: 'x', createdAt: '', updatedAt: '' } as const;
    page.select({ ...t });
    page.refundForm.controls.amount.setValue('25,50');
    page.refund({ ...t });
    const first = ctrl.expectOne('/api/merchant/transactions/t1/refund');
    expect(first.request.body).toEqual({ amountCents: 2550 });
    const key = first.request.headers.get('Idempotency-Key');
    first.error(new ProgressEvent('error'), { status: 0 });
    page.refund({ ...t });
    const second = ctrl.expectOne('/api/merchant/transactions/t1/refund');
    expect(second.request.headers.get('Idempotency-Key')).toBe(key);
  });

  it('refuses a refund above what is left', () => {
    TestBed.configureTestingModule({ providers: providers() });
    const ctrl = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(TransactionsPage);
    ctrl.expectOne((r) => r.url === '/api/merchant/transactions').flush({ items: [], page: 0, size: 20, totalItems: 0 });
    const page = fixture.componentInstance;
    page.refundForm.controls.amount.setValue('150');
    page.refund({ transactionId: 't1', status: 'CAPTUREE', declineCode: null, amountCents: 10000, refundedCents: 0, currency: 'MAD',
      channel: 'ONLINE', cardMasked: 'x', createdAt: '', updatedAt: '' });
    ctrl.expectNone('/api/merchant/transactions/t1/refund');
    expect(page.error()).toContain('dépasse');
  });
});

describe('StatementPage', () => {
  it('shows amounts', async () => {
    TestBed.configureTestingModule({ providers: providers() });
    const ctrl = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(StatementPage);
    fixture.detectChanges();
    ctrl.expectOne((r) => r.url === '/api/merchant/statements/daily').flush({
      date: '2026-12-01', currency: 'MAD', transactionCount: 2, countByStatus: { CAPTUREE: 2 }, capturedCents: 20000, refundedCents: 5000, netCents: 15000,
    });
    await fixture.whenStable();
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('150,00');
  });
});

describe('TerminalPage wallet mode', () => {
  it('accepts only a wallet token shape and pays with it', () => {
    TestBed.configureTestingModule({ providers: providers() });
    const ctrl = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(TerminalPage);
    const page = fixture.componentInstance;
    page.form.controls.amount.setValue('25');

    page.walletToken.set('4000001234567893');
    expect(page.tokenValid()).toBe(false);
    page.payWallet();
    ctrl.expectNone('/api/acquirer/payments');

    page.walletToken.set('wt_' + 'b'.repeat(43));
    expect(page.tokenValid()).toBe(true);
    page.payWallet();
    const req = ctrl.expectOne('/api/acquirer/payments');
    expect(req.request.body.amountCents).toBe(2500);
    expect(req.request.body.walletToken).toBe('wt_' + 'b'.repeat(43));
    expect(page.walletToken()).toBe(''); // le jeton ne reste pas dans la page
  });
});
