import { TestBed } from '@angular/core/testing';
import { LanguagePicker } from './language-picker';
import { LocaleService } from '../../../core/content/locale.service';
it('accepts supported locales only', () => {
  const values: string[] = [];
  TestBed.configureTestingModule({
    providers: [
      {
        provide: LocaleService,
        useValue: { locale: () => 'en', set: (s: string) => values.push(s) },
      },
    ],
  });
  const f = TestBed.createComponent(LanguagePicker);
  f.componentRef.setInput('common', { locales: {} });
  f.detectChanges();
  const select = f.nativeElement.querySelector('select');
  for (const value of ['invalid', 'en']) {
    select.value = value;
    select.dispatchEvent(new Event('change'));
  }
  expect(values).toEqual(['en']);
});
