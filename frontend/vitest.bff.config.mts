import { defineConfig } from 'vitest/config';

/** BFF (Node) tests: `npm run test:bff`. Angular component tests use `ng test`. */
export default defineConfig({
  test: {
    environment: 'node',
    include: ['src/api/bff/**/*.test.ts'],
  },
});
