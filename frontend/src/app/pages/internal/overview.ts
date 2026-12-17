import { Component, inject } from '@angular/core';
import { AuthService } from '../../core/auth/auth.service';
@Component({
  selector: 'app-overview',
  template: ` @if (auth.user(); as user) {
    <h1>Welcome, {{ user.fullName }}</h1>
    <p>{{ user.roles.join(', ') }}</p>
    <h2>Account permissions</h2>
    @for (permission of user.permissions; track permission) {
      <span>{{ permission }}</span>
    }
  }`,
  styles: `
    span {
      display: inline-block;
      padding: 6px 10px;
      background: #f4f4f5;
      border-radius: 6px;
      font: 12px monospace;
      margin: 4px;
    }
  `,
})
export class Overview {
  protected readonly auth = inject(AuthService);
}
