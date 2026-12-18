import { Brand } from './brand';
import { Component, input } from '@angular/core';
import { RouterLink } from '@angular/router';

const panels = {
  login: {
    badge: 'Commercial Underwriting',
    tag: 'v2.6 Ledger',
    copy: 'Protect commercial businesses with precision underwriting, transparent risk review, and real-time policy ledgers.',
    stats: [
      ['Active policies', '142'],
      ['Active book', '€184.2k'],
      ['Access control', 'Permission-based'],
    ],
  },
  password: {
    badge: 'Account Recovery',
    tag: 'Audit Logged',
    copy: 'Temporary passwords expire on their own, must be replaced at first sign-in, and end every other session once used.',
    stats: [
      ['Temporary password', '30 minutes'],
      ['Session policy', 'Auto-revoke'],
      ['Access control', 'Permission-based'],
    ],
  },
};

@Component({
  selector: 'app-auth-layout',
  imports: [Brand, RouterLink],
  templateUrl: './auth-layout.html',
})
export class AuthLayout {
  readonly mode = input<keyof typeof panels>('login');
  protected readonly panels = panels;
}
