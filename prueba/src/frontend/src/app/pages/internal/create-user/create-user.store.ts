import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { computed, inject, Injectable, signal } from '@angular/core';

import { injectMutation } from '@tanstack/angular-query';
import { firstValueFrom } from 'rxjs';

import type { PageTexts } from '@shared/contracts/content.contract';
import {
  DOCUMENT_TYPES,
  ID_NUMBER_PATTERN,
  USERNAME_PATTERN,
  type CreatedUserView,
  type CreateUserRequest,
  type DocumentType,
  type Role,
} from '@shared/contracts/user.contract';

import { injectPageContent } from '../../../core/content/page-content';
import { injectRoleCatalog } from '../../../core/users/role-catalog';
import { newIdempotencyKey } from '../../../shared/util/idempotency-key';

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

@Injectable()
export class CreateUserStore {
  private readonly http = inject(HttpClient);
  readonly content = injectPageContent('createUser', (t) => t.title);
  readonly catalog = injectRoleCatalog();
  readonly groups = GROUPS;
  readonly total = TOTAL;
  readonly documentTypes = DOCUMENT_TYPES;

  readonly form = {
    firstName: signal(''),
    lastName: signal(''),
    username: signal(''),
    email: signal(''),
    idNumber: signal(''),
  };
  readonly idType = signal<DocumentType>('CC');
  readonly role = signal<Role | null>(null);
  readonly failure = signal<Failure | null>(null);
  readonly created = signal<CreatedUserView | null>(null);

  readonly name = computed(() =>
    `${this.form.firstName().trim()} ${this.form.lastName().trim()}`.trim(),
  );
  readonly effective = computed(
    () =>
      new Set<string>(
        this.catalog.data()?.find((item) => item.role === this.role())?.permissions ?? [],
      ),
  );

  // Same body → same key: a retry after a lost response is replayed, not run twice
  private signature = '';
  private key = '';

  readonly creation = injectMutation(() => ({
    mutationFn: (request: CreateUserRequest) =>
      firstValueFrom(
        this.http.post<CreatedUserView>('/api/users', request, {
          headers: { 'Idempotency-Key': this.keyFor(request) },
        }),
      ),
    onSuccess: (user: CreatedUserView) => this.created.set(user),
    onError: (error: unknown) => this.failure.set(failureOf(error)),
  }));

  set(field: keyof CreateUserStore['form'], event: Event) {
    this.form[field].set((event.target as HTMLInputElement).value);
  }

  chooseType(event: Event) {
    this.idType.set((event.target as HTMLSelectElement).value as DocumentType);
  }

  submit(event: Event) {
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

  another() {
    Object.values(this.form).forEach((field) => field.set(''));
    this.idType.set('CC');
    this.role.set(null);
    this.created.set(null);
    this.failure.set(null);
    this.creation.reset();
  }

  private request(): CreateUserRequest | null {
    const f = this.form;
    const role = this.role();
    const details = {
      username: f.username().trim(),
      email: f.email().trim(),
      firstName: f.firstName().trim(),
      lastName: f.lastName().trim(),
      idNumber: f.idNumber().trim(),
    };
    const complete = role && Object.values(details).every((value) => value.length > 0);
    return complete ? { ...details, idType: this.idType(), role } : null;
  }

  private keyFor(request: CreateUserRequest): string {
    const signature = JSON.stringify(request);
    if (signature !== this.signature) {
      this.key = newIdempotencyKey();
      this.signature = signature;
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
