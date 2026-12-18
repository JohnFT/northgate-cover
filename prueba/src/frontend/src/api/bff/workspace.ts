import { reviewFilters } from '@shared/contracts/quote.contract';
import type { Request } from 'express';
import { randomUUID } from 'node:crypto';
import type { WorkspaceData } from '../../app/core/auth/ssr-request-context';
import {
  quoteKeys,
  quoteQueries,
  policyKeys,
  policyQueries,
  type DashboardData,
} from '@shared/contracts/dashboard';
import type { Session } from './auth/repositories/session.repository';
import type { QuotesService } from './quotes';
import type { PoliciesService } from './policies';
import { quoteIdParam, quoteSearchQuery } from './quotes/validators/quotes.validation';
import { policyIdParam, policySearchQuery } from './policies/validators/policies.validation';

// A failed query leaves its own retry state without hiding other sections.
async function optional<T>(read: () => Promise<T>) {
  try {
    return await read();
  } catch {
    return null;
  }
}

export async function workspace(
  req: Request,
  session: Session,
  quotes: QuotesService,
  policies: PoliciesService,
): Promise<WorkspaceData> {
  const { user, accessToken } = session;
  // Signed in with a temporary password: the backend refuses everything but
  // changing it (403 PASSWORD_CHANGE_REQUIRED), and Angular redirects there.
  if (user.passwordChangeRequired) return { user };
  const caller = { accessToken, correlationId: randomUUID() };
  const path = req.path.replace(/\/$/, '');
  const readQuotes = user.permissions.includes('QUOTE_READ');
  const readPolicies = user.permissions.includes('POLICY_READ');
  if (!path) {
    const dashboard: DashboardData = {};
    await Promise.all([
      ...(readQuotes
        ? quoteKeys.map(async (key) => {
            dashboard[key] = await optional(() => quotes.search(caller, quoteQueries[key]));
          })
        : []),
      ...(readPolicies
        ? policyKeys.map(async (key) => {
            dashboard[key] = await optional(() => policies.search(caller, policyQueries[key]));
          })
        : []),
    ]);
    return { user, dashboard };
  }
  if (readQuotes) {
    if (path === '/quotes' || path === '/risk-review') {
      return {
        user,
        quotes: await optional(() =>
          quotes.search(
            caller,
            path === '/risk-review'
              ? {
                  ...reviewFilters[req.query['view'] === 'history' ? 'history' : 'pending'],
                  size: 10,
                }
              : { ...quoteSearchQuery.parse(req.query), page: 0, size: 10 },
          ),
        ),
      };
    }
    const id = quoteIdParam.safeParse(
      path === '/quotes/new' && user.permissions.includes('QUOTE_CREATE')
        ? req.query['from']
        : path.match(/^\/quotes\/([^/]+)$/)?.[1],
    );
    if (id.success) return { user, quote: await optional(() => quotes.findById(caller, id.data)) };
  }
  if (readPolicies) {
    if (path === '/policies')
      return {
        user,
        policies: await optional(() =>
          policies.search(caller, { ...policySearchQuery.parse(req.query), page: 0, size: 10 }),
        ),
      };
    const id = policyIdParam.safeParse(
      path.match(
        /^\/policies\/([^/]+)(?:\/(?:endorse|cancel|withdraw|endorsements\/\d+(?:\/withdraw)?|movements\/[^/]+))?$/,
      )?.[1],
    );
    if (id.success)
      return { user, policy: await optional(() => policies.findById(caller, id.data, {})) };
  }
  return { user };
}
