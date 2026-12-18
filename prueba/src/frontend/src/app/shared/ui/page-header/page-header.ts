import { Component, input } from '@angular/core';

@Component({
  selector: 'page-header',
  template: `<header class="mt-4 mb-7">
    <h1 class="text-3xl sm:text-4xl font-extrabold tracking-tight">{{ title() }}</h1>
    <p class="mt-2 text-lg">{{ lead() }}</p>
  </header>`,
})
export class PageHeader {
  title = input.required<string>();
  lead = input.required<string>();
}
