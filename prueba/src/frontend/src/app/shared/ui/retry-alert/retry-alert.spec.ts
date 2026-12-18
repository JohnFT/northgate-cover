import { TestBed } from '@angular/core/testing';
import { RetryAlert } from './retry-alert';
it('emits retry on click', () => {
  const f = TestBed.createComponent(RetryAlert);
  for (const key of ['message', 'label', 'spacing']) f.componentRef.setInput(key, key);
  let calls = 0;
  f.componentInstance.retry.subscribe(() => calls++);
  f.detectChanges();
  f.nativeElement.querySelector('button').click();
  expect(calls).toBe(1);
});
