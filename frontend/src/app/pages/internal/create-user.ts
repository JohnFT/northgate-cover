import { Component, computed, signal } from '@angular/core';
import { RouterLink } from '@angular/router';

// Mirrors identity/api/models/Role.java until the BFF exposes the role catalog.
const groups = [
  { name: 'Quotations', items: ['QUOTE_READ', 'QUOTE_CREATE', 'POLICY_ISSUE'] },
  {
    name: 'Policies & financial',
    items: ['POLICY_READ', 'POLICY_ENDORSE', 'POLICY_CANCEL', 'POLICY_WITHDRAW_CANCELLATION'],
  },
  { name: 'Risk management', items: ['QUOTE_APPROVE', 'QUOTE_REJECT'] },
  {
    name: 'Administration',
    items: [
      'USER_CREATE',
      'USER_READ',
      'USER_UPDATE',
      'USER_ACTIVATE',
      'USER_DEACTIVATE',
      'ROLE_ASSIGN',
      'ROLE_REVOKE',
    ],
  },
  {
    name: 'Security',
    items: ['CREDENTIALS_CREATE', 'PASSWORD_CHANGE', 'CREDENTIALS_UNLOCK', 'SESSION_REVOKE'],
  },
  {
    name: 'Audit & operations',
    items: ['AUDIT_READ', 'OUTBOX_READ', 'OUTBOX_REPLAY', 'PROJECTION_ADMINISTER'],
  },
];
const all = groups.flatMap((g) => g.items);
const roles = [
  {
    name: 'Insurance Agent',
    description: 'Quotations, issuance, endorsements and cancellations.',
    permissions: [...groups[0].items, ...groups[1].items],
  },
  {
    name: 'Risk Analyst',
    description: 'Review, approve or reject flagged quotations.',
    permissions: ['QUOTE_READ', 'QUOTE_CREATE', 'POLICY_READ', 'QUOTE_APPROVE', 'QUOTE_REJECT'],
  },
  {
    name: 'Administrator',
    description: 'Full platform access, security, audit and operations.',
    permissions: all,
  },
];
@Component({
  selector: 'app-create-user',
  imports: [RouterLink],
  templateUrl: './create-user.html',
  styleUrl: './create-user.scss',
})
export class CreateUser {
  protected readonly groups = groups;
  protected readonly roles = roles;
  protected readonly total = all.length;
  protected readonly name = signal('');
  protected readonly invited = signal(false);
  protected readonly role = signal(roles[0]);
  protected readonly enabled = signal(new Set(roles[0].permissions));
  protected readonly customized = computed(
    () =>
      this.enabled().size !== this.role().permissions.length ||
      this.role().permissions.some((p) => !this.enabled().has(p)),
  );
  protected select(role: (typeof roles)[number]) {
    this.role.set(role);
    this.enabled.set(new Set(role.permissions));
  }
  protected toggle(permission: string) {
    const next = new Set(this.enabled());
    if (next.has(permission)) next.delete(permission);
    else next.add(permission);
    this.enabled.set(next);
  }
}
