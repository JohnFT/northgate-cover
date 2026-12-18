import { Component, inject } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { FORMAT_PIPES } from '../../../core/content/format.pipes';
import { injectPageContent } from '../../../core/content/page-content';
import { ConfirmCheckbox } from '../../../shared/ui/confirm-checkbox/confirm-checkbox';
import { InfoNote } from '../../../shared/ui/info-note/info-note';
import { PageHeader } from '../../../shared/ui/page-header/page-header';
import { ReasonSelect } from '../../../shared/ui/reason-select/reason-select';
import { SummaryCard } from '../../../shared/ui/summary-card/summary-card';
import { PolicyLoadStatus } from '../policy/components/policy-load-status/policy-load-status';
import { PolicyCommand } from '../policy/policy-command';
import { PolicyDetailsStore } from '../policy/policy-details.store';
import { WithdrawResult } from './components/withdraw-result/withdraw-result';
@Component({
  selector: 'app-policy-withdraw',
  imports: [
    PolicyLoadStatus,
    PageHeader,
    SummaryCard,
    InfoNote,
    ReasonSelect,
    ConfirmCheckbox,
    WithdrawResult,
    RouterLink,
    FormsModule,
    ...FORMAT_PIPES,
  ],
  templateUrl: './policy-withdraw.html',
  providers: [PolicyDetailsStore],
})
export class PolicyWithdraw {
  readonly store = inject(PolicyDetailsStore);
  readonly content = injectPageContent('record', (t) => t.screen.withdraw);
  constructor() {
    this.store.start((value) => this.store.loadRefund(value));
  }
  readonly cmd = new PolicyCommand('withdraw', this.content);
}
