import { Component, inject } from '@angular/core';
import { RouterOutlet } from '@angular/router';
import { ShellSidebar } from './components/shell-sidebar/shell-sidebar';
import { ShellTopbar } from './components/shell-topbar/shell-topbar';
import { ShellStore } from './shell.store';

@Component({
  selector: 'app-internal-shell',
  providers: [ShellStore],
  host: { '(document:keydown.escape)': 'store.open.set(false)' },
  imports: [ShellSidebar, ShellTopbar, RouterOutlet],
  templateUrl: './shell.html',
})
export class Shell {
  readonly store = inject(ShellStore);
}
