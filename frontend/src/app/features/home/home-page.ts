import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { Router } from '@angular/router';

import { AuthService } from '../../core/auth/auth.service';

@Component({
  selector: 'app-home-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (auth.user(); as user) {
      <main class="home">
        <header>
          <h1>Hola, {{ user.fullName }}</h1>
          <button type="button" (click)="logout()">Cerrar sesión</button>
        </header>
        <p>Roles: {{ user.roles.join(', ') }}</p>
        <h2>Permisos</h2>
        <ul>
          @for (permission of user.permissions; track permission) {
            <li>{{ permission }}</li>
          }
        </ul>
      </main>
    }
  `,
  styles: `
    .home { max-width: 720px; margin: 2rem auto; padding: 0 1rem; }
    header { display: flex; justify-content: space-between; align-items: center; }
  `,
})
export class HomePage {
  protected readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  protected async logout(): Promise<void> {
    await this.auth.logout();
    await this.router.navigateByUrl('/login');
  }
}
