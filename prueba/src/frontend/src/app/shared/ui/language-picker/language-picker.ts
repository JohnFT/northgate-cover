import { Component, inject, input } from '@angular/core';

import { LOCALES, isLocale, type CommonTexts } from '@shared/contracts/content.contract';
import { LocaleService } from '../../../core/content/locale.service';

/** Switches the page language; every page refetches its content in it. */
@Component({
  selector: 'app-language-picker',
  template: `
    <select
      class="cursor-pointer rounded-md border border-line bg-surface px-2 py-1 text-xs text-ink input"
      [attr.aria-label]="common().language"
      [value]="locales.locale()"
      (change)="change($any($event.target).value)"
    >
      @for (locale of all; track locale) {
        <option [value]="locale" [selected]="locale === locales.locale()">
          {{ common().locales[locale] }}
        </option>
      }
    </select>
  `,
})
export class LanguagePicker {
  readonly common = input.required<CommonTexts>();
  protected readonly locales = inject(LocaleService);
  protected readonly all = LOCALES;

  protected change(value: string) {
    if (isLocale(value)) this.locales.set(value);
  }
}
