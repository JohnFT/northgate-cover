import { TestBed } from '@angular/core/testing';
import { InfoNote } from './info-note';
it('renders info-note with its expected [aria-hidden]', () => {
  const f = TestBed.createComponent(InfoNote);

  f.detectChanges();
  expect(f.nativeElement.querySelector('[aria-hidden]').textContent).toContain('ⓘ');
});
