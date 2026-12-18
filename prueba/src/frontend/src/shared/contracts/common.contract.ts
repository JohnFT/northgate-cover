/**
 * Contract pieces shared by several modules (quotes, policies). The Angular
 * app imports these types and lists.
 */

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
