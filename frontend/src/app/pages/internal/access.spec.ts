import { provideHttpClient } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { AuthService } from '../../core/auth/auth.service';
import { provideTestContent, settle } from '../../core/content/content.testing';
import { ROLE_SOURCE } from '../../core/users/role-catalog';
import { routes } from '../../app.routes';

for (const canAssign of [true, false]) {
  it('checks role assignment permission: ' + canAssign, async () => {
    TestBed.configureTestingModule({
      providers: [
        provideRouter(routes),
        provideTestContent(),
        provideHttpClient(),
        { provide: ROLE_SOURCE, useValue: () => Promise.resolve([]) },
        {
          provide: AuthService,
          useValue: {
            isAuthenticated: () => true,
            passwordChangeRequired: () => false,
            user: () => ({ fullName: 'Test', roles: [], permissions: [] }),
            hasPermission: (p: string) =>
              p === 'USER_CREATE' ||
              p === 'CREDENTIALS_CREATE' ||
              (p === 'ROLE_ASSIGN' && canAssign),
          },
        },
      ],
    });
    const path = '/admin/users/new';
    const harness = await RouterTestingHarness.create(path);
    await settle(harness);
    expect(TestBed.inject(Router).url).toBe(canAssign ? path : '/');
    expect(harness.routeNativeElement?.textContent).toContain(
      canAssign ? 'Their identification number' : 'Welcome, Test',
    );
  });
}
