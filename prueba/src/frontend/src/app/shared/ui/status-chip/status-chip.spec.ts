import { TestBed } from '@angular/core/testing';
import { StatusChip } from './status-chip';
it('renders status-chip with its expected b', () => {
  const f = TestBed.createComponent(StatusChip);
  for (const [key, value] of Object.entries({ label: 'Test' })) f.componentRef.setInput(key, value);
  f.detectChanges();
  expect(f.nativeElement.querySelector('b').textContent).toContain('Test');
});
