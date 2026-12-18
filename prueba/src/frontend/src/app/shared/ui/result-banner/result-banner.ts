import { Component, input } from '@angular/core';

@Component({
  selector: 'result-banner',
  template: `<section role="status" class="card flex flex-wrap items-center gap-4 p-6 my-6">
    <span aria-hidden="true" class="grid place-items-center rounded-full border-2 size-12 text-3xl"
      >✓</span
    >
    <div class="grow border-l border-line pl-4">
      <h2 class="text-2xl sm:text-3xl font-bold tracking-tight">{{ heading() }}</h2>
      <p class="mt-1 text-base">{{ message() }}</p>
    </div>
    <ng-content />
  </section>`,
})
export class ResultBanner {
  heading = input.required<string>();
  message = input.required<string>();
}
