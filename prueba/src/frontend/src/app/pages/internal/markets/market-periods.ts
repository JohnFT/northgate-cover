import { HttpClient } from '@angular/common/http';
import { inject, type WritableSignal } from '@angular/core';
import { injectMutation } from '@tanstack/angular-query';
import { firstValueFrom } from 'rxjs';

import type { PageTexts } from '@shared/contracts/content.contract';
import type { MarketPeriod, ScheduleMarketPeriodRequest } from '@shared/contracts/market.contract';

import { failureOf } from './market-helpers';
type Done = keyof PageTexts<'markets'>['done'];
export function injectMarketPeriods(
  succeed: (key: Done, params: Record<string, string | number>) => void,
  failure: WritableSignal<ReturnType<typeof failureOf> | null>,
) {
  const http = inject(HttpClient);
  const schedule = injectMutation(() => ({
    mutationFn: (request: ScheduleMarketPeriodRequest) =>
      firstValueFrom(http.post<MarketPeriod>('/api/markets/periods', request)),
    onSuccess: (period: MarketPeriod) =>
      succeed('enabled', {
        market: period.marketId,
        version: period.version,
        from: period.validFrom,
      }),
    onError: (error: unknown) => failure.set(failureOf(error)),
  }));

  const end = injectMutation(() => ({
    mutationFn: ({ id, endAt }: { id: string; endAt?: string }) =>
      firstValueFrom(
        http.post<MarketPeriod>(`/api/markets/periods/${id}/end`, endAt ? { endAt } : {}),
      ),
    onSuccess: () => succeed('ended', {}),
    onError: (error: unknown) => failure.set(failureOf(error)),
  }));

  const cancel = injectMutation(() => ({
    mutationFn: (id: string) => firstValueFrom(http.delete<void>(`/api/markets/periods/${id}`)),
    onSuccess: () => succeed('cancelled', {}),
    onError: (error: unknown) => failure.set(failureOf(error)),
  }));
  return { schedule, end, cancel };
}
