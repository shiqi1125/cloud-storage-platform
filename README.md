# cloud-storage-platform

A multi-tenant file storage platform: folders and files with versions and a
trash, resumable uploads of large files straight to S3, share links, and
full-text search over file names and contents. It is built as seven Spring Boot
services on Kubernetes, with Terraform for AWS infrastructure and Ansible for
cluster provisioning.

## Architecture

```mermaid
flowchart LR
  client([Browser / API client])
  alb[AWS ALB]
  gw[gateway-service]
  auth[auth-service]
  meta[metadata-service]
  up[upload-service]
  share[share-service]
  search[search-service]
  idx[indexer-service]
  pg[(PostgreSQL)]
  redis[(Redis)]
  kafka[[Kafka]]
  dbz[Debezium]
  os[(OpenSearch)]
  s3[(Amazon S3)]

  client --> alb --> gw
  gw --> auth & meta & up & share & search
  client -. presigned PUT/GET .-> s3
  up --> s3
  up --> redis
  up -- register --> meta
  share -- file lookup --> meta
  auth & meta & share --> pg
  meta -- file.uploaded --> kafka
  pg -- WAL --> dbz -- cdc.storage.public.files --> kafka
  kafka --> idx -- file.content.extracted --> kafka
  idx --> s3
  kafka --> search --> os
```

| service | responsibility |
|---|---|
| **gateway-service** | Single entry point (Spring Cloud Gateway). Verifies access tokens, strips spoofed identity headers and forwards the caller's tenant, user and roles; per-tenant Redis rate limiting; retries for idempotent reads |
| **auth-service** | Tenants, users and roles (owner/admin/member/viewer); BCrypt passwords; short-lived JWT access tokens plus rotating refresh tokens with reuse detection; login throttling |
| **metadata-service** | Folders (materialized paths), files, version history, trash with scheduled purge, per-tenant quotas; publishes `file.uploaded` after commit |
| **upload-service** | Resumable multipart uploads to S3 with presigned URLs, per-part SHA-256 checksums, Redis-backed sessions and distributed locks, and content deduplication |
| **share-service** | Presigned download URLs and public share links with expiry, optional password and download limits |
| **search-service** | OpenSearch index kept in sync by Debezium CDC; search, suggestions and facets; MCP tools for an LLM file assistant |
| **indexer-service** | Kafka worker that extracts text with Apache Tika, with non-blocking retry topics and a dead-letter topic |

A `common` module holds the JWT code, tenant context, RBAC annotation, error
model, event types and content-addressed storage keys.

## Features

### Multi-tenancy and access control
- Every table and index document carries a `tenant_id`, and every query filters
  on it. The gateway is the only component that reads tokens; services trust
  the identity headers it sets, and a NetworkPolicy makes the gateway the only
  way in.
- `@RequireRole(Role.MEMBER)` on controllers and methods enforces the role
  hierarchy (owner > admin > member > viewer).
- Refresh tokens are stored hashed and rotate on every use. Presenting an
  already-rotated token revokes the whole token family. Changing a password or
  role revokes existing sessions.

### Uploads
- **Resumable.** `POST /uploads` opens a session (S3 multipart upload plus a
  Redis record) and returns the part size and count. Clients upload parts
  in parallel straight to S3 with presigned URLs. `GET /uploads/{id}` asks S3
  which parts it already has, so after a crash only the missing parts are
  re-sent. Open uploads can be listed and resumed from another device.
- **Integrity.** Every part is signed with its SHA-256 checksum, which S3
  verifies. On completion the service checks part sizes and checksums and the
  final object size before registering the file.
- **Deduplication.** Objects are content-addressed per tenant
  (`t/{tenant}/{sha256}`). If the tenant already stores the bytes, the upload
  completes instantly without transferring anything. Copies and restored
  versions share objects, and an object is deleted only when nothing references
  it.
- **Distributed locks** (Redisson) make session creation for the same content
  and completion of an upload safe across replicas and client retries.
- **Part sizing strategies.** `fixed` or `adaptive`: the adaptive strategy
  grows parts with the file size so the 10,000-part S3 limit is never reached.
  Files up to 20 GB are supported by default.

### Files and folders
- Create, rename and move folders. Descendant paths and the files below them
  are rewritten in one transaction.
- Rename, move, copy (metadata only, shared object), version history and
  restore of any earlier version, with old versions pruned beyond a limit.
- Trash with restore (back to the root if the folder is gone, renamed on name
  clashes), permanent delete, empty trash, and a nightly purge after the
  retention period.
- Quotas are charged under a row lock, so concurrent uploads cannot overshoot.

### Sharing and downloads
- Downloads are presigned S3 GET URLs with the original filename, so bytes
  never pass through the services.
- Share links are random tokens stored hashed, with optional expiry, password
  (BCrypt, with brute-force lockout) and download limit. The limit is enforced
  atomically in a conditional UPDATE.

### Search
- **Change data capture:** Debezium streams the `files` table from the
  PostgreSQL WAL into Kafka. The search service applies each batch to
  OpenSearch with one bulk request after collapsing it to the latest change per
  file. Renames, moves, new versions, trash and purges all reach search without
  any dual writes in the metadata service. Offsets are committed only after a
  successful bulk.
