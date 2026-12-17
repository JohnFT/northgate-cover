import { Routes } from '@angular/router';

import { authGuard, guestGuard, permissionGuard } from './core/auth/guards';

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
    canMatch: [authGuard],
    loadComponent: () => import('./pages/internal/shell').then((m) => m.Shell),
    children: [
      {
        path: '',
        pathMatch: 'full',
        title: 'Overview | Northgate Cover',
        loadComponent: () => import('./pages/internal/overview').then((m) => m.Overview),
      },
      {
        path: 'quotes',
        title: 'Quotations | Northgate Cover',
        canMatch: [permissionGuard],
        data: { permissions: ['QUOTE_READ'] },
        loadComponent: () => import('./pages/internal/quotes').then((m) => m.Quotes),
      },
      {
        path: 'risk-review',
        title: 'Risk review | Northgate Cover',
        canMatch: [permissionGuard],
        data: { permissions: ['QUOTE_READ'], review: true },
        loadComponent: () => import('./pages/internal/quotes').then((m) => m.Quotes),
      },
      {
        path: 'admin/users/new',
        title: 'Create user | Northgate Cover',
        canMatch: [permissionGuard],
        data: { permissions: ['USER_CREATE', 'ROLE_ASSIGN'] },
        loadComponent: () => import('./pages/internal/create-user').then((m) => m.CreateUser),
      },
    ],
  },
  { path: '**', redirectTo: '' },
];
