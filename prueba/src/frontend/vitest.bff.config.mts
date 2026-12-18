import { fileURLToPath } from 'node:url';

import { defineConfig } from 'vitest/config';

/** BFF (Node) tests: `npm run test:bff`. Angular component tests use `ng test`. */
export default defineConfig({
  resolve: {
    alias: { '@shared': fileURLToPath(new URL('./src/shared', import.meta.url)) },
  },
  test: {
    environment: 'node',
    include: ['src/api/bff/**/*.test.ts', 'src/api/analytics.test.ts'],
  },
});
