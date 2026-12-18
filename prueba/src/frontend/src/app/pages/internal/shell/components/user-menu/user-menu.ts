import { Component, inject, input, output } from '@angular/core';
import { RouterLink } from '@angular/router';
import type { PageContent } from '@shared/contracts/content.contract';
import { ShellStore } from '../../shell.store';

@Component({
  selector: 'app-user-menu',
  host: { class: 'contents' },
  imports: [RouterLink],
  templateUrl: './user-menu.html',
})
export class UserMenu {
  readonly store = inject(ShellStore);
  readonly content = input.required<PageContent<'shell'>>();
  readonly signOut = output<void>();
}
