import { expect, it, vi } from 'vitest';
import { HttpClient } from '../../core/http-client';
import { PoliciesRepository } from '../repositories/policies.repository';
import { PoliciesService } from '../services/policies.service';
import { simulateEndorseBody, simulateCancelBody } from '../validators/policies.validation';

const caller = { accessToken: 'agent', correlationId: 'request' };
const effectiveDate = '2027-09-01';

it.each(['endorsements', 'cancel'])(
  'forwards %s simulations without reason or idempotency key',
  async (path) => {
    const client = new HttpClient({ baseUrl: 'https://example.invalid', timeoutMs: 1000 });
    const send = vi.spyOn(client, 'send').mockResolvedValue(Response.json({ remainingDays: 122 }));
    const service = new PoliciesService(new PoliciesRepository(client));
    const input = { effectiveDate, insuredValue: 120000, reason: 'discard' };
    const result =
      path === 'cancel'
        ? await service.simulateCancel(caller, 'id', simulateCancelBody.parse(input))
        : await service.simulateEndorse(caller, 'id', simulateEndorseBody.parse(input));
    expect(result.remainingDays).toBe(122);
    expect(send).toHaveBeenCalledWith({
      path: '/api/policies/id/' + path + '/simulation',
      method: 'POST',
      headers: { Authorization: 'Bearer agent' },
      body: path === 'cancel' ? { effectiveDate } : { effectiveDate, insuredValue: 120000 },
      correlationId: 'request',
      timeoutMs: undefined,
    });
  },
);
