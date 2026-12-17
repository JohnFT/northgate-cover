import { Component, inject, signal } from '@angular/core';
import { Router, RouterOutlet, RouterLink, RouterLinkActive } from '@angular/router';
import { AuthService } from '../../core/auth/auth.service';

@Component({
  selector: 'app-internal-shell',
  imports: [RouterOutlet, RouterLink, RouterLinkActive],
  templateUrl: './shell.html',
  styleUrl: './shell.scss',
})
export class Shell {
  protected readonly auth = inject(AuthService);
  protected readonly router = inject(Router);
  protected readonly open = signal(false);
  protected readonly collapsed = signal(false);
  protected readonly query = signal('');
  protected readonly links = [
    {
      label: 'Overview',
      group: 'Workspace',
      path: '/',
      icon: 'M3 3h7v7H3zM14 3h7v7h-7zM3 14h7v7H3zM14 14h7v7h-7z',
      permissions: [],
    },
    {
      label: 'Create user',
      group: 'Administration',
      path: '/admin/users/new',
      icon: 'M15 21v-2a5 5 0 0 0-5-5H7a5 5 0 0 0-5 5v2M12 7a4 4 0 1 1-8 0a4 4 0 1 1 8 0M19 8v8m-4-4h8',
      permissions: ['USER_CREATE', 'ROLE_ASSIGN'],
    },
  ];
  protected allowed(permissions: string[]) {
    return permissions.every((p) => this.auth.hasPermission(p));
  }
  protected async logout() {
    try {
      await this.auth.logout();
    } finally {
      await this.router.navigateByUrl('/login');
    }
  }
}
