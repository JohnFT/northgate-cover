import { Component } from '@angular/core';

@Component({
  selector: 'info-note',
  template: `<div class="mt-4 flex items-center gap-3 rounded-lg bg-soft p-4">
    <span aria-hidden="true" class="text-xl">ⓘ</span>
    <div><ng-content /></div>
  </div>`,
})
export class InfoNote {}
