import { expect, it, vi } from 'vitest';
import { HttpClient } from '../../core/http-client';
import { QuotesRepository } from '../repositories/quotes.repository';
import { QuotesService } from '../services/quotes.service';

it('forwards the simulation unchanged with a bearer token and no command key', async () => {
  const client = new HttpClient({ baseUrl: 'https://example.invalid', timeoutMs: 1000 });
  const response = { marketId: 'TEST', options: [{ annualPremium: 192.37 }] };
  const send = vi.spyOn(client, 'send').mockResolvedValue(Response.json(response));
  const service = new QuotesService(new QuotesRepository(client));
  const caller = { accessToken: 'test', correlationId: 'correlation' };
  const body = { businessType: 'OFFICE' as const, insuredValues: [10000] };
  expect(await service.simulate(caller, body)).toEqual(response);
  expect(send).toHaveBeenCalledWith({
    method: 'POST',
    path: '/api/quotes/simulations',
    headers: { Authorization: 'Bearer test' },
    correlationId: caller.correlationId,
    body,
    timeoutMs: undefined,
  });
});

it('reads active markets without a command key', async () => {
  const client = new HttpClient({ baseUrl: 'https://example.invalid', timeoutMs: 1000 });
  const result = { defaultCurrency: 'EUR', markets: [{ currency: 'COP' }] };
  const send = vi.spyOn(client, 'send').mockResolvedValue(Response.json(result));
  const service = new QuotesService(new QuotesRepository(client));
  expect(await service.markets({ accessToken: 'test', correlationId: 'request' })).toEqual(result);
  expect(send).toHaveBeenCalledWith(
    expect.objectContaining({
      path: '/api/quotes/markets',
      headers: { Authorization: 'Bearer test' },
    }),
  );
});
