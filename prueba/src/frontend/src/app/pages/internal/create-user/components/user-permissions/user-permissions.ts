import { Component, inject, input } from '@angular/core';
import type { PageContent } from '@shared/contracts/content.contract';
import { FillPipe } from '../../../../../core/content/format.pipes';
import { CreateUserStore } from '../../create-user.store';

@Component({
  selector: 'app-user-permissions',
  host: { class: 'contents' },
  imports: [FillPipe],
  templateUrl: './user-permissions.html',
})
export class UserPermissions {
  readonly store = inject(CreateUserStore);
  readonly content = input.required<PageContent<'createUser'>>();
}
