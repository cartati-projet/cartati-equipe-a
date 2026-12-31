import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { AuthService } from '../core/auth.service';
import { CheckoutService } from '../core/checkout.service';

/** Cadre commun : en-tête et navigation (en bas sur mobile). */
@Component({
  selector: 'app-shell',
  imports: [RouterOutlet, RouterLink, RouterLinkActive],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <header class="top">
      <a class="brand" routerLink="/">CARTATI <span>Espace commerçant</span></a>
      <button class="btn secondary small" type="button" (click)="logout()">Déconnexion</button>
    </header>
    <nav class="tabs" aria-label="Navigation principale">
      <a routerLink="/transactions" routerLinkActive="on">Transactions</a>
      <a routerLink="/releve" routerLinkActive="on">Relevé</a>
      <a routerLink="/terminal" routerLinkActive="on">Terminal</a>
      <a routerLink="/boutique" routerLinkActive="on">Boutique démo</a>
    </nav>
    <router-outlet />
  `,
  styles: `
    .top { background: var(--navy); color: #fff; display: flex; justify-content: space-between; align-items: center;
      padding: 0.6rem 1rem; position: sticky; top: 0; z-index: 5; }
    .brand { color: #fff; text-decoration: none; font-weight: 800; letter-spacing: 0.06em; }
    .brand span { font-weight: 500; letter-spacing: 0; opacity: 0.8; margin-left: 0.4rem; }
    .tabs { display: flex; gap: 0.25rem; padding: 0.4rem 1rem; background: #fff; border-bottom: 1px solid var(--line);
      position: sticky; top: 56px; z-index: 4; overflow-x: auto; }
    .tabs a { padding: 0.5rem 0.9rem; border-radius: 999px; text-decoration: none; color: var(--muted); font-weight: 600; white-space: nowrap; }
    .tabs a.on { background: #e6eef8; color: var(--navy); }
    @media (max-width: 640px) {
      .tabs { position: fixed; bottom: 0; top: auto; left: 0; right: 0; justify-content: space-around;
        border-top: 1px solid var(--line); border-bottom: 0; box-shadow: 0 -4px 16px rgba(11, 37, 69, 0.1); }
    }
  `,
})
export class Shell {
  private readonly auth = inject(AuthService);
  private readonly checkout = inject(CheckoutService);

  logout(): void {
    this.checkout.reset(); // aucune donnée de paiement ne survit à la déconnexion
    this.auth.logout();
  }
}
