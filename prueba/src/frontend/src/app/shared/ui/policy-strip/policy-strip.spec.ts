import { TestBed } from '@angular/core/testing';
import { PolicyStrip } from './policy-strip';
it('renders policy-strip with its expected b', () => {
  const f = TestBed.createComponent(PolicyStrip);
  for (const [key, value] of Object.entries({
    policy: { policyNumber: 'Test', status: 'ACTIVE' },
    labels: {},
  }))
    f.componentRef.setInput(key, value);
  f.detectChanges();
  expect(f.nativeElement.querySelector('b').textContent).toContain('Test');
});
