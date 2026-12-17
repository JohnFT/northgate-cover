import { Routes } from '@angular/router';

import { authGuard, guestGuard } from './core/auth/guards';

export const routes: Routes = [
  {
    path: 'recover-username',
    title: 'Recover your account | Northgate Cover',
    canMatch: [guestGuard],
    loadComponent: () => import('./pages/recovery/recovery-page').then((m) => m.RecoveryPage),
  },
  {
    path: 'forgot-password',
    title: 'Reset your password | Northgate Cover',
    canMatch: [guestGuard],
    loadComponent: () => import('./pages/recovery/recovery-page').then((m) => m.RecoveryPage),
  },
  {
    path: 'login',
    title: 'Sign in | Northgate Cover',
    canMatch: [guestGuard],
    loadComponent: () => import('./pages/login/login-page').then((m) => m.LoginPage),
  },
  {
    path: '',
    pathMatch: 'full',
    canMatch: [authGuard],
    loadComponent: () => import('./features/home/home-page').then((m) => m.HomePage),
  },
  { path: '**', redirectTo: '' },
];
