import { Component, inject, input } from '@angular/core';
import type { PageContent } from '@shared/contracts/content.contract';
import { CreateUserStore } from '../../create-user.store';

@Component({
  selector: 'app-user-identity',
  host: { class: 'contents' },
  imports: [],
  templateUrl: './user-identity.html',
})
export class UserIdentity {
  readonly store = inject(CreateUserStore);
  readonly content = input.required<PageContent<'createUser'>>();
}
