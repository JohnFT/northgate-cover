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
    copy: 'Time-limited verification links protect your underwriting workspace and invalidate prior sessions upon reset.',
    stats: [
      ['Link validity', '15 minutes'],
      ['Session policy', 'Auto-revoke'],
      ['Access control', 'Permission-based'],
    ],
  },
  account: {
    badge: 'Identity Verification',
    tag: 'Zero-Trust',
    copy: 'Your corporate sign-in identifier is never exposed publicly—verified reminders are dispatched only to your registered recovery address.',
    stats: [
      ['Lookup privacy', 'Masked hint'],
      ['Audit trail', 'Recorded'],
      ['Support', 'IT Admin'],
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
