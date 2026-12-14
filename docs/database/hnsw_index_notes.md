# KV-134 — PGVector index: why HNSW, and the parameters actually in use

## Configuration in the repo

`backend/src/main/resources/application.properties`

```properties
spring.ai.vectorstore.pgvector.initialize-schema=true
spring.ai.vectorstore.pgvector.dimensions=1536
spring.ai.vectorstore.pgvector.distance-type=cosine_distance
spring.ai.vectorstore.pgvector.index-type=hnsw
spring.ai.vectorstore.pgvector.table-name=agricultural_vectors
```

Spring AI 2.0.1 (`PgVectorStore.afterPropertiesSet`) turns this into:

```sql
CREATE TABLE IF NOT EXISTS public.agricultural_vectors (
  id uuid PRIMARY KEY, content text, metadata json, embedding vector(1536));
CREATE INDEX IF NOT EXISTS agricultural_vectors_index
  ON public.agricultural_vectors USING HNSW (embedding vector_cosine_ops);
```

There is **no `WITH (m = …, ef_construction = …)` clause**, and the repo sets no
`hnsw.ef_search`, so pgvector's built-in defaults are what run.

## Parameters read from a live database (13 Dec 2026)

Read from PostgreSQL 16 + pgvector 0.6.0 after the backend created its schema
(not assumed from documentation):

| Parameter | How it was read | Value |
|---|---|---|
| Index definition | `select indexdef from pg_indexes where tablename='agricultural_vectors'` | `USING hnsw (embedding vector_cosine_ops)` |
| `m`, `ef_construction` | `select reloptions from pg_class where relname='agricultural_vectors_index'` | `NULL` — no per-index options, so pgvector's compiled defaults apply: `m = 16`, `ef_construction = 64` (`HNSW_DEFAULT_M`, `HNSW_DEFAULT_EF_CONSTRUCTION` in pgvector v0.6.0 `src/hnsw.h`) |
| `hnsw.ef_search` (query time) | `show hnsw.ef_search` | `40` (matches `HNSW_DEFAULT_EF_SEARCH`) |

Neon runs its own pgvector build; to confirm the same values there, run the two queries
above against Neon.

## Why HNSW rather than IVFFlat

| | HNSW (chosen) | IVFFlat |
|---|---|---|
| Needs data before building | No — "can be created without any data in the table since there isn't a training step" (pgvector README). This matches `initialize-schema=true`, which creates the index at startup before any data is ingested | Yes — `lists` centroids are computed from existing rows; building on an empty table gives a poor index that must be rebuilt after ingestion |
| Recall vs speed | "Better query performance than IVFFlat (in terms of speed-recall tradeoff)" (pgvector v0.6.0 README) | Lower recall unless `probes` is raised, which slows queries |
| Updates | Incremental inserts keep quality | Quality drifts as data is added; periodic `REINDEX` needed |
| Cost | Slower build, more memory | Faster build, less memory |

For KrishiVaani the corpus is small (hundreds to low thousands of chunks), it grows by
incremental uploads through `/api/v1/knowledge/upload`, and the index is created before any data
exists. Those three facts favour HNSW: IVFFlat's main advantage (cheap builds on very large
tables) does not apply, and its need for pre-existing data conflicts with how the schema is
initialised.

`vector_cosine_ops` matches `distance-type=cosine_distance`, so the planner can use the index for
Spring AI's `<=>` queries.

## Tuning

No benchmark is reported here. A latency/recall benchmark needs real embeddings in the table,
and none could be generated when this note was written (no Gemini API key available). With the
current corpus size, the defaults are expected to be adequate; if retrieval recall measured in
KV-071 turns out low, raising `hnsw.ef_search` (e.g. `SET hnsw.ef_search = 100`) is the first
knob to try, since it needs no rebuild.

## Live Neon PGVector benchmark (2026-12-14)

Measured on Neon PostgreSQL (`agricultural_vectors`, counts: `[(4, '<none>'), (592, 'en'), (653, 'hi'), (120, 'kn')]`, `indexdef`: `['CREATE UNIQUE INDEX agricultural_vectors_pkey ON public.agricultural_vectors USING btree (id)', 'CREATE INDEX agricultural_vectors_index ON public.agricultural_vectors USING hnsw (embedding vector_cosine_ops)']`):
- 15 sampled vector probes comparing sequential exact cosine scan (`enable_indexscan=off`) vs. HNSW (`enable_seqscan=off`) across `hnsw.ef_search` in {20, 40, 100} (includes Neon cloud network RTT):
  - Exact sequential scan: median `100.21 ms`, mean `109.05 ms`
  - HNSW `ef_search=20`: median `149.71 ms`, mean `152.95 ms`, `recall@4=1.0000`, `recall@10=1.0000`
  - HNSW `ef_search=40`: median `95.24 ms`, mean `97.21 ms`, `recall@4=1.0000`, `recall@10=1.0000`
  - HNSW `ef_search=100`: median `96.33 ms`, mean `96.46 ms`, `recall@4=1.0000`, `recall@10=1.0000`
- With `ef_search=40` (pgvector default), HNSW already achieves the observed recall above while keeping index lookup latency at cloud RTT baseline.
