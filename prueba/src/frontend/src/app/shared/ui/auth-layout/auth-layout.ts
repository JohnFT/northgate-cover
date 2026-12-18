import { Component, input } from '@angular/core';
import { RouterLink } from '@angular/router';

import type { AuthPanel, CommonTexts } from '@shared/contracts/content.contract';
import { Brand } from '../brand/brand';
import { LanguagePicker } from '../language-picker/language-picker';

/** Sign-in pages: the form on the left, the page's panel on the right (wide screens). */
@Component({
  selector: 'app-auth-layout',
  imports: [Brand, RouterLink, LanguagePicker],
  host: { class: 'grid min-h-dvh text-sm text-zinc-600 lg:grid-cols-2' },
  templateUrl: './auth-layout.html',
})
export class AuthLayout {
  readonly common = input.required<CommonTexts>();
  readonly panel = input.required<AuthPanel>();
}
