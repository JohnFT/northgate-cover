import { Routes } from '@angular/router';
import type { NewQuote } from './pages/internal/new-quote/new-quote';

import { authGuard, guestGuard, passwordChangedGuard, permissionGuard } from './core/auth/guards';

export const routes: Routes = [
  {
    path: 'forgot-password',
    canMatch: [guestGuard],
    loadComponent: () => import('./pages/recovery/recovery-page').then((m) => m.RecoveryPage),
  },
  {
    path: 'login',
    canMatch: [guestGuard],
    loadComponent: () => import('./pages/login/login-page').then((m) => m.LoginPage),
  },
  {
    path: 'change-password',
    canMatch: [authGuard],
    loadComponent: () =>
      import('./pages/change-password/change-password-page').then((m) => m.ChangePasswordPage),
  },
  {
    path: '',
    canMatch: [authGuard, passwordChangedGuard],
    loadComponent: () => import('./pages/internal/shell/shell').then((m) => m.Shell),
    children: [
      {
        path: '',
        pathMatch: 'full',
        loadComponent: () => import('./pages/internal/overview/overview').then((m) => m.Overview),
      },
      {
        path: 'quotes',
        canMatch: [permissionGuard],
        data: { breadcrumb: ['quotes'], permissions: ['QUOTE_READ'] },
        loadComponent: () => import('./pages/internal/quotes/quotes').then((m) => m.Quotes),
      },
      {
        path: 'risk-review',
        canMatch: [permissionGuard],
        data: { breadcrumb: ['riskReview'], permissions: ['QUOTE_READ'], review: true },
        loadComponent: () => import('./pages/internal/quotes/quotes').then((m) => m.Quotes),
      },
      {
        path: 'quotes/new',
        canMatch: [permissionGuard],
        data: { breadcrumb: ['quotes', 'newQuote'], permissions: ['QUOTE_CREATE'] },
        canDeactivate: [(page: NewQuote) => page.canLeave()],
        loadComponent: () => import('./pages/internal/new-quote/new-quote').then((m) => m.NewQuote),
      },
      {
        path: 'quotes/:id',
        canMatch: [permissionGuard],
        data: { breadcrumb: ['quotes', 'quote'], permissions: ['QUOTE_READ'] },
        loadComponent: () => import('./pages/internal/record/record').then((m) => m.RecordPage),
      },
      {
        path: 'policies',
        canMatch: [permissionGuard],
        data: { breadcrumb: ['policies'], permissions: ['POLICY_READ'] },
        loadComponent: () => import('./pages/internal/policies/policies').then((m) => m.Policies),
      },
      {
        path: 'policies/:id/endorse',
        canMatch: [permissionGuard],
        data: {
          breadcrumb: ['policies', 'policy', 'endorse'],
          permissions: ['POLICY_READ', 'POLICY_ENDORSE'],
        },
        loadComponent: () =>
          import('./pages/internal/policy-endorse/policy-endorse').then((m) => m.PolicyEndorse),
      },
      {
        path: 'policies/:id/cancel',
        canMatch: [permissionGuard],
        data: {
          breadcrumb: ['policies', 'policy', 'cancel'],
          permissions: ['POLICY_READ', 'POLICY_CANCEL'],
        },
        loadComponent: () =>
          import('./pages/internal/policy-cancel/policy-cancel').then((m) => m.PolicyCancel),
      },
      {
        path: 'policies/:id/endorsements/:version/withdraw',
        canMatch: [permissionGuard],
        data: {
          breadcrumb: ['policies', 'policy', 'withdrawEndorsement'],
          permissions: ['POLICY_READ', 'POLICY_ENDORSE'],
        },
        loadComponent: () =>
          import('./pages/internal/endorsement-withdraw/endorsement-withdraw').then((m) => m.EndorsementWithdraw),
      },
      {
        path: 'policies/:id/withdraw',
        canMatch: [permissionGuard],
        data: {
          breadcrumb: ['policies', 'policy', 'withdraw'],
          permissions: ['POLICY_READ', 'POLICY_WITHDRAW_CANCELLATION'],
        },
        loadComponent: () =>
          import('./pages/internal/policy-withdraw/policy-withdraw').then((m) => m.PolicyWithdraw),
      },
      {
        path: 'policies/:id/endorsements/:version',
        canMatch: [permissionGuard],
        data: {
          breadcrumb: ['policies', 'policy', 'endorsement'],
          permissions: ['POLICY_READ'],
        },
        loadComponent: () =>
          import('./pages/internal/policy-endorsement/policy-endorsement').then(
            (m) => m.PolicyEndorsement,
          ),
      },
      {
        path: 'policies/:id/movements/:movementId',
        canMatch: [permissionGuard],
        data: {
          breadcrumb: ['policies', 'policy', 'movement'],
          permissions: ['POLICY_READ'],
        },
        loadComponent: () =>
          import('./pages/internal/policy-movement/policy-movement').then((m) => m.PolicyMovement),
      },
      {
        path: 'policies/:id',
        canMatch: [permissionGuard],
        data: { breadcrumb: ['policies', 'policy'], permissions: ['POLICY_READ'] },
        loadComponent: () => import('./pages/internal/policy/policy').then((m) => m.Policy),
      },
      {
        path: 'admin/users/new',
        canMatch: [permissionGuard],
        data: {
          breadcrumb: ['users', 'createUser'],
          permissions: ['USER_CREATE', 'CREDENTIALS_CREATE', 'ROLE_ASSIGN'],
        },
        loadComponent: () =>
          import('./pages/internal/create-user/create-user').then((m) => m.CreateUser),
      },
      {
        path: 'admin/markets',
        canMatch: [permissionGuard],
        data: { breadcrumb: ['markets'], permissions: ['MARKET_MANAGE'] },
        loadComponent: () => import('./pages/internal/markets/markets').then((m) => m.Markets),
      },
    ],
  },
  { path: '**', redirectTo: '' },
];
