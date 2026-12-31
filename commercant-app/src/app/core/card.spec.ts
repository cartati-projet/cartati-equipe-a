import { digitsOnly, isExpired, luhnValid, parseExpiry } from './card';

describe('card helpers', () => {
  it('accepts a valid Luhn number and rejects a typo', () => {
    expect(luhnValid('4000001234567899')).toBe(true);
    expect(luhnValid('4000001234567898')).toBe(false);
    expect(luhnValid('abcd')).toBe(false);
  });

  it('keeps only digits', () => {
    expect(digitsOnly('4000 0012-3456')).toBe('400000123456');
  });

  it('parses MM/AA and MM/AAAA', () => {
    expect(parseExpiry('12/29')).toEqual({ month: 12, year: 2029 });
    expect(parseExpiry('1/2030')).toEqual({ month: 1, year: 2030 });
    expect(parseExpiry('13/29')).toBeNull();
    expect(parseExpiry('abc')).toBeNull();
  });

  it('a card is valid through the end of its month', () => {
    const now = new Date(Date.UTC(2026, 5, 15));
    expect(isExpired(6, 2026, now)).toBe(false);
    expect(isExpired(5, 2026, now)).toBe(true);
    expect(isExpired(1, 2025, now)).toBe(true);
  });
});
