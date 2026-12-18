import { TestBed } from '@angular/core/testing';
import { Brand } from './brand';
it('keeps the mark when collapsed', () => {
  const f = TestBed.createComponent(Brand);
  f.componentRef.setInput('name', 'Acme');
  f.componentRef.setInput('label', false);
  f.detectChanges();
  expect(f.nativeElement.querySelector('img')).toBeTruthy();
  expect(f.nativeElement.textContent).not.toContain('Acme');
});
