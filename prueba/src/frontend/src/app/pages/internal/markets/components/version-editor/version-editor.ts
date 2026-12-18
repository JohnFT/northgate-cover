import { Component, inject, input } from '@angular/core';
import type { PageContent } from '@shared/contracts/content.contract';
import { FillPipe } from '../../../../../core/content/format.pipes';
import { MarketsStore, type Panel } from '../../markets.store';

@Component({
  selector: 'app-version-editor',
  host: { class: 'contents' },
  imports: [FillPipe],
  templateUrl: './version-editor.html',
})
export class VersionEditor {
  readonly store = inject(MarketsStore);
  readonly version = input.required<Extract<Panel, { kind: 'version' }>>();
  readonly content = input.required<PageContent<'markets'>>();
}
