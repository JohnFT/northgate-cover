import { Component, computed, signal } from '@angular/core';
import { RouterLink } from '@angular/router';

import type { PageTexts } from '@shared/contracts/content.contract';
import { FillPipe } from '../../core/content/format.pipes';
import { injectPageContent } from '../../core/content/page-content';

type Texts = PageTexts<'createUser'>;
type Permission = keyof Texts['permissions'];

// Mirrors identity/api/models/Role.java until the BFF exposes the role catalog.
const GROUPS: readonly { key: keyof Texts['groups']; items: readonly Permission[] }[] = [
  { key: 'quotes', items: ['QUOTE_READ', 'QUOTE_CREATE', 'POLICY_ISSUE'] },
  {
    key: 'policies',
    items: ['POLICY_READ', 'POLICY_ENDORSE', 'POLICY_CANCEL', 'POLICY_WITHDRAW_CANCELLATION'],
  },
  { key: 'risk', items: ['QUOTE_APPROVE', 'QUOTE_REJECT'] },
  {
    key: 'administration',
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
    key: 'security',
    items: ['CREDENTIALS_CREATE', 'PASSWORD_CHANGE', 'CREDENTIALS_UNLOCK', 'SESSION_REVOKE'],
  },
  { key: 'audit', items: ['AUDIT_READ', 'OUTBOX_READ', 'OUTBOX_REPLAY', 'PROJECTION_ADMINISTER'] },
];
const ALL = GROUPS.flatMap((g) => g.items);
const ROLES: readonly {
  key: 'agent' | 'analyst' | 'administrator';
  permissions: readonly Permission[];
}[] = [
  { key: 'agent', permissions: [...GROUPS[0].items, ...GROUPS[1].items] },
  {
    key: 'analyst',
    permissions: ['QUOTE_READ', 'QUOTE_CREATE', 'POLICY_READ', 'QUOTE_APPROVE', 'QUOTE_REJECT'],
  },
  { key: 'administrator', permissions: ALL },
];

@Component({
  selector: 'app-create-user',
  imports: [RouterLink, FillPipe],
  templateUrl: './create-user.html',
})
export class CreateUser {
  protected readonly content = injectPageContent('createUser', (t) => t.title);
  protected readonly groups = GROUPS;
  protected readonly roles = ROLES;
  protected readonly total = ALL.length;
  protected readonly name = signal('');
  protected readonly invited = signal(false);
  protected readonly role = signal(ROLES[0]);
  protected readonly enabled = signal(new Set<Permission>(ROLES[0].permissions));
  protected readonly customized = computed(
    () =>
      this.enabled().size !== this.role().permissions.length ||
      this.role().permissions.some((p) => !this.enabled().has(p)),
  );

  protected select(role: (typeof ROLES)[number]) {
    this.role.set(role);
    this.enabled.set(new Set(role.permissions));
  }

  protected toggle(permission: Permission) {
    const next = new Set(this.enabled());
    if (next.has(permission)) next.delete(permission);
    else next.add(permission);
    this.enabled.set(next);
  }
}
