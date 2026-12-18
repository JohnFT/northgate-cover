import {
  Directive,
  ElementRef,
  Input,
  Renderer2,
  output,
  forwardRef,
  inject,
  OnChanges,
} from '@angular/core';
import { ControlValueAccessor, NG_VALUE_ACCESSOR } from '@angular/forms';

@Directive({
  selector: 'input[appCurrency]',
  providers: [
    { provide: NG_VALUE_ACCESSOR, useExisting: forwardRef(() => CurrencyInput), multi: true },
  ],
  host: { '(input)': 'edit($event.target)', '(blur)': 'blur()' },
})
export class CurrencyInput implements ControlValueAccessor, OnChanges {
  @Input({ required: true }) appCurrency!: string;
  @Input({ required: true }) locale!: string;
  private readonly element = inject(ElementRef<HTMLInputElement>);
  private readonly renderer = inject(Renderer2);
  private value: number | null = null;
  private change: (value: number | null) => void = () => {};
  private touched = () => {};
  private get decimal() {
    return this.locale.startsWith('es') ? ',' : '.';
  }
  private format(n: number, digits = 0) {
    return new Intl.NumberFormat(this.locale, {
      style: 'currency',
      currency: this.appCurrency,
      minimumFractionDigits: digits,
      maximumFractionDigits: 2,
      useGrouping: true,
    }).format(n);
  }
  readonly amountChange = output<number | null>();
  @Input() set amount(n: number | null) {
    if (!Object.is(n, this.value)) this.writeValue(n);
  }
  ngOnChanges(changes: import('@angular/core').SimpleChanges) {
    if (changes['locale'] || changes['appCurrency']) this.writeValue(this.value);
  }
  writeValue(n: number | null) {
    this.value = n;
    this.renderer.setProperty(
      this.element.nativeElement,
      'value',
      n == null || !Number.isFinite(n) ? '' : this.format(n),
    );
  }
  registerOnChange(fn: typeof this.change) {
    this.change = fn;
  }
  registerOnTouched(fn: typeof this.touched) {
    this.touched = fn;
  }
  setDisabledState(disabled: boolean) {
    this.renderer.setProperty(this.element.nativeElement, 'disabled', disabled);
  }
  blur() {
    this.writeValue(this.value);
    this.touched();
  }
  edit(target: EventTarget | null) {
    const input = target as HTMLInputElement;
    const raw = input.value;
    const numeric = (s: string) =>
      [...s].filter((c) => /\d/.test(c) || c === this.decimal).join('');
    const [whole, ...parts] = numeric(raw).split(this.decimal);
    const fraction = parts.join('').slice(0, 2);
    const n = whole || parts.length ? Number((whole || '0') + '.' + fraction) : null;
    if (n === null || !Number.isFinite(n)) {
      this.writeValue(null);
      this.change(null);
      this.amountChange.emit(null);
      return;
    }
    // Keep partial decimals and trailing zeros until blur. Count only editable characters.
    let formatted = this.format(n, fraction.length);
    if (parts.length && !fraction)
      formatted = formatted.replace(/(\d)(\D*)$/, '$1' + this.decimal + '$2');
    const before = numeric(raw.slice(0, input.selectionStart ?? raw.length));
    let remaining = before.length + (parts.length && !whole ? 1 : 0);
    let pos = formatted.search(/\d/);
    while (pos < formatted.length && remaining > 0) {
      if (numeric(formatted[pos])) remaining--;
      pos++;
    }
    input.value = formatted;
    input.setSelectionRange(pos, pos);
    this.value = n;
    this.change(n);
    this.amountChange.emit(n);
  }
}
