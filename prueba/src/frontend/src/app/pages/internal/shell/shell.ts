import { Component, DOCUMENT, REQUEST, computed, inject, signal } from '@angular/core';
import {
  ActivatedRoute,
  Router,
  RouterLink,
  RouterLinkActive,
  RouterOutlet,
} from '@angular/router';

import type { PageContent } from '@shared/contracts/content.contract';
import { AuthService } from '../../../core/auth/auth.service';
import { injectPageContent } from '../../../core/content/page-content';
import { Brand } from '../../brand';
import { LanguagePicker } from '../../language-picker';

type ShellContent = PageContent<'shell'>;
type LinkKey = keyof ShellContent['texts']['links'];

const LINKS: readonly {
  key: LinkKey;
  group: keyof ShellContent['texts']['groups'];
  path: string;
  icon: string;
  /** The shell permission that shows the link; none: always shown. */
  permission?: keyof ShellContent['permissions'];
}[] = [
  {
    key: 'dashboard',
    group: 'workspace',
    path: '/',
    icon: 'M3 3h7v7H3zM14 3h7v7h-7zM3 14h7v7H3zM14 14h7v7h-7z',
  },
  {
    key: 'quotes',
    group: 'workspace',
    path: '/quotes',
    icon: 'M5 3h14v18H5zM8 8h8M8 12h8M8 16h5',
    permission: 'quotes',
  },
  {
    key: 'policies',
    group: 'workspace',
    path: '/policies',
    icon: 'M12 2 4 5v7q0 6 8 10 8-4 8-10V5zM8 12l3 3 5-6',
    permission: 'policies',
  },
  {
    key: 'riskReview',
    group: 'risk',
    path: '/risk-review',
    icon: 'M12 2L4 5v7q0 6 8 10 8-4 8-10V5zM12 7v6m0 2v2',
    permission: 'riskReview',
  },
  {
    key: 'createUser',
    group: 'administration',
    path: '/admin/users/new',
    icon: 'M15 21v-2a5 5 0 0 0-5-5H7a5 5 0 0 0-5 5v2M12 7a4 4 0 1 1-8 0a4 4 0 1 1 8 0M19 8v8m-4-4h8',
    permission: 'createUser',
  },
  {
    key: 'markets',
    group: 'administration',
    path: '/admin/markets',
    icon: 'M3 3v18h18M7 15l4-4 3 3 5-6',
    permission: 'markets',
  },
];

@Component({
  selector: 'app-internal-shell',
  imports: [Brand, RouterOutlet, RouterLink, RouterLinkActive, LanguagePicker],
  templateUrl: './shell.html',
  host: { '(document:keydown.escape)': 'open.set(false)' },
})
export class Shell {
  private readonly document = inject(DOCUMENT);
  private readonly request = inject(REQUEST, { optional: true });
  protected readonly auth = inject(AuthService);
  protected readonly router = inject(Router);
  protected readonly content = injectPageContent('shell');

  /** light or dark when chosen (cookie, so the server renders it too); else the system's. */
  protected readonly theme = signal(
    (this.request?.headers.get('cookie') ?? this.document.cookie ?? '').match(
      /(?:^|;\s*)ng-theme=(light|dark)(?:;|$)/,
    )?.[1] ?? null,
  );
  protected readonly open = signal(false);
  protected readonly collapsed = signal(false);
  protected readonly query = signal('');
  /** The collapsed sidebar (icons only) is a desktop thing; the drawer always has labels. */
  protected readonly compact = computed(() => this.collapsed() && !this.open());

  /** The links the user may follow that match the filter, with a heading per group. */
  protected readonly links = computed(() => {
    const content = this.content();
    if (!content) return [];
    const query = this.query();
    const visible = LINKS.filter(
      (link) =>
        (!link.permission || content.permissions[link.permission]) &&
        content.texts.links[link.key].toLowerCase().includes(query),
    );
    return visible.map((link, index) => ({
      ...link,
      label: content.texts.links[link.key],
      heading: index === 0 || visible[index - 1].group !== link.group,
    }));
  });

  private readonly route = inject(ActivatedRoute);
  protected breadcrumbs(t: ShellContent['texts']) {
    const labels = { ...t.links, ...t.breadcrumbs };
    const keys: (keyof typeof labels)[] = this.route.firstChild?.snapshot.data['breadcrumb'] ?? [
      'dashboard',
    ];
    return keys.map((key) => labels[key]);
  }

  protected toggleTheme() {
    const dark = this.theme()
      ? this.theme() === 'dark'
      : this.document.defaultView?.matchMedia?.('(prefers-color-scheme: dark)').matches;
    const next = dark ? 'light' : 'dark';
    this.theme.set(next);
    this.document.cookie = 'ng-theme=' + next + '; Path=/; Max-Age=31536000; SameSite=Lax';
  }

  protected async logout() {
    try {
      await this.auth.logout();
    } finally {
      await this.router.navigateByUrl('/login');
    }
  }
}
