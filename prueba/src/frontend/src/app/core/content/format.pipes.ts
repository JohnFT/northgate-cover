import { Pipe, type PipeTransform } from '@angular/core';

import type { Money } from '@shared/contracts/common.contract';
import type { ContentFormat } from '@shared/contracts/content.contract';

type Params = Record<string, string | number | null | undefined>;

/** Fills {placeholders} in a catalog text: {{ texts.total | fill: { count: 3 } }}. */
@Pipe({ name: 'fill' })
export class FillPipe implements PipeTransform {
  transform(text: string, params: Params): string {
    return fill(text, params);
  }
}

export function fill(text: string, params: Params): string {
  return text.replace(/\{(\w+)\}/g, (match, name: string) => String(params[name] ?? match));
}

/** An amount in its own currency, written the user's way: {{ m | money: c.format }}. */
@Pipe({ name: 'money' })
export class MoneyPipe implements PipeTransform {
  transform(value: Money | null | undefined, format: ContentFormat): string {
    if (!value) return '';
    return new Intl.NumberFormat(format.locale, {
      style: 'currency',
      currency: value.currency,
    }).format(value.amount);
  }
}

/** A count: {{ page.totalElements | count: c.format }}. */
@Pipe({ name: 'count' })
export class CountPipe implements PipeTransform {
  transform(value: number | null | undefined, format: ContentFormat): string {
    return value == null ? '' : new Intl.NumberFormat(format.locale).format(value);
  }
}

/**
 * A backend date (2026-03-01) or instant (2026-03-01T10:00:00Z), in UTC:
 * {{ q.createdAt | day: c.format }}; 'time' adds the time.
 */
@Pipe({ name: 'day' })
export class DayPipe implements PipeTransform {
  transform(
    value: string | null | undefined,
    format: ContentFormat,
    style: 'date' | 'time' = 'date',
  ): string {
    if (!value) return '';
    const date = new Date(value.length === 10 ? `${value}T00:00:00Z` : value);
    if (Number.isNaN(date.getTime())) return value;
    return new Intl.DateTimeFormat(format.locale, {
      dateStyle: 'medium',
      timeStyle: style === 'time' ? 'short' : undefined,
      timeZone: format.timeZone,
    }).format(date);
  }
}

export const FORMAT_PIPES = [FillPipe, MoneyPipe, CountPipe, DayPipe] as const;
