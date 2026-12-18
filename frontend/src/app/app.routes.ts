import { Routes } from '@angular/router';

import { authGuard, guestGuard, passwordChangedGuard, permissionGuard } from './core/auth/guards';

export const routes: Routes = [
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
    path: 'change-password',
    title: 'Change your password | Northgate Cover',
    canMatch: [authGuard],
    loadComponent: () =>
      import('./pages/change-password/change-password-page').then((m) => m.ChangePasswordPage),
  },
  {
    path: '',
    canMatch: [authGuard, passwordChangedGuard],
    loadComponent: () => import('./pages/internal/shell').then((m) => m.Shell),
    children: [
      {
        path: '',
        pathMatch: 'full',
        title: 'Dashboard | Northgate Cover',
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
        path: 'quotes/new',
        title: 'New quotation | Northgate Cover',
        canMatch: [permissionGuard],
        data: { permissions: ['QUOTE_CREATE'], create: true },
        loadComponent: () => import('./pages/internal/record').then((m) => m.RecordPage),
      },
      {
        path: 'quotes/:id',
        title: 'Quotation details | Northgate Cover',
        canMatch: [permissionGuard],
        data: { permissions: ['QUOTE_READ'] },
        loadComponent: () => import('./pages/internal/record').then((m) => m.RecordPage),
      },
      {
        path: 'policies',
        title: 'Policies | Northgate Cover',
        canMatch: [permissionGuard],
        data: { permissions: ['POLICY_READ'] },
        loadComponent: () => import('./pages/internal/policies').then((m) => m.Policies),
      },
      {
        path: 'policies/:id',
        title: 'Policy details | Northgate Cover',
        canMatch: [permissionGuard],
        data: { permissions: ['POLICY_READ'], policy: true },
        loadComponent: () => import('./pages/internal/record').then((m) => m.RecordPage),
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
