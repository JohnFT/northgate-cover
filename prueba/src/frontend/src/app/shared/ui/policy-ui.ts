import { Component, input, output } from '@angular/core';
import type { PolicySummary } from '@shared/contracts/policy.contract';
import type { PageContent } from '@shared/contracts/content.contract';

@Component({
  selector: 'policy-heading',
  template: `<header class="mt-4 mb-7">
    <h1 class="text-3xl sm:text-4xl font-extrabold tracking-tight">{{ title() }}</h1>
    <p class="mt-2 text-lg">{{ lead() }}</p>
  </header>`,
})
export class PolicyHeading {
  title = input.required<string>();
  lead = input.required<string>();
}

@Component({
  selector: 'policy-strip',
  template: `@let s = policy(); @let u = labels();
    <div class="card flex flex-wrap items-center gap-6 p-4 mb-5">
      <strong class="text-xl border-r border-line pr-6">NorthGate Cover</strong>
      <div class="grow">
        {{ u.policy }}<b class="block text-base">{{ s.policyNumber }}</b>
      </div>
      <div class="grow">
        {{ u.insured }}<b class="block text-base">{{ s.businessName }}</b>
      </div>
      @if (status()) {
        <div>
          {{ u.status }}<br /><b class="chip">{{ s.status }}</b>
        </div>
      }
    </div>`,
})
export class PolicyStrip {
  policy = input.required<PolicySummary>();
  labels = input.required<PageContent<'record'>['texts']['screen']>();
  status = input(true);
}

@Component({
  selector: 'summary-card',
  host: { class: 'card block min-w-0 p-5 text-base' },
  template: ` <h2 class="text-2xl font-bold tracking-tight">{{ heading() }}</h2>
    @if (hint()) {
      <p class="mt-1 mb-3">{{ hint() }}</p>
    }
    <ng-content select="[top]" />
    <dl class="divide-y divide-line mt-2">
      @for (row of rows(); track $index) {
        <div class="flex justify-between gap-4 py-2.5">
          <dt [class.font-bold]="left()">{{ row[0] }}</dt>
          <dd class="text-right max-w-[65%]" [class.font-bold]="!left()">{{ row[1] }}</dd>
        </div>
      }
    </dl>
    <ng-content />`,
})
export class SummaryCard {
  heading = input.required<string>();
  hint = input('');
  left = input(false);
  rows = input<(string | number | null | undefined)[][]>([]);
}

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

@Component({
  selector: 'policy-note',
  template: `<div class="mt-4 flex items-center gap-3 rounded-lg bg-soft p-4">
    <span aria-hidden="true" class="text-xl">ⓘ</span>
    <div><ng-content /></div>
  </div>`,
})
export class PolicyNote {}

@Component({
  selector: 'reason-select',
  template: ` <label class="field text-base font-semibold"
      >{{ label() }}
      <select
        #select
        class="input text-lg"
        required
        name="reason"
        (change)="choice = select.value; changed.emit(choice === other() ? '' : choice)"
      >
        <option value="" disabled selected>—</option>
        @for (item of choices(); track item) {
          <option [value]="item">{{ item }}</option>
        }
        <option [value]="other()">{{ other() }}</option>
      </select></label
    >
    @if (choice === other()) {
      <label class="field mt-3"
        >{{ other()
        }}<input
          #custom
          required
          maxlength="500"
          name="customReason"
          class="input"
          (input)="changed.emit(custom.value)"
      /></label>
    }`,
})
export class ReasonSelect {
  label = input.required<string>();
  choices = input.required<string[]>();
  other = input.required<string>();
  changed = output<string>();
  choice = '';
}
