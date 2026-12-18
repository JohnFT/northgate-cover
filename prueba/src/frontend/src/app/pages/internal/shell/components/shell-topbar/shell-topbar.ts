import { Component, inject, input } from '@angular/core';
import { RouterLink } from '@angular/router';
import type { PageContent } from '@shared/contracts/content.contract';
import { Brand } from '../../../../../shared/ui/brand/brand';
import { LanguagePicker } from '../../../../../shared/ui/language-picker/language-picker';
import { ShellStore } from '../../shell.store';

@Component({
  selector: 'app-shell-topbar',
  host: { class: 'contents' },
  imports: [Brand, LanguagePicker, RouterLink],
  templateUrl: './shell-topbar.html',
})
export class ShellTopbar {
  readonly store = inject(ShellStore);
  readonly content = input.required<PageContent<'shell'>>();
}
