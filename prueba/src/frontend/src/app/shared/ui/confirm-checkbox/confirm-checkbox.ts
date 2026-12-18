import { Component, input, output } from '@angular/core';

@Component({
  selector: 'confirm-checkbox',
  template: `
    <label class="card mt-6 flex gap-4 p-5 text-lg font-bold"
      ><input
        type="checkbox"
        class="size-6 accent-black"
        name="confirmed"
        #box
        (change)="changed.emit(box.checked)"
        [disabled]="disabled()"
      />{{ label() }}</label
    >
  `,
})
export class ConfirmCheckbox {
  label = input.required<string>();
  disabled = input(false);
  changed = output<boolean>();
}
