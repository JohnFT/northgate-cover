import { Component, inject, input } from '@angular/core';
import { RouterLink, RouterLinkActive } from '@angular/router';
import type { PageContent } from '@shared/contracts/content.contract';
import { Brand } from '../../../../../shared/ui/brand/brand';
import { ShellStore } from '../../shell.store';
import { UserMenu } from '../user-menu/user-menu';

@Component({
  selector: 'app-shell-sidebar',
  host: { class: 'contents' },
  imports: [UserMenu, Brand, RouterLink, RouterLinkActive],
  templateUrl: './shell-sidebar.html',
})
export class ShellSidebar {
  readonly store = inject(ShellStore);
  readonly content = input.required<PageContent<'shell'>>();
}
