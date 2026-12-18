import { LOCALES, PAGE_IDS } from '@shared/contracts/content.contract';
import {
  correlationHeader,
  jsonResponse,
  problemResponse,
  type OpenApiModuleDocs,
} from '../../core/docs';

export const contentOpenApi: OpenApiModuleDocs = {
  tags: [{ name: 'Content', description: 'Texts, formats and permissions of each page' }],
  paths: {
    '/api/content/pages/{page}': {
      get: {
        tags: ['Content'],
        summary: 'Page content',
        description:
          'Public. The texts of a page in the chosen language (locale query, then the ng-locale cookie, then Accept-Language), how to format money and dates, and which of the page actions the signed-in user may offer (all false when signed out). The backend still authorizes every call.',
        parameters: [
          correlationHeader,
          { name: 'page', in: 'path', required: true, schema: { type: 'string', enum: PAGE_IDS } },
          { name: 'locale', in: 'query', schema: { type: 'string', enum: [...LOCALES] } },
        ],
        responses: {
          '200': jsonResponse('Page content', 'PageContent'),
          '400': problemResponse('VALIDATION_ERROR'),
        },
      },
    },
  },
  schemas: {
    PageContent: {
      type: 'object',
      required: ['page', 'locale', 'texts', 'common', 'format', 'permissions', 'backends'],
      properties: {
        page: { type: 'string', enum: PAGE_IDS },
        locale: { type: 'string', enum: [...LOCALES] },
        texts: { type: 'object', description: 'The page texts; placeholders in braces' },
        common: { type: 'object', description: 'Texts shared by every page (statuses, actions)' },
        format: {
          type: 'object',
          required: ['locale', 'currency', 'timeZone'],
          properties: {
            locale: { type: 'string', example: 'es-ES' },
            currency: { type: 'string', example: 'EUR' },
            timeZone: { type: 'string', example: 'UTC' },
          },
        },
        backends: {
          type: 'array',
          items: { type: 'string', enum: ['current', 'simple'] },
          description: 'Backends a sign-in can choose, the default first',
        },
        permissions: {
          type: 'object',
          additionalProperties: { type: 'boolean' },
          example: { createQuote: true, issuePolicy: false },
        },
      },
    },
  },
};