- **Content indexing:** the indexer downloads new files and extracts text (PDF,
  Office, text formats) under a time limit. Failures go to retry topics with
  backoff (`.retry-0/1/2`) so they never block the partition. Permanent
  failures land in `file.uploaded.DLT`, which can be inspected and replayed
  through `/admin/dlt`.
- **Queries:** relevance-ranked search across names (with prefix matching and
  typo tolerance) and contents, with highlighted passages; filters for folder
  subtree, type, modified date and size; sort by relevance, date, size or name;
  name suggestions; facet counts.
- **MCP tools:** `search_files` and `recent_files` are exposed over the Model
  Context Protocol (`/api/mcp/sse`), so a RAG-based file assistant can find
  documents and quote passages. It sees only what the signed-in user can see.

### Design patterns
- **Strategy + Factory** for storage backends (`StorageBackendFactory` picks
  S3 Standard, S3 Standard-IA or the local filesystem), for upload part sizing
  (`PartSizingFactory`), and for content parsers (`ContentParserFactory`).
- **Transactional outbox-style publishing:** events are raised inside the
  transaction and sent to Kafka only after commit.

## API overview

All routes go through the gateway under `/api`.

| area | endpoints |
|---|---|
| auth | `POST /auth/register` `POST /auth/login` `POST /auth/refresh` `POST /auth/logout` `GET /auth/me` `PUT /auth/me/password` |
| tenant | `GET/PATCH /tenants/current` `GET/POST /tenants/current/users` `PATCH /tenants/current/users/{id}/role` `DELETE /tenants/current/users/{id}` |
| folders | `POST /folders` `GET /folders/root` `GET/PATCH/DELETE /folders/{id}` `GET /folders/{id}/breadcrumbs` |
| files | `GET /files/recent` `GET/PATCH/DELETE /files/{id}` `POST /files/{id}/copy` `GET /files/{id}/versions` `POST /files/{id}/versions/{v}/restore` |
| trash, quota | `GET /trash` `POST /trash/{id}/restore` `DELETE /trash/{id}` `DELETE /trash` `GET /quota` |
| uploads | `POST /uploads` `GET /uploads` `GET /uploads/{id}` `POST /uploads/{id}/parts/urls` `PUT /uploads/{id}/parts/{n}` `POST /uploads/{id}/complete` `DELETE /uploads/{id}` |
| sharing | `GET /downloads/{fileId}` `POST/GET /shares` `PATCH/DELETE /shares/{id}` `GET /shares/public/{token}` `POST /shares/public/{token}/download` |
| search | `GET /search` `GET /search/suggest` `GET /search/facets` |

Service-to-service endpoints live under `/internal` in metadata-service. The
gateway does not route them, and the NetworkPolicy limits who can call them.

## Running locally

Requirements: Docker with Compose, JDK 21 and Maven for development builds.

```sh
docker compose up -d --build          # infrastructure + all services
scripts/register-connector.sh         # start the Debezium connector
```

The gateway is on `http://localhost:8080`, MinIO on `:9001`, OpenSearch on
`:9200`, Kafka Connect on `:8083`.

```sh
curl -s localhost:8080/api/auth/register -H 'content-type: application/json' -d '{
  "tenantName": "Acme", "tenantSlug": "acme",
  "email": "ana@acme.test", "password": "correct-horse-battery"}'
```

Build and test without Docker:

```sh
mvn -B verify
```

## Deployment

```
deploy/
  terraform/    VPC, subnets tagged for the ALB, EC2 nodes, IAM, S3 bucket
                (encryption, CORS, lifecycle rule that aborts stale multipart uploads)
  ansible/      kubeadm cluster on the EC2 nodes, Calico, AWS Load Balancer
                Controller, metrics-server, Prometheus/Grafana, app release
  helm/         one chart for all services: Deployments with probes and graceful
                shutdown, HPAs, PodDisruptionBudgets, NetworkPolicies, ALB Ingress
  debezium/     CDC connector definition
```

A full environment is created with one command. Terraform provisions the
machines, the Ansible inventory is generated from its outputs, Ansible builds
the cluster and installs the chart, and the script finally checks health
through the ALB:

```sh
scripts/bootstrap-env.sh staging
```

Application-only releases on an existing cluster:

```sh
cd deploy/ansible && ansible-playbook deploy-app.yml -e image_tag=<git sha>
```

## Observability

Every service exposes Prometheus metrics at `/actuator/prometheus`, scraped by
the kube-prometheus-stack installed by Ansible. Custom metrics include CDC lag
from database commit to index (`search.cdc.lag`), applied index changes,
extraction time per parser, skipped files and dead-lettered messages. Logs carry
`requestId`, `tenantId` and `userId` through MDC, and the request id is
propagated from the gateway.

## Load testing

`loadtest/upload_download.js` is a k6 script mixing folder listing, search,
download URL requests and complete small-file uploads at fixed arrival rates,
with latency and error-rate thresholds.

```sh
k6 run -e BASE_URL=https://files.staging.example.com -e EMAIL=... -e PASSWORD=... \
  loadtest/upload_download.js
```
