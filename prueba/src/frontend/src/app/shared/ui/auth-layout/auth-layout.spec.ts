import { TestBed } from '@angular/core/testing';
import { AuthLayout } from './auth-layout';
import { provideRouter } from '@angular/router';
import { LocaleService } from '../../../core/content/locale.service';
it('renders the supplied panel statistics', () => {
  TestBed.configureTestingModule({
    providers: [provideRouter([]), { provide: LocaleService, useValue: { locale: () => 'en' } }],
  });
  const f = TestBed.createComponent(AuthLayout);
  f.componentRef.setInput('common', { brand: 'Acme', locales: {} });
  f.componentRef.setInput('panel', { stats: [{ label: 'Clients', value: '42' }] });
  f.detectChanges();
  expect(f.nativeElement.querySelector('dd').textContent).toContain('42');
});
