import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import type {WithdrawEndorsementResult} from '@shared/contracts/policy.contract';
import { FORMAT_PIPES } from '../../../core/content/format.pipes';
import { injectPageContent } from '../../../core/content/page-content';
import { ConfirmCheckbox } from '../../../shared/ui/confirm-checkbox/confirm-checkbox';
import { ResultBanner } from '../../../shared/ui/result-banner/result-banner';
import { PageHeader } from '../../../shared/ui/page-header/page-header';
import { ReasonSelect } from '../../../shared/ui/reason-select/reason-select';
import { SummaryCard } from '../../../shared/ui/summary-card/summary-card';
import { newIdempotencyKey } from '../../../shared/util/idempotency-key';
import { PolicyLoadStatus } from '../policy/components/policy-load-status/policy-load-status';
import { PolicyDetailsStore } from '../policy/policy-details.store';

@Component({
 selector:'app-endorsement-withdraw',
 imports:[FormsModule,RouterLink,ConfirmCheckbox,ResultBanner,PageHeader,ReasonSelect,SummaryCard,PolicyLoadStatus,...FORMAT_PIPES],
 templateUrl:'./endorsement-withdraw.html',providers:[PolicyDetailsStore]
})
export class EndorsementWithdraw {
 readonly store=inject(PolicyDetailsStore);
 readonly content=injectPageContent('record',t=>t.screen.withdrawEndorsement);
 readonly version=Number(inject(ActivatedRoute).snapshot.params['version']);
 private readonly http=inject(HttpClient);
 readonly result=signal<WithdrawEndorsementResult|null>(null);
 readonly busy=signal(false);
 readonly error=signal('');
 reason='';
 confirmed=false;
 private lastReason='';
 private key='';
 constructor(){this.store.start();}
 submit(){
 const reason=this.reason.trim();
 const t=this.content()?.texts;
 if(!t || this.busy() || this.result() || !this.confirmed || !reason || this.store.pending()?.versionNumber!==this.version)return;
 if(this.lastReason!==reason){this.key=newIdempotencyKey();this.lastReason=reason;}
 this.busy.set(true);this.error.set('');
 this.http.post<WithdrawEndorsementResult>(`/api/policies/${this.store.id}/endorsements/${this.version}/withdraw`,{reason},{headers:{'Idempotency-Key':this.key}}).subscribe({
 next:value=>{this.busy.set(false);this.result.set(value);},
 error:(e:HttpErrorResponse)=>{this.busy.set(false);this.error.set(e.error?.code==='ENDORSEMENT_NOT_PENDING'?t.operations.codes.ENDORSEMENT_NOT_PENDING:t.errors.unconfirmed);}
 });
 }
}
