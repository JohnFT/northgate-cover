import { HttpErrorResponse } from '@angular/common/http';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import {
  AbstractControl,
  FormBuilder,
  ReactiveFormsModule,
  ValidationErrors,
  Validators,
} from '@angular/forms';
import { Router } from '@angular/router';

import type { PageTexts } from '@shared/contracts/content.contract';
import { AuthService } from '../../core/auth/auth.service';
import { FillPipe } from '../../core/content/format.pipes';
import { injectPageContent } from '../../core/content/page-content';
import { AuthLayout } from '../../shared/ui/auth-layout/auth-layout';

/** The backend password policy (northgate.identity.password.*). */
export const PASSWORD_MIN_LENGTH = 8;
const PASSWORD_MAX_LENGTH = 128;

type ChangeError = keyof PageTexts<'changePassword'>['errors'];

/**
 * /change-password. Required right after signing in with a temporary password
 * (every other page redirects here), and open to any signed-in user. On
 * success the backend ends every session: the user signs in again.
 */
@Component({
  selector: 'app-change-password-page',
  imports: [ReactiveFormsModule, AuthLayout, FillPipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './change-password-page.html',
})
export class ChangePasswordPage {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  protected readonly content = injectPageContent('changePassword', (t) => t.title);
  protected readonly required = this.auth.passwordChangeRequired();
  protected readonly limits = { min: PASSWORD_MIN_LENGTH, max: PASSWORD_MAX_LENGTH };
  protected readonly form = inject(FormBuilder).nonNullable.group(
    {
      currentPassword: ['', [Validators.required, Validators.maxLength(PASSWORD_MAX_LENGTH)]],
      newPassword: [
        '',
        [
          Validators.required,
          Validators.minLength(PASSWORD_MIN_LENGTH),
          Validators.maxLength(PASSWORD_MAX_LENGTH),
        ],
      ],
      confirmPassword: ['', Validators.required],
    },
    { validators: [matching, different] },
  );
  protected readonly visible = signal(false);
  protected readonly submitting = signal(false);
  protected readonly error = signal<ChangeError | null>(null);

  protected async submit(): Promise<void> {
    if (this.form.invalid || this.submitting()) {
      this.form.markAllAsTouched();
      return;
    }
    this.submitting.set(true);
    this.error.set(null);
    try {
      const { currentPassword, newPassword } = this.form.getRawValue();
      await this.auth.changePassword(currentPassword, newPassword);
      await this.router.navigate(['/login'], { queryParams: { passwordChanged: 1 } });
    } catch (error) {
      if (error instanceof HttpErrorResponse && error.status === 401) {
        // The session ended (expired, or revoked elsewhere): sign in again
        await this.auth.reload();
        await this.router.navigateByUrl('/login');
        return;
      }
      this.error.set(errorOf(error));
      this.form.controls.currentPassword.reset();
    } finally {
      this.submitting.set(false);
    }
  }

  protected async signOut(): Promise<void> {
    await this.auth.logout().catch(() => undefined);
    await this.router.navigateByUrl('/login');
  }
}

function matching(group: AbstractControl): ValidationErrors | null {
  const { newPassword, confirmPassword } = group.value as Record<string, string>;
  return confirmPassword && newPassword !== confirmPassword ? { mismatch: true } : null;
}

function different(group: AbstractControl): ValidationErrors | null {
  const { currentPassword, newPassword } = group.value as Record<string, string>;
  return newPassword && currentPassword === newPassword ? { reused: true } : null;
}

function errorOf(error: unknown): ChangeError {
  if (!(error instanceof HttpErrorResponse)) return 'unavailable';
  switch ((error.error as { code?: string } | null)?.code) {
    case 'INVALID_PASSWORD':
      return 'invalidPassword';
    case 'PASSWORD_POLICY_VIOLATION':
      return 'policy';
    case 'PASSWORD_REUSE_NOT_ALLOWED':
      return 'reuse';
    case 'CREDENTIALS_LOCKED':
      return 'locked';
  }
  return error.status === 429 ? 'tooMany' : error.status === 403 ? 'expired' : 'unavailable';
}
