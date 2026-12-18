/**
 * Contract pieces shared by several modules (quotes, policies). The Angular
 * app imports these types and lists.
 */

/**
 * API version: the app sends it in this header on every call to the BFF; the
 * BFF calls the backend's /api/{version}/... with it (v1 when absent).
 */
export const API_VERSION_HEADER = 'X-API-Version';
export const API_VERSIONS = ['v1'] as const;
export type ApiVersion = (typeof API_VERSIONS)[number];
export const API_VERSION: ApiVersion = 'v1';

export const BUSINESS_TYPES = ['OFFICE', 'RETAIL_SHOP', 'RESTAURANT', 'WORKSHOP'] as const;
export type BusinessType = (typeof BUSINESS_TYPES)[number];

export interface Money {
  readonly amount: number;
  readonly currency: string;
}

/** Zero-based page, newest first unless the endpoint says otherwise. */
export interface Page<T> {
  readonly content: readonly T[];
  readonly page: number;
  readonly size: number;
  readonly totalElements: number;
  readonly totalPages: number;
}
