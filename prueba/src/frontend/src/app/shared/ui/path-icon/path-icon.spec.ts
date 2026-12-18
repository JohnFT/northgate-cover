import { TestBed } from '@angular/core/testing';
import { PathIcon } from './path-icon';
it('binds the supplied SVG path', () => {
  const f = TestBed.createComponent(PathIcon);
  f.componentRef.setInput('path', 'M0 1');
  f.detectChanges();
  expect(f.nativeElement.querySelector('path').getAttribute('d')).toBe('M0 1');
});
