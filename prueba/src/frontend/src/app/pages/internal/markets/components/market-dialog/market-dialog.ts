import { Modal } from '../../../../../shared/ui/modal/modal';
import { Component, inject, input, output } from '@angular/core';
import type { PageContent } from '@shared/contracts/content.contract';
import { FillPipe } from '../../../../../core/content/format.pipes';
import { MarketsStore } from '../../markets.store';
import { VersionEditor } from '../version-editor/version-editor';

@Component({
  selector: 'app-market-dialog',
  host: { class: 'contents' },
  imports: [Modal, VersionEditor, FillPipe],
  templateUrl: './market-dialog.html',
})
export class MarketDialog {
  readonly store = inject(MarketsStore);
  readonly content = input.required<PageContent<'markets'>>();
  readonly dismiss = output<void>();
}
