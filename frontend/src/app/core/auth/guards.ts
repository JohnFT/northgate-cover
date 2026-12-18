import { inject } from '@angular/core';
import { CanMatchFn, Router } from '@angular/router';

import { AuthService } from './auth.service';

/** Signed-in users only; others go to /login. */
export const authGuard: CanMatchFn = () =>
  inject(AuthService).isAuthenticated() || inject(Router).createUrlTree(['/login']);

/**
 * Keeps a user who signed in with a temporary password on /change-password:
 * the backend refuses everything else until the password is changed.
 */
export const passwordChangedGuard: CanMatchFn = () =>
  !inject(AuthService).passwordChangeRequired() ||
  inject(Router).createUrlTree(['/change-password']);

/** Signed-out users only (the login page). */
export const guestGuard: CanMatchFn = () =>
  !inject(AuthService).isAuthenticated() || inject(Router).createUrlTree(['/']);

/**
 * Requires every permission in `data.permissions`. A UI convenience: the
 * backend still answers 403 to anyone lacking the permission.
 */
export const permissionGuard: CanMatchFn = (route) => {
  const auth = inject(AuthService);
  const required = (route.data?.['permissions'] as readonly string[] | undefined) ?? [];
  return (
    required.every((permission) => auth.hasPermission(permission)) ||
    inject(Router).createUrlTree(['/'])
  );
};
