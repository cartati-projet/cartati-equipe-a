import { Routes } from '@angular/router';
import { authenticatedGuard, portalGuard } from './core/guards';

export const routes: Routes = [
  { path: 'login', loadComponent: () => import('./pages/login').then((m) => m.LoginPage) },
  {
    path: 'change-password',
    canActivate: [authenticatedGuard],
    loadComponent: () => import('./pages/change-password').then((m) => m.ChangePasswordPage),
  },
  {
    path: '',
    canActivate: [portalGuard],
    loadComponent: () => import('./shared/shell').then((m) => m.Shell),
    children: [
      { path: '', pathMatch: 'full', redirectTo: 'transactions' },
      { path: 'transactions', loadComponent: () => import('./pages/transactions').then((m) => m.TransactionsPage) },
      { path: 'releve', loadComponent: () => import('./pages/statement').then((m) => m.StatementPage) },
      { path: 'terminal', loadComponent: () => import('./pages/terminal').then((m) => m.TerminalPage) },
      { path: 'boutique', loadComponent: () => import('./pages/boutique').then((m) => m.BoutiquePage) },
    ],
  },
  { path: '**', redirectTo: '' },
];
