import { provideHttpClient } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { Title } from '@angular/platform-browser';
import { provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';

import { routes } from '../../app.routes';
import { provideTestContent, settle } from './content.testing';
import { DayPipe, FillPipe, MoneyPipe } from './format.pipes';
import { LocaleService } from './locale.service';

describe('Page content', () => {
  afterEach(() => {
    document.cookie = 'ng-locale=; Max-Age=0; Path=/';
  });

  it('renders the texts of the language and switches without reloading', async () => {
    TestBed.configureTestingModule({
      providers: [provideRouter(routes), provideHttpClient(), provideTestContent('es')],
    });
    const harness = await RouterTestingHarness.create('/login');
    await settle(harness);
    const page = harness.routeNativeElement!;

    expect(page.querySelector('h1')?.textContent).toContain('Bienvenido de nuevo');
    expect(TestBed.inject(Title).getTitle()).toBe('Iniciar sesión | Northgate Cover');
    expect(document.documentElement.lang).toBe('es');

    page.querySelector<HTMLSelectElement>('app-language-picker select')!.value = 'en';
    page
      .querySelector<HTMLSelectElement>('app-language-picker select')!
      .dispatchEvent(new Event('change'));
    await settle(harness);

    expect(page.querySelector('h1')?.textContent).toContain('Welcome back');
    expect(TestBed.inject(Title).getTitle()).toBe('Sign in | Northgate Cover');
    expect(document.documentElement.lang).toBe('en');
    expect(document.cookie).toContain('ng-locale=en');
    expect(TestBed.inject(LocaleService).locale()).toBe('en');
  });
});

describe('Format pipes', () => {
  const es = { locale: 'es-ES', currency: 'EUR', timeZone: 'UTC' };
  const en = { locale: 'en-GB', currency: 'EUR', timeZone: 'UTC' };
  const spaces = (text: string) => text.replace(/\s/g, ' ');

  it('writes money in its own currency, the language way', () => {
    const money = new MoneyPipe();

    expect(spaces(money.transform({ amount: 1234.5, currency: 'EUR' }, es))).toBe('1234,50 €');
    expect(money.transform({ amount: 1234.5, currency: 'USD' }, en)).toBe('US$1,234.50');
    expect(money.transform(null, es)).toBe('');
  });

  it('shows backend dates in UTC', () => {
    const day = new DayPipe();

    expect(day.transform('2026-03-01', en)).toBe('1 Mar 2026');
    expect(day.transform('2026-03-01T23:30:00Z', en, 'time')).toBe('1 Mar 2026, 23:30');
    expect(day.transform('2026-03-01', es)).toBe('1 mar 2026');
    expect(day.transform(undefined, es)).toBe('');
  });

  it('fills placeholders and leaves unknown ones visible', () => {
    expect(new FillPipe().transform('{count} of {total}', { count: 3 })).toBe('3 of {total}');
  });
});
