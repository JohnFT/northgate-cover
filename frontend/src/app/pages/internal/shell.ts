import { Brand } from '../brand';
import { Component, DOCUMENT, REQUEST, inject, signal } from '@angular/core';
import { Router, RouterOutlet, RouterLink, RouterLinkActive } from '@angular/router';
import { AuthService } from '../../core/auth/auth.service';

@Component({
  selector: 'app-internal-shell',
  imports: [Brand, RouterOutlet, RouterLink, RouterLinkActive],
  templateUrl: './shell.html',
  styleUrl: './shell.scss',
  host: { '(document:keydown.escape)': 'open.set(false)' },
})
export class Shell {
  private readonly document = inject(DOCUMENT);
  private readonly request = inject(REQUEST, { optional: true });
  protected readonly theme = signal(
    (this.request?.headers.get('cookie') ?? this.document.cookie ?? '').match(
      /(?:^|;\s*)ng-theme=(light|dark)(?:;|$)/,
    )?.[1] ?? null,
  );

  protected toggleTheme() {
    const dark = this.theme()
      ? this.theme() === 'dark'
      : this.document.defaultView?.matchMedia?.('(prefers-color-scheme: dark)').matches;
    const next = dark ? 'light' : 'dark';
    this.theme.set(next);
    this.document.cookie = 'ng-theme=' + next + '; Path=/; Max-Age=31536000; SameSite=Lax';
  }

  protected readonly auth = inject(AuthService);
  protected readonly router = inject(Router);
  protected readonly open = signal(false);
  protected readonly collapsed = signal(false);
  protected readonly query = signal('');
  protected readonly links = [
    {
      label: 'Dashboard',
      group: 'Workspace',
      path: '/',
      icon: 'M3 3h7v7H3zM14 3h7v7h-7zM3 14h7v7H3zM14 14h7v7h-7z',
      permissions: [],
    },
    {
      label: 'Quotations',
      group: 'Workspace',
      path: '/quotes',
      icon: 'M5 3h14v18H5zM8 8h8M8 12h8M8 16h5',
      permissions: ['QUOTE_READ'],
    },
    {
      label: 'Policies',
      group: 'Workspace',
      path: '/policies',
      icon: 'M12 2 4 5v7q0 6 8 10 8-4 8-10V5zM8 12l3 3 5-6',
      permissions: ['POLICY_READ'],
    },
    {
      label: 'Risk review',
      group: 'Risk management',
      path: '/risk-review',
      icon: 'M12 2L4 5v7q0 6 8 10 8-4 8-10V5zM12 7v6m0 2v2',
      permissions: ['QUOTE_READ'],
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
