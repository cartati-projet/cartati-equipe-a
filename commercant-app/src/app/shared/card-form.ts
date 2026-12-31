import { ChangeDetectionStrategy, Component, input, output } from '@angular/core';
import { AbstractControl, FormBuilder, ReactiveFormsModule, ValidationErrors, Validators } from '@angular/forms';
import { digitsOnly, isExpired, luhnValid, parseExpiry } from '../core/card';
import { CardInput } from '../core/models';

export function luhnValidator(control: AbstractControl): ValidationErrors | null {
  const digits = digitsOnly(String(control.value ?? ''));
  return digits.length === 16 && luhnValid(digits) ? null : { card: true };
}

export function expiryValidator(control: AbstractControl): ValidationErrors | null {
  const parsed = parseExpiry(String(control.value ?? ''));
  if (!parsed) {
    return { format: true };
  }
  return isExpired(parsed.month, parsed.year) ? { expired: true } : null;
}

/**
 * Saisie d'une carte. Le numéro et le CVV sont envoyés à l'application qui appelle (événement « pay ») puis le
 * formulaire est vidé : rien n'est conservé ici. Les attributs autocomplete laissent le navigateur aider à saisir.
 */
@Component({
  selector: 'app-card-form',
  imports: [ReactiveFormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <form [formGroup]="form" (ngSubmit)="submit()" autocomplete="on">
      <div class="field">
        <label for="cc-number">Numéro de carte</label>
        <input id="cc-number" type="text" inputmode="numeric" autocomplete="cc-number" formControlName="number"
               placeholder="1234 5678 9012 3456" maxlength="23" />
        @if (form.controls.number.touched && form.controls.number.errors) {
          <div class="field-error">Numéro invalide : vérifiez les 16 chiffres.</div>
        }
      </div>
      <div class="grid cols-2">
        <div class="field">
          <label for="cc-exp">Expiration (MM/AA)</label>
          <input id="cc-exp" type="text" inputmode="numeric" autocomplete="cc-exp" formControlName="expiry"
                 placeholder="12/29" maxlength="7" />
          @if (form.controls.expiry.touched && form.controls.expiry.errors; as e) {
            <div class="field-error">{{ e['expired'] ? 'Cette carte est expirée.' : 'Format attendu : MM/AA.' }}</div>
          }
        </div>
        <div class="field">
          <label for="cc-csc">Code de sécurité (CVV)</label>
          <input id="cc-csc" type="password" inputmode="numeric" autocomplete="cc-csc" formControlName="cvv"
                 placeholder="123" maxlength="3" />
          @if (form.controls.cvv.touched && form.controls.cvv.errors) {
            <div class="field-error">3 chiffres.</div>
          }
        </div>
      </div>
      <button class="btn accent" type="submit" [disabled]="busy() || form.invalid">
        {{ busy() ? 'Traitement…' : label() }}
      </button>
    </form>
  `,
})
export class CardForm {
  readonly busy = input(false);
  readonly label = input('Payer');
  readonly pay = output<CardInput>();

  private readonly fb = new FormBuilder().nonNullable;

  readonly form = this.fb.group({
    number: ['', [Validators.required, luhnValidator]],
    expiry: ['', [Validators.required, expiryValidator]],
    cvv: ['', [Validators.required, Validators.pattern(/^\d{3}$/)]],
  });

  submit(): void {
    if (this.form.invalid || this.busy()) {
      this.form.markAllAsTouched();
      return;
    }
    const { number, expiry, cvv } = this.form.getRawValue();
    const parsed = parseExpiry(expiry)!;
    const card: CardInput = { number: digitsOnly(number), expiryMonth: parsed.month, expiryYear: parsed.year, cvv };
    // Le formulaire est vidé tout de suite : la carte ne reste que dans la demande en cours.
    this.form.reset({ number: '', expiry: '', cvv: '' });
    this.pay.emit(card);
  }
}
