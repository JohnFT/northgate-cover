import { provideHttpClient } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { AuthService } from '../../core/auth/auth.service';
import { routes } from '../../app.routes';

for (const canAssign of [true, false]) {
  it('checks role assignment permission: ' + canAssign, async () => {
    TestBed.configureTestingModule({
      providers: [
        provideRouter(routes),
        provideHttpClient(),
        {
          provide: AuthService,
          useValue: {
            isAuthenticated: () => true,
            passwordChangeRequired: () => false,
            user: () => ({ fullName: 'Test', roles: [], permissions: [] }),
            hasPermission: (p: string) => p === 'USER_CREATE' || (p === 'ROLE_ASSIGN' && canAssign),
          },
        },
      ],
    });
    const path = '/admin/users/new';
    const harness = await RouterTestingHarness.create(path);
    expect(TestBed.inject(Router).url).toBe(canAssign ? path : '/');
    expect(harness.routeNativeElement?.textContent).toContain(
      canAssign ? 'Provisioning summary' : 'Welcome, Test',
    );
  });
}
