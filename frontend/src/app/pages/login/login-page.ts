import { HttpErrorResponse } from '@angular/common/http';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { AuthLayout } from '../auth-layout';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';

import { AuthService } from '../../core/auth/auth.service';

@Component({
  selector: 'app-login-page',
  imports: [ReactiveFormsModule, RouterLink, AuthLayout],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './login-page.html',
})
export class LoginPage {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  protected readonly form = inject(FormBuilder).nonNullable.group({
    username: ['', [Validators.required, Validators.maxLength(254)]],
    password: ['', [Validators.required, Validators.maxLength(128)]],
  });
  /** Set by /change-password after a successful change (?passwordChanged=1). */
  protected readonly passwordChanged =
    inject(ActivatedRoute).snapshot.queryParamMap.get('passwordChanged') === '1';
  protected readonly visible = signal(false);
  protected readonly submitting = signal(false);
  protected readonly error = signal<string | null>(null);

  protected async submit(): Promise<void> {
    if (this.form.invalid || this.submitting()) {
      this.form.markAllAsTouched();
      return;
    }
    this.submitting.set(true);
    this.error.set(null);
    try {
      const { username, password } = this.form.getRawValue();
      await this.auth.login(username, password);
      // A temporary password must be replaced before anything else
      await this.router.navigateByUrl(
        this.auth.passwordChangeRequired() ? '/change-password' : '/',
      );
    } catch (error) {
      this.error.set(messageFor(error));
      this.form.controls.password.reset();
    } finally {
      this.submitting.set(false);
    }
  }
}

function messageFor(error: unknown): string {
  const status = error instanceof HttpErrorResponse ? error.status : 0;
  switch (status) {
    case 401:
      // The backend does not distinguish these cases, and neither should the UI.
      return 'Usuario o contraseña incorrectos, o la cuenta está bloqueada temporalmente.';
    case 429:
      return 'Demasiados intentos. Espera un minuto e inténtalo de nuevo.';
    case 403:
      return 'La sesión de seguridad expiró. Recarga la página e inténtalo de nuevo.';
    default:
      return 'El servicio no está disponible. Inténtalo más tarde.';
  }
}
