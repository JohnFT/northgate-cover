import { afterAll, beforeAll } from 'vitest';

// jsdom exposes HTMLDialogElement but does not implement the modal methods.
export function installDialogStub() {
  const prototype = HTMLDialogElement.prototype;
  if (typeof prototype.showModal === 'function') return;
  beforeAll(() => {
    prototype.showModal = function () {
      this.open = true;
    };
    prototype.close = function () {
      this.open = false;
    };
  });
  afterAll(() => {
    Reflect.deleteProperty(prototype, 'showModal');
    Reflect.deleteProperty(prototype, 'close');
  });
}
