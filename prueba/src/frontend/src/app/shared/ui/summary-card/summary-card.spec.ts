import { TestBed } from '@angular/core/testing';
import { SummaryCard } from './summary-card';
it('renders summary-card with its expected dd', () => {
  const f = TestBed.createComponent(SummaryCard);
  for (const [key, value] of Object.entries({ heading: 'Title', rows: [['Row', 'Test']] }))
    f.componentRef.setInput(key, value);
  f.detectChanges();
  expect(f.nativeElement.querySelector('dd').textContent).toContain('Test');
});
