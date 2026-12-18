# CI/CD on GitHub

How code goes from a branch to production: the branch model, the two GitHub
Actions workflows, the rules that protect `main`, and how GitHub reaches AWS
without stored keys.

```
feature/* ──merge──► develop ──PR──► main ──push──► Deploy ──► EC2
                                      │
                                      └─ CI (required checks) must be green
```

| Piece | File / place | Runs on |
|---|---|---|
| CI | [.github/workflows/ci.yml](../.github/workflows/ci.yml) | pull requests into `main`, manual |
| CD | [.github/workflows/deploy.yml](../.github/workflows/deploy.yml) | push to `main` (the merge), manual |
| Ruleset `Main` | GitHub → Settings → Rules → Rulesets | every change to `main` |
| Environment `production` | GitHub → Settings → Environments | the deploy job |
| Repository variables | GitHub → Settings → Secrets and variables → Actions → Variables | the deploy workflow |
| AWS side (OIDC, role, SSM document) | [deploy/ec2/github/](../deploy/ec2/github/), [EC2 guide step 15](../deploy/ec2/README.md#step-15-continuous-deployment-from-github-optional) | AWS account |

## 1. Branch model

- Work happens on short branches (`feat/…`, `fix/…`, `docs/…`, `ci/…`,
  `test/…`) created from `develop`.
- A finished branch is merged into `develop` with `--no-ff`, so each feature
  stays visible as one merge commit.
- `develop` reaches `main` only through a **pull request**. That pull request
  is what runs CI and, once merged, what deploys.
- Nothing is pushed directly to `main`: the ruleset rejects it.

## 2. CI — `ci.yml`

**Triggers.** `pull_request` into `main` and `workflow_dispatch` (Actions → CI
→ Run workflow). Pushes to `develop` or feature branches do **not** run it:
the free Actions minutes are kept for what is about to reach production.
`concurrency` cancels an older run of the same branch when a new commit
arrives. The token is read-only (`permissions: contents: read`).

**Jobs.** The first three run in parallel; the regression job runs only when
all three pass.

| Job (check name) | Runner | What it does |
|---|---|---|
| `Main backend tests` | ubuntu-latest | `./gradlew test` in `prueba/src/backend` (Java 21, unit + Testcontainers integration tests: PostgreSQL, RabbitMQ, Redis). Uploads the HTML report on failure. |
| `Simple backend tests` | ubuntu-latest | Same for `prueba/src/simple-backend`. |
| `Frontend tests and build (BFF + Angular)` | ubuntu-latest | `npm ci`, BFF tests, Angular tests, production build (Node 24, npm cache). |
| `Regression (whole stack in Docker)` | ubuntu-24.04-arm | Starts everything with `./preview.sh` and runs the end-to-end checks below. |

Regression steps, in order:

1. `./preview.sh`: both backends, the BFF/SSR server, PostgreSQL, RabbitMQ,
   Redis and Mailpit, built from source, waiting until all are healthy.
2. `preview/check.mjs`: sign-in, queries, server-rendered pages, sign-out.
3. `preview/sync-check.mjs`: two-way event sync between the two backends.
4. Playwright main flows ([prueba/tests/e2e](../prueba/tests/e2e/README.md))
   against both backends and at phone size, with screenshot comparison.
   The runner is ARM because the screenshot baselines are made on ARM Macs.
5. Accessibility: axe-core WCAG 2.1 A/AA scan of every main screen (tests
   tagged `@a11y`). It runs even if step 4 failed, because the two results
   are independent; a serious or critical violation fails the build.
6. On failure: the Playwright report and screenshots are uploaded as an
   artifact (7 days) and the last 200 lines of every service log are printed.

**Maven Central rate limits.** Maven Central often answers HTTP 429 to
GitHub runners, and the Gradle cache is only saved from `main`, where CI does
not run, so pull requests download the newest dependencies every time. Both
backend jobs therefore resolve through Google's mirror of Maven Central first
([`.github/gradle/maven-mirror.init.gradle.kts`](../.github/gradle/maven-mirror.init.gradle.kts),
passed with `--init-script`; Maven Central stays as the fallback) and download
and compile in their own step with up to 3 attempts. Local builds are
unchanged. If all three attempts fail, rerun the failed job.

## 3. Rules — ruleset `Main`

Branch ruleset on `refs/heads/main`, enforcement **active**, no bypass actors
(not even the repository owner):

| Rule | Setting | Why |
|---|---|---|
| Restrict deletions | on | `main` cannot be deleted. |
| Block force pushes | on | History on `main` cannot be rewritten. |
| Require a pull request | 0 approvals required; merge, squash or rebase allowed | Every change arrives through a PR, so CI runs on it. One-person project, hence no mandatory reviewer. |
| Require status checks | `Main backend tests`, `Simple backend tests`, `Frontend tests and build (BFF + Angular)`, `Regression (whole stack in Docker)` (source: GitHub Actions) | A PR cannot be merged until the four CI jobs are green. |

Because the deploy does not repeat the tests, **this ruleset is what keeps
untested code out of production**.

> Renaming a CI job renames its check. The ruleset then waits for a check
> that never arrives and blocks every PR: update the ruleset in the same
> change.

## 4. CD — `deploy.yml`

**Triggers.** `push` to `main` (that is, a merged PR) and `workflow_dispatch`.
`concurrency: deploy-production` with `cancel-in-progress: false`: two merges
in a row deploy one after the other, never at the same time.

**Permissions.** `contents: read` and `id-token: write` (needed to ask GitHub
for the OIDC token that AWS exchanges for temporary credentials).

```
images (matrix: backend, simple-backend, frontend)          deploy
  checkout ─► AWS creds (OIDC) ─► ECR login ─► buildx  ──►  AWS creds (OIDC)
  ─► build linux/arm64 ─► push northgate-<svc>:<sha>        ─► SSM send-command northgate-update tag=<sha>
                                                            ─► wait for the command, print its output
                                                            ─► curl $PUBLIC_URL/login until it answers
```

- **images**: three parallel jobs on an ARM runner (the EC2 machine is a
  Graviton `t4g.small`). Each image is tagged with the full commit SHA, and
  the Docker layer cache lives in the GitHub Actions cache (`type=gha`), one
  scope per service.
- **deploy**: uses the `production` environment, so every deploy shows up in
  the repository's *Deployments* list with the public URL. It runs the SSM
  document `northgate-update`, which only executes
  `update.sh <tag>` on the machine (pull the images with that tag, restart
  the stack), and fails if the command does not end in `Success` or the login
  page does not answer within 5 minutes.
- **Rollback**: run `update.sh` on the machine with an older commit SHA (EC2
  guide, step 12); every deployed image stays in ECR.

## 5. How GitHub reaches AWS without keys

No AWS access key is stored in GitHub. The chain is:

1. **OIDC provider** `token.actions.githubusercontent.com` registered once in
   the AWS account.
2. **IAM role** `northgate-github-deploy` whose trust policy
   ([github-trust-policy.json](../deploy/ec2/github/github-trust-policy.json))
   accepts only tokens for this repository with subject
   `…:ref:refs/heads/main` (the image jobs) or `…:environment:production`
   (the deploy job). A run from any other branch or fork cannot assume it.
3. **Permissions of that role**
   ([github-deploy-policy.json](../deploy/ec2/github/github-deploy-policy.json)):
   push to the `northgate-*` ECR repositories, and run **one** SSM document
   on **one** instance.
4. **SSM document** `northgate-update`
   ([ssm-update-document.json](../deploy/ec2/github/ssm-update-document.json)):
   its only parameter is `tag`, validated against `^[0-9a-f]{7,40}$`, so no
   other command can be injected. SSH (port 22) stays closed; every run is
   logged in SSM and CloudTrail.

**Repository variables** (identifiers, not secrets, so they are *variables*,
and the repository has no Actions secrets):

| Variable | Example |
|---|---|
| `AWS_DEPLOY_ROLE_ARN` | `arn:aws:iam::123456789012:role/northgate-github-deploy` |
| `AWS_REGION` | `us-east-1` |
| `EC2_INSTANCE_ID` | `i-0123456789abcdef0` |
| `PUBLIC_URL` | `http://203.0.113.10` |

The one-time setup commands are in
[step 15 of the EC2 guide](../deploy/ec2/README.md#step-15-continuous-deployment-from-github-optional).

**Other repository security settings:** secret scanning and push protection
are on, so a commit containing a recognised credential is rejected at push
time.

## 6. Day to day

```sh
# open the release PR (develop → main) and watch CI
gh pr create --base main --head develop --fill
gh pr checks --watch

# after merging, follow the deploy
gh run watch

# run either workflow by hand
gh workflow run CI --ref develop
gh workflow run Deploy --ref main
```

If `develop` is deleted on GitHub when the PR is merged (the *Delete branch*
button), push it again with `git push -u origin develop`.

## 7. Decisions and trade-offs

- **CI only on PRs into `main`**: saves Actions minutes; the cost is that a
  broken `develop` is found at PR time, not at push time. Run the suites
  locally (or `gh workflow run CI --ref develop`) before opening the PR.
- **Deploy does not re-run CI**: the merge commit was already tested on the
  PR. The required checks make that a guarantee, not a convention.
- **0 required approvals**: single maintainer. In a team, raise it to 1 and
  enable *dismiss stale approvals*.
- **Plain HTTP and one machine**: the cheapest deploy for the exercise;
  [deploy/aws/README.md](../deploy/aws/README.md) describes the ECS Fargate
  path for production.
