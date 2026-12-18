import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ReactiveFormsModule, FormControl } from '@angular/forms';
import { CurrencyInput } from './currency-input';
@Component({
  imports: [CurrencyInput, ReactiveFormsModule],
  template:
    '<input type="text" inputmode="decimal" appCurrency="EUR" [locale]="locale" [formControl]="amount">',
})
class Host {
  locale = 'es-ES';
  amount = new FormControl<number | null>(60000);
}
it('keeps localized edits numeric and preserves the caret across grouping', () => {
  const fixture = TestBed.createComponent(Host);
  fixture.detectChanges();
  const input: HTMLInputElement = fixture.nativeElement.querySelector('input');
  const edit = (s: string, pos = s.length) => {
    input.value = s;
    input.setSelectionRange(pos, pos);
    input.dispatchEvent(new Event('input'));
  };
  expect(input.value).toMatch(/^60\.000\s€$/);
  edit('60.000,0');
  expect(input.value).toContain(',0');
  edit('60.000,079');
  expect(fixture.componentInstance.amount.value).toBe(60000.07);
  fixture.componentInstance.locale = 'en-US';
  fixture.detectChanges();
  expect(input.value).toBe('€60,000.07');
  edit('€6123', 2);
  expect(input.value).toBe('€6,123');
  expect(input.selectionStart).toBe(2);
  edit('€');
  expect(fixture.componentInstance.amount.value).toBeNull();
  expect(input.value).toBe('');
});
