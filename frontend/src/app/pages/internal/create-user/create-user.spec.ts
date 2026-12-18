import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import type { RoleView } from '@shared/contracts/user.contract';
import { provideTestContent, settle } from '../../../core/content/content.testing';
import { CreateUser } from './create-user';

const CATALOG: RoleView[] = [
  { role: 'AGENT', permissions: ['QUOTE_READ', 'QUOTE_CREATE', 'POLICY_READ'] },
  { role: 'RISK_ANALYST', permissions: ['QUOTE_READ', 'QUOTE_APPROVE'] },
  { role: 'ADMIN', permissions: ['USER_CREATE', 'ROLE_ASSIGN'] },
];

async function render() {
  TestBed.configureTestingModule({
    providers: [
      provideRouter([]),
      provideHttpClient(),
      provideHttpClientTesting(),
      provideTestContent(),
    ],
  });
  const fixture = TestBed.createComponent(CreateUser);
  const http = TestBed.inject(HttpTestingController);
  await settle(fixture);
  http.expectOne('/api/users/roles').flush(CATALOG);
  await settle(fixture);
  const root: HTMLElement = fixture.nativeElement;
  const type = (name: string, value: string) => {
    const input = root.querySelector<HTMLInputElement>(`input[name=${name}]`)!;
    input.value = value;
    input.dispatchEvent(new Event('input'));
  };
  const role = (value: string) =>
    root.querySelector<HTMLInputElement>(`input[name=role][value=${value}]`)!.click();
  const submit = async () => {
    root.querySelector<HTMLFormElement>('form')!.dispatchEvent(new Event('submit'));
    await settle(fixture);
  };
  const fill = () => {
    type('firstName', ' Claire ');
    type('lastName', 'Vermeulen');
    type('username', 'claire.v');
    type('email', 'claire@example.test');
    type('idNumber', '1020304050');
    const kind = root.querySelector<HTMLSelectElement>('select[name=idType]')!;
    kind.value = 'PASSPORT';
    kind.dispatchEvent(new Event('change'));
  };
  const wait = () => settle(fixture);
  return { fixture, http, root, type, role, submit, fill, wait };
}

it('allows one role and shows the permissions it grants', async () => {
  const { fixture, root, role } = await render();
  expect(root.querySelector('label .text-destructive')?.textContent).toBe('*');
  const granted = () => root.querySelectorAll('[data-granted=true]').length;
  expect(granted()).toBe(0);
  role('AGENT');
  fixture.detectChanges();
  expect(granted()).toBe(3);
  role('RISK_ANALYST');
  fixture.detectChanges();
  expect(granted()).toBe(2);
  expect(root.querySelectorAll('input[name=role]:checked')).toHaveLength(1);
  expect(root.textContent).toContain('Risk analyst');
  expect(root.textContent).toContain('2 of 24 permissions');
});

it('creates the user once per body, with the same key on retry', async () => {
  const { http, root, role, submit, fill, wait } = await render();
  await submit();
  expect(root.querySelector('[role=alert]')?.textContent).toContain('Fill in every field');
  http.expectNone('/api/users');

  fill();
  role('AGENT');
  await submit();
  const first = http.expectOne({ method: 'POST', url: '/api/users' });
  expect(first.request.body).toEqual({
    username: 'claire.v',
    email: 'claire@example.test',
    firstName: 'Claire',
    lastName: 'Vermeulen',
    idNumber: '1020304050',
    idType: 'PASSPORT',
    role: 'AGENT',
  });
  const key = first.request.headers.get('Idempotency-Key');
  first.flush(null, { status: 503, statusText: 'Unavailable' });
  await wait();
  expect(root.querySelector('[role=alert]')?.textContent).toContain('it will not be created twice');

  await submit();
  const retry = http.expectOne({ method: 'POST', url: '/api/users' });
  expect(retry.request.headers.get('Idempotency-Key')).toBe(key);
  retry.flush({
    userId: 'a7c1f0a6-0b5e-4a57-9a39-0a3b3b3c9d11',
    username: 'claire.v',
    email: 'claire@example.test',
    role: 'AGENT',
    initialPasswordExpiresAt: '2027-01-04T10:00:00Z',
  });
  await wait();
  expect(root.textContent).toContain('User created');
  expect(root.textContent).toContain('Claire Vermeulen can now sign in as claire.v');
  http.verify();
});

it('explains a taken username, email or identification number', async () => {
  const { http, root, role, submit, fill, wait } = await render();
  fill();
  role('ADMIN');
  await submit();
  http
    .expectOne('/api/users')
    .flush({ code: 'USER_ALREADY_EXISTS' }, { status: 409, statusText: 'Conflict' });
  await wait();
  expect(root.querySelector('[role=alert]')?.textContent).toContain('already exists');
});

it('rejects malformed details before calling the BFF', async () => {
  const { http, root, type, role, submit, fill } = await render();
  fill();
  type('email', 'not-an-email');
  role('AGENT');
  await submit();
  http.expectNone('/api/users');
  expect(root.querySelector('[role=alert]')?.textContent).toContain('expected format');
});
