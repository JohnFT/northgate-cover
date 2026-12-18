import { randomUUID } from 'node:crypto';

import { STATUS_CODES } from 'node:http';

import type { ErrorRequestHandler, RequestHandler } from 'express';
import { rateLimit } from 'express-rate-limit';
import { z } from 'zod';

import {
  API_VERSION,
  API_VERSION_HEADER,
  API_VERSIONS,
  type ApiVersion,
} from '@shared/contracts/common.contract';

import { HEADERS } from '../shared/constants';
import { BffError, type FieldError } from '../shared/errors';

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

/** Accepts the caller's X-Correlation-ID (UUID) or generates one; echoes it back. */
export const correlationId: RequestHandler = (req, res, next) => {
  const header = req.get(HEADERS.correlationId);
  const id = header && UUID.test(header) ? header.toLowerCase() : randomUUID();
  res.locals['correlationId'] = id;
  res.set(HEADERS.correlationId, id);
  next();
};

/**
 * One JSON line per /api request when LOG_FORMAT=json (the Docker stacks), for
 * Loki/Grafana: same correlationId the backends log, so one query finds the
 * whole request. Off by default to keep local and test output quiet.
 */
export const accessLog: RequestHandler = (req, res, next) => {
  if (process.env['LOG_FORMAT'] !== 'json') {
    next();
    return;
  }
  const started = process.hrtime.bigint();
  res.on('finish', () => {
    const status = res.statusCode;
    const path = req.originalUrl.split('?')[0];
    console.log(
      // Same nested ECS shape as the Spring Boot backends' JSON logs.
      JSON.stringify({
        '@timestamp': new Date().toISOString(),
        log: { level: status >= 500 ? 'ERROR' : status >= 400 ? 'WARN' : 'INFO' },
        service: { name: 'northgate-bff' },
        message: `${req.method} ${path} ${status}`,
        http: { request: { method: req.method }, response: { status_code: status } },
        url: { path },
        event: { duration_ms: Number(process.hrtime.bigint() - started) / 1e6 },
        correlationId: res.locals['correlationId'],
      }),
    );
  });
  next();
};

/** The X-API-Version the app asked for (v1 when absent); another value is a 400. */
export const apiVersion: RequestHandler = (req, res, next) => {
  const header = req.get(API_VERSION_HEADER)?.toLowerCase() ?? API_VERSION;
  if (!(API_VERSIONS as readonly string[]).includes(header)) {
    next(
      BffError.validation(`Unsupported API version ${header}`, [
        {
          field: API_VERSION_HEADER,
          code: 'UNSUPPORTED_API_VERSION',
          message: `must be one of ${API_VERSIONS.join(', ')}`,
        },
      ]),
    );
    return;
  }
  res.locals['apiVersion'] = header as ApiVersion;
  next();
};

/** API responses are never cached. */
export const noStore: RequestHandler = (_req, res, next) => {
  res.set('Cache-Control', 'no-store');
  next();
};

/**
 * Parses a value with a Zod schema: the parsed (normalized) value, or a 400
 * VALIDATION_ERROR with every invalid field in `errors[]` (the backend's
 * shape; `_global` when the whole value is wrong). The backend still validates.
 */
export function parse<T>(schema: z.ZodType<T>, value: unknown): T {
  const result = schema.safeParse(value);
  if (!result.success) {
    const errors: FieldError[] = result.error.issues.map(({ path, code, message }) => ({
      field: path.length > 0 ? path.join('.') : '_global',
      code,
      message,
    }));
    const detail = errors
      .map(({ field, message }) => (field === '_global' ? message : `${field}: ${message}`))
      .join('; ');
    throw BffError.validation(detail, errors);
  }
  return result.data;
}

/** Per endpoint: replaces req.body with its parsed value. */
export function validateBody(schema: z.ZodType): RequestHandler {
  return (req, _res, next) => {
    req.body = parse(schema, req.body);
    next();
  };
}

/**
 * Attempts per client IP, per instance. For login it slows password guessing
 * at the edge; the backend's credential lock stays authoritative.
 */
export function rateLimitPerClient(options: {
  readonly max: number;
  readonly windowMs: number;
}): RequestHandler {
  return rateLimit({
    windowMs: options.windowMs,
    limit: options.max,
    standardHeaders: 'draft-8',
    legacyHeaders: false,
    handler: (_req, _res, next) => next(BffError.tooManyRequests()),
  });
}

/** Unknown /api route: 404, never the SSR fallback. */
export const notFound: RequestHandler = () => {
  throw BffError.notFound();
};

/**
 * The only place errors become HTTP responses: RFC 9457 Problem Details in
 * the backend's shape (type urn:northgate:error:<code>, title = HTTP reason,
 * detail = message, errors[] for VALIDATION_ERROR), so the SPA reads one format.
 */
export const errorHandler: ErrorRequestHandler = (error, req, res, next) => {
  if (res.headersSent) {
    next(error);
    return;
  }
  const correlationId = res.locals['correlationId'] as string | undefined;
  const failure = toBffError(error);

  if (failure.status >= 500) {
    console.error(
      `[bff] ${failure.message} (correlationId=${correlationId})`,
      failure.cause ?? error,
    );
  }
  res.status(failure.status).type('application/problem+json');

  // Backend 4xx Problem Details pass through unchanged.
  if (failure.backendProblem && typeof failure.backendProblem === 'object') {
    res.json(failure.backendProblem);
    return;
  }
  res.json({
    type: `urn:northgate:error:${failure.code.toLowerCase().replaceAll('_', '-')}`,
    title: STATUS_CODES[failure.status] ?? 'Error',
    status: failure.status,
    detail: failure.message,
    instance: req.originalUrl.split('?')[0],
    code: failure.code,
    correlationId,
    timestamp: new Date().toISOString(),
    ...(failure.errors.length > 0 ? { errors: failure.errors } : {}),
  });
};

function toBffError(error: unknown): BffError {
  if (error instanceof BffError) {
    return error;
  }
  // express.json() rejects malformed bodies with a 4xx status.
  const status = (error as { status?: number } | null)?.status;
  if (typeof status === 'number' && status >= 400 && status < 500) {
    return new BffError(400, 'INVALID_REQUEST', 'Malformed request');
  }
  return new BffError(500, 'INTERNAL_ERROR', 'Unexpected error', undefined, error);
}
