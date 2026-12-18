import {
  DestroyRef,
  inject,
  afterNextRender,
  Component,
  ElementRef,
  input,
  output,
  viewChild,
} from '@angular/core';
import { ICONS } from '../../util/icons';
import { PathIcon } from '../path-icon/path-icon';
@Component({ selector: 'app-modal', imports: [PathIcon], templateUrl: './modal.html' })
export class Modal {
  readonly icons = ICONS;
  readonly headingId = input.required<string>();
  readonly closeLabel = input.required<string>();
  readonly dismiss = output<void>();
  readonly dialog = viewChild.required<ElementRef<HTMLDialogElement>>('dialog');
  constructor() {
    const destroy = inject(DestroyRef);
    afterNextRender(() => {
      const dialog = this.dialog().nativeElement;
      const trigger = dialog.ownerDocument.activeElement;
      dialog.showModal();
      destroy.onDestroy(() => {
        dialog.close();
        if (trigger instanceof HTMLElement) trigger.focus();
      });
    });
  }
  close() {
    this.dialog().nativeElement.close();
    this.dismiss.emit();
  }
}
