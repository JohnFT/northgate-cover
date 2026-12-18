import { Component, inject, input } from '@angular/core';
import { RouterLink } from '@angular/router';
import type { PageContent } from '@shared/contracts/content.contract';
import { FillPipe } from '../../../../../core/content/format.pipes';
import { CreateUserStore } from '../../create-user.store';

@Component({
  selector: 'app-user-summary',
  host: { class: 'contents' },
  imports: [RouterLink, FillPipe],
  templateUrl: './user-summary.html',
})
export class UserSummary {
  readonly store = inject(CreateUserStore);
  readonly content = input.required<PageContent<'createUser'>>();
}
