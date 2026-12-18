import { Component, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { DayPipe, FillPipe } from '../../../core/content/format.pipes';
import { UserIdentity } from './components/user-identity/user-identity';
import { UserPermissions } from './components/user-permissions/user-permissions';
import { UserSummary } from './components/user-summary/user-summary';
import { CreateUserStore } from './create-user.store';

@Component({
  selector: 'app-create-user',
  providers: [CreateUserStore],
  imports: [UserIdentity, UserPermissions, UserSummary, RouterLink, DayPipe, FillPipe],
  templateUrl: './create-user.html',
})
export class CreateUser {
  readonly store = inject(CreateUserStore);
}
