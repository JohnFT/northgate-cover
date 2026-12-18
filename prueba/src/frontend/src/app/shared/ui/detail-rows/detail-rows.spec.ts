import { TestBed } from '@angular/core/testing';
import { DetailRows } from './detail-rows';
it('shows a fallback for missing values', () => {
  const f = TestBed.createComponent(DetailRows);
  f.componentRef.setInput('items', [['M0 0', 'Reference', '']]);
  f.detectChanges();
  expect(f.nativeElement.querySelector('dd').textContent.trim()).toBe('—');
});
