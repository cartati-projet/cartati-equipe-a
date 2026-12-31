/** Contrôle de Luhn (somme de contrôle des numéros de carte). Sert à repérer une faute de frappe avant tout envoi. */
export function luhnValid(number: string): boolean {
  if (!/^\d{12,19}$/.test(number)) {
    return false;
  }
  let sum = 0;
  let double = false;
  for (let i = number.length - 1; i >= 0; i--) {
    let digit = number.charCodeAt(i) - 48;
    if (double) {
      digit *= 2;
      if (digit > 9) {
        digit -= 9;
      }
    }
    sum += digit;
    double = !double;
  }
  return sum % 10 === 0;
}

/** Ne garde que les chiffres : « 4000 0012 3456 7893 » -> « 4000001234567893 ». */
export function digitsOnly(text: string): string {
  return text.replace(/\D/g, '');
}

/** Lit « MM/AA » ou « MM/AAAA ». Renvoie null si le format est invalide. */
export function parseExpiry(text: string): { month: number; year: number } | null {
  const match = /^\s*(0?[1-9]|1[0-2])\s*\/\s*(\d{2}|\d{4})\s*$/.exec(text);
  if (!match) {
    return null;
  }
  const month = Number(match[1]);
  const raw = Number(match[2]);
  return { month, year: match[2].length === 2 ? 2000 + raw : raw };
}

/** Une carte est valable jusqu'à la fin du mois indiqué. */
export function isExpired(month: number, year: number, now: Date = new Date()): boolean {
  return year < now.getUTCFullYear() || (year === now.getUTCFullYear() && month < now.getUTCMonth() + 1);
}
