import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { CheckoutService } from './checkout.service';
import { Payment } from './models';

const card = { number: '4000001234567899', expiryMonth: 12, expiryYear: 2030, cvv: '123' };

function payment(over: Partial<Payment>): Payment {
  return {
    transactionId: 't1', status: 'CAPTUREE', declineCode: null, otpRequired: false, amountCents: 1000, currency: 'MAD',
    channel: 'ONLINE', cardMasked: '400000******7899', refundedCents: 0, createdAt: '', updatedAt: '', ...over,
  };
}

function setup() {
  TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
  return { service: TestBed.inject(CheckoutService), ctrl: TestBed.inject(HttpTestingController) };
}

describe('CheckoutService', () => {
  afterEach(() => TestBed.inject(HttpTestingController).verify());

  it('sends the amount in integer cents with an idempotency key', () => {
    const { service, ctrl } = setup();
    service.start(14900, 'ONLINE', card);
    const req = ctrl.expectOne('/api/acquirer/payments');
    expect(req.request.body.amountCents).toBe(14900);
    expect(req.request.headers.get('Idempotency-Key')).toMatch(/^[0-9a-f-]{36}$/);
    req.flush(payment({}));
    expect(service.phase()).toBe('done');
  });

  it('goes through the OTP step', () => {
    const { service, ctrl } = setup();
    service.start(1000, 'ONLINE', card);
    ctrl.expectOne('/api/acquirer/payments').flush(payment({ status: 'EN_ATTENTE', otpRequired: true }));
    expect(service.phase()).toBe('otp');
    service.submitOtp('123456');
    const req = ctrl.expectOne('/api/acquirer/payments/t1/otp');
    expect(req.request.body).toEqual({ otp: '123456' });
    req.flush(payment({ status: 'REFUSEE', declineCode: 'OTP_INVALIDE' }));
    expect(service.phase()).toBe('done');
    expect(service.payment()?.declineCode).toBe('OTP_INVALIDE');
  });

  it('a payment without answer is pending, never accepted', () => {
    const { service, ctrl } = setup();
    service.start(1000, 'TERMINAL', card);
    ctrl.expectOne('/api/acquirer/payments').flush(payment({ status: 'EN_ATTENTE' }));
    expect(service.phase()).toBe('pending');
    service.stopPolling();
  });

  it('retries the SAME request with the SAME key after a network failure', () => {
    const { service, ctrl } = setup();
    service.start(1000, 'ONLINE', card);
    const first = ctrl.expectOne('/api/acquirer/payments');
    const key = first.request.headers.get('Idempotency-Key');
    first.error(new ProgressEvent('error'), { status: 0 });
    expect(service.phase()).toBe('error');
    service.retry();
    const second = ctrl.expectOne('/api/acquirer/payments');
    expect(second.request.headers.get('Idempotency-Key')).toBe(key);
    second.flush(payment({}));
  });

  it('a wallet payment sends the token and no card data', () => {
    const { service, ctrl } = setup();
    service.startWallet(2500, 'wt_' + 'a'.repeat(43));
    const req = ctrl.expectOne('/api/acquirer/payments');
    expect(req.request.body.channel).toBe('WALLET');
    expect(req.request.body.walletToken).toBe('wt_' + 'a'.repeat(43));
    expect(req.request.body.card).toBeUndefined();
    req.flush(payment({ channel: 'WALLET', cardMasked: 'WALLET' }));
    expect(service.phase()).toBe('done');
    expect(service.canRetry()).toBe(false);
  });

  it('forgets the card data once the payment is finished', () => {
    const { service, ctrl } = setup();
    service.start(1000, 'ONLINE', card);
    ctrl.expectOne('/api/acquirer/payments').flush(payment({}));
    expect(service.canRetry()).toBe(false);
  });
});
