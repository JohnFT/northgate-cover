// @ts-check
import { readdirSync } from 'node:fs';

import eslint from '@eslint/js';
import angular from 'angular-eslint';
import tseslint from 'typescript-eslint';

/**
 * Architecture rules (README: "Every module has the same shape").
 *
 *   src/app     Angular. Never imports the server (src/api).
 *   src/shared  Contracts between the BFF and Angular. Imports nothing of either.
 *   src/api/bff One folder per module; another module is reached only through its index.ts.
 *               Inside a module: routes → middlewares/controllers → services → repositories.
 *
 * Type-only imports are allowed across layers (a controller may name Session).
 */

const BFF = 'src/api/bff';
const NOT_MODULES = new Set(['core', 'shared', 'testing']);
const bffModules = readdirSync(BFF, { withFileTypes: true })
  .filter((entry) => entry.isDirectory() && !NOT_MODULES.has(entry.name))
  .map((entry) => entry.name);

/** @param {{ group: string[], message: string }[]} patterns */
const restrict = (patterns) => ({
  '@typescript-eslint/no-restricted-imports': [
    'error',
    { patterns: patterns.map((p) => ({ ...p, allowTypeImports: false })) },
  ],
});

/** @param {{ group: string[], message: string }[]} patterns */
const restrictValues = (patterns) => ({
  '@typescript-eslint/no-restricted-imports': [
    'error',
    { patterns: patterns.map((p) => ({ ...p, allowTypeImports: true })) },
  ],
});

const otherModule = (module) =>
  bffModules
    .filter((other) => other !== module)
    .map((other) => ({
      group: [`**/${other}/*/**`, `**/${other}/${other}.*`],
      message: `Import the ${other} module only through its index.ts ('../${other}').`,
    }));

export default tseslint.config(
  { ignores: ['dist/', 'node_modules/', '.angular/', 'src/api/bff/core/backend-api.ts'] },

  {
    files: ['**/*.ts'],
    extends: [eslint.configs.recommended, ...tseslint.configs.recommended],
    rules: {
      '@typescript-eslint/no-unused-vars': [
        'error',
        { argsIgnorePattern: '^_', ignoreRestSiblings: true },
      ],
    },
  },

  {
    files: ['src/app/**/*.ts'],
    extends: [...angular.configs.tsRecommended],
    processor: angular.processInlineTemplates,
    rules: restrict([
      {
        group: ['**/api/**'],
        message: 'Angular never imports the server: use src/shared/contracts.',
      },
    ]),
  },
  {
    // Specs render the real page texts: they may build them with the BFF
    // content service. The app itself (bundled) still never imports the server.
    files: ['src/app/**/*.spec.ts', 'src/app/**/*.testing.ts'],
    rules: restrict([
      {
        regex: '/api/(?!bff/content/services/content\\.service$)',
        message: 'Angular never imports the server: use src/shared/contracts.',
      },
    ]),
  },
  {
    files: ['src/app/**/*.html'],
    extends: [...angular.configs.templateRecommended, ...angular.configs.templateAccessibility],
  },

  {
    files: ['src/shared/**/*.ts'],
    rules: restrict([
      {
        group: ['**/app/**', '**/api/**'],
        message: 'Contracts import nothing of Angular or the BFF.',
      },
      { group: ['@angular/*', 'express'], message: 'Contracts are plain types and constants.' },
    ]),
  },

  {
    files: [`${BFF}/core/**/*.ts`, `${BFF}/shared/**/*.ts`],
    ignores: ['**/*.test.ts'],
    rules: restrict([
      {
        group: bffModules
          .map((module) => `**/${module}`)
          .concat(bffModules.map((m) => `**/${m}/**`)),
        message: 'core and shared never depend on a module.',
      },
    ]),
  },

  ...bffModules.flatMap((module) => [
    {
      files: [`${BFF}/${module}/**/*.ts`],
      ignores: ['**/*.test.ts'],
      rules: restrictValues(otherModule(module)),
    },
    {
      files: [`${BFF}/${module}/controllers/**/*.ts`],
      rules: restrictValues([
        ...otherModule(module),
        { group: ['../repositories/*'], message: 'Controllers call services, not repositories.' },
      ]),
    },
    {
      files: [`${BFF}/${module}/services/**/*.ts`],
      rules: restrictValues([
        ...otherModule(module),
        {
          group: ['../controllers/*', '../middlewares/*'],
          message: 'Services never depend on the HTTP layer.',
        },
        {
          group: ['express'],
          message: 'Services never touch req/res: the controller passes plain values.',
        },
      ]),
    },
    {
      files: [`${BFF}/${module}/repositories/**/*.ts`],
      rules: restrictValues([
        ...otherModule(module),
        {
          group: ['../controllers/*', '../middlewares/*', '../services/*'],
          message: 'Repositories are the bottom layer.',
        },
        { group: ['express'], message: 'Repositories never touch req/res.' },
      ]),
    },
  ]),
);
