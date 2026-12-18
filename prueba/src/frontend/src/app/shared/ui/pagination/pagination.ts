import { Component, input, output } from '@angular/core';
import type { CommonTexts } from '@shared/contracts/content.contract';
import { FillPipe } from '../../../core/content/format.pipes';

@Component({
  selector: 'app-pagination',
  host: { class: 'contents' },
  imports: [FillPipe],
  templateUrl: './pagination.html',
})
export class Pagination {
  readonly page = input.required<{ page: number; totalPages: number }>();
  readonly common = input.required<CommonTexts>();
  readonly total = input.required<string>();
  readonly navigate = output<number>();
}
