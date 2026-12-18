import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Component, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { injectMutation } from '@tanstack/angular-query';
import { firstValueFrom } from 'rxjs';

import type { PageTexts } from '@shared/contracts/content.contract';
import {
  ID_NUMBER_PATTERN,
  USERNAME_PATTERN,
  type CreatedUserView,
  type CreateUserRequest,
  type Role,
} from '@shared/contracts/user.contract';
import { DayPipe, FillPipe } from '../../core/content/format.pipes';
import { injectPageContent } from '../../core/content/page-content';
import { injectRoleCatalog } from '../../core/users/role-catalog';

type Texts = PageTexts<'createUser'>;
type Permission = keyof Texts['permissions'];
type Failure = keyof Texts['errors'];

/** How the permissions are grouped on screen; which ones a role grants comes from the BFF. */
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
const TOTAL = GROUPS.reduce((sum, group) => sum + group.items.length, 0);
const EMAIL = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

@Component({
  selector: 'app-create-user',
  imports: [RouterLink, FillPipe, DayPipe],
  templateUrl: './create-user.html',
})
export class CreateUser {
  private readonly http = inject(HttpClient);
  protected readonly content = injectPageContent('createUser', (t) => t.title);
  protected readonly catalog = injectRoleCatalog();
  protected readonly groups = GROUPS;
  protected readonly total = TOTAL;

  protected readonly form = {
    firstName: signal(''),
    lastName: signal(''),
    username: signal(''),
    email: signal(''),
    idNumber: signal(''),
    reason: signal(''),
  };
  protected readonly roles = signal<ReadonlySet<Role>>(new Set());
  protected readonly failure = signal<Failure | null>(null);
  protected readonly created = signal<CreatedUserView | null>(null);

  protected readonly name = computed(() =>
    `${this.form.firstName().trim()} ${this.form.lastName().trim()}`.trim(),
  );
  /** The chosen roles, in catalog order. */
  protected readonly chosen = computed(() =>
    (this.catalog.data() ?? []).map((r) => r.role).filter((role) => this.roles().has(role)),
  );
  protected readonly effective = computed(() => {
    const granted = new Set<string>();
    for (const role of this.catalog.data() ?? []) {
      if (this.roles().has(role.role)) role.permissions.forEach((p) => granted.add(p));
    }
    return granted;
  });

  // Same body → same key: a retry after a lost response is replayed, not run twice
  private signature = '';
  private key = '';

  protected readonly creation = injectMutation(() => ({
    mutationFn: (request: CreateUserRequest) =>
      firstValueFrom(
        this.http.post<CreatedUserView>('/api/users', request, {
          headers: { 'Idempotency-Key': this.keyFor(request) },
        }),
      ),
    onSuccess: (user: CreatedUserView) => this.created.set(user),
    onError: (error: unknown) => this.failure.set(failureOf(error)),
  }));

  protected set(field: keyof CreateUser['form'], event: Event) {
    this.form[field].set((event.target as HTMLInputElement).value);
  }

  protected toggle(role: Role) {
    const next = new Set(this.roles());
    if (next.has(role)) next.delete(role);
    else next.add(role);
    this.roles.set(next);
  }

  protected submit(event: Event) {
    event.preventDefault();
    if (this.creation.isPending()) return;
    const request = this.request();
    if (!request) {
      this.failure.set('required');
      return;
    }
    if (
      !USERNAME_PATTERN.test(request.username) ||
      !EMAIL.test(request.email) ||
      !ID_NUMBER_PATTERN.test(request.idNumber)
    ) {
      this.failure.set('invalid');
      return;
    }
    this.failure.set(null);
    this.creation.mutate(request);
  }

  protected another() {
    Object.values(this.form).forEach((field) => field.set(''));
    this.roles.set(new Set());
    this.created.set(null);
    this.failure.set(null);
    this.creation.reset();
  }

  private request(): CreateUserRequest | null {
    const f = this.form;
    const request = {
      username: f.username().trim(),
      email: f.email().trim(),
      firstName: f.firstName().trim(),
      lastName: f.lastName().trim(),
      idNumber: f.idNumber().trim(),
      roles: this.chosen(),
      reason: f.reason().trim(),
    };
    const complete = Object.values(request).every((value) => value.length > 0);
    return complete ? request : null;
  }

  private keyFor(request: CreateUserRequest): string {
    const signature = JSON.stringify(request);
    if (signature !== this.signature) {
      this.signature = signature;
      this.key = crypto.randomUUID();
    }
    return this.key;
  }
}

function failureOf(error: unknown): Failure {
  if (!(error instanceof HttpErrorResponse)) return 'unconfirmed';
  if (error.status === 409) return 'conflict';
  if (error.status === 403) return 'permissions';
  if (error.status === 400) return 'invalid';
  return 'unconfirmed';
}
