# Deploying the server

The server ships as a Docker image (multi-stage, `installDist`) and is set up to
deploy to [Fly.io](https://fly.io). Postgres lives on Supabase, not Fly. There
is no auth: the server has no users. See "No accounts" in AGENTS.md.

## Deployment is disabled until hosting is configured

Both GitHub server deployment workflows were disabled on December 20, 2026 at
the owner's request. The configured Sodogku Fly apps are unavailable in the
current account, and the repository has no `FLY_API_TOKEN_DEV` or
`FLY_API_TOKEN_PROD` secrets. Android and iOS releases continue independently.

Keep the workflow files and Fly configuration for later setup. Once the apps,
database connections and app-scoped deploy tokens are configured and verified,
re-enable the workflows explicitly:

```shell
gh workflow enable server-deploy.yml --repo Elijah-Dangerfield/Sodogku
gh workflow enable server-deploy-prod.yml --repo Elijah-Dangerfield/Sodogku
```

## Two environments

The template ships a dev/prod pair with a load-bearing naming convention:

| | app name | config | deploys |
|---|---|---|---|
| dev | `<yourapp>-server-dev` | `fly.toml` | automatically, on every merge to `main` touching server paths |
| prod | `<yourapp>-server-prod` | `fly.prod.toml` | manually triggered, behind a GitHub Environment approval gate |

The `-dev`/`-prod` suffix matters: the server derives its `environment` tag
(Sentry + OTel) from `FLY_APP_NAME` — any app name ending in `-prod` reports
`prod`, everything else reports `dev`. Point each app at its own Supabase
project so a dev migration can never touch prod data.

The staged CI workflows (`server-deploy.yml` dev-auto, `server-deploy-prod.yml`
prod with a `confirm: "prod"` input + environment approval) wire this split
end-to-end — see SETUP.md for the GitHub secrets.

## Prerequisites

- [`flyctl`](https://fly.io/docs/flyctl/install/) installed and `fly auth login`
- A Supabase project per environment (for `DATABASE_URL`)

## One-time setup (repeat per environment)

```bash
# 1. Pick app names and update `app = '…'` in apps/server/fly.toml and fly.prod.toml.
fly apps create your-server-name-dev
fly apps create your-server-name-prod

# 2. Set secrets (injected as env at runtime — never baked into the image).
fly secrets set \
  DATABASE_URL='postgresql://postgres:<url-encoded-pw>@db.<ref>.supabase.co:5432/postgres' \
  -a your-server-name-dev

# 3. Deploy from the repo root (the Dockerfile COPYs repo-root paths).
fly deploy --config apps/server/fly.toml --remote-only

# 4. Verify.
curl https://your-server-name-dev.fly.dev/_health   # {"ok":true}
```

`--remote-only` builds on Fly's builders, so you don't need local Docker. To
enable observability later, `fly secrets set SENTRY_DSN=… OTEL_EXPORTER_OTLP_ENDPOINT=…`.

## Steady state

Dev re-deploys automatically from CI on merge (or manually with
`fly deploy --config apps/server/fly.toml`). Prod deploys only through the
approval-gated workflow (or `fly deploy --config apps/server/fly.prod.toml`
in a pinch). CI authenticates with a deploy token per app:
`fly tokens create deploy -a your-server-name-dev`.

Day-to-day: `fly logs`, `fly status`, `fly ssh console`, `fly releases` (and
`fly releases rollback` to revert).

## Server build slimming (`serverOnly`)

This is a KMP monorepo; the server is one Gradle module among Android/iOS
clients. The Docker build passes `-DserverOnly=true`, which makes
[`settings.gradle.kts`](../../settings.gradle.kts) include **only** `:apps:server`
— so the image build needs no Android SDK or Kotlin/Native toolchain. (The flag
name is project-agnostic on purpose, so renaming the project can't desync it from
the Dockerfile.)

The server currently has no `:libraries:*` dependencies. If you add one, the
Docker build fails at configuration with "project not found" until you (a) add an
always-included `include(":libraries:foo")` in `settings.gradle.kts` and (b) add
a `COPY libraries/foo/ libraries/foo/` line to the [Dockerfile](Dockerfile).

## Build the image locally (optional)

```bash
# From the repo root:
docker build -f apps/server/Dockerfile -t sodogku-server .
docker run --rm -p 8080:8080 -e DATABASE_URL=... sodogku-server
```

## Environment & secrets

All config is env vars (see [`.env.example`](.env.example) and
[`README.md`](README.md#environment-variables)). In prod, set them via
`fly secrets set`; OS env always wins over the local `.env` file. `DATABASE_URL`
is the one that unlocks the full feature set — the server boots without it
(limited mode) so a misconfigured deploy still answers `/_health`.

## Notes

- **Memory**: `JAVA_OPTS` in `fly.toml` is tuned for a 512MB machine. Bump both
  the heap and the VM `memory` together if you add heavy dependencies.
- **Region**: set `primary_region` close to your Supabase database.
- **Warm baseline**: `min_machines_running = 1` avoids a slow JVM cold-start on
  the first request; set it to `0` to scale to zero if cold latency is fine.
