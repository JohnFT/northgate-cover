import {
  ChangeDetectorRef,
  Component,
  ElementRef,
  inject,
  input,
  signal,
  viewChild,
  viewChildren,
} from '@angular/core';
import { ICONS } from '../../util/icons';
import { PathIcon } from '../path-icon/path-icon';
@Component({
  selector: 'app-action-menu',
  imports: [PathIcon],
  templateUrl: './action-menu.html',
  host: {
    class: 'relative shrink-0',
    '(document:click)': 'outside($event)',
    '(document:focusin)': 'outside($event)',
    '(keydown.escape)': 'close()',
  },
})
export class ActionMenu {
  readonly icons = ICONS;
  readonly label = input.required<string>();
  readonly disabled = input(false);
  readonly items = input.required<readonly { label: string; run: () => void }[]>();
  readonly open = signal(false);
  private readonly detector = inject(ChangeDetectorRef);
  private readonly host = inject(ElementRef);
  readonly trigger = viewChild.required<ElementRef<HTMLButtonElement>>('trigger');
  readonly buttons = viewChildren<ElementRef<HTMLButtonElement>>('item');
  outside(event: Event) {
    if (this.open() && !this.host.nativeElement.contains(event.target)) this.open.set(false);
  }
  close() {
    if (this.open()) {
      this.open.set(false);
      this.trigger().nativeElement.focus();
    }
  }
  show(index: number) {
    this.open.set(true);
    this.detector.detectChanges();
    this.buttons().at(index)?.nativeElement.focus();
  }
  move(event: KeyboardEvent, index: number) {
    const n = this.items().length;
    if (event.key === 'ArrowDown' || event.key === 'ArrowUp') {
      event.preventDefault();
      this.show((index + n + (event.key === 'ArrowDown' ? 1 : -1)) % n);
    }
  }
}
