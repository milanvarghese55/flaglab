# How FlagLab works

This document walks through the architecture, schema, assignment algorithm, ingestion pipeline, and statistics. It ends with interview questions a reviewer might ask about the design.

## Layered architecture

FlagLab is a single Spring Boot service.

1. **Controllers** validate HTTP payloads and delegate.
2. **Services** own transactions, cache eviction, and orchestration.
3. **Engine** classes are pure or nearly pure: hashing, targeting, evaluation, and statistics. They are unit-tested without Spring.
4. **Repositories** persist experiment configuration through JPA.
5. **Ingestion** bypasses JPA and writes events with JDBC batches.

The evaluation hot path never writes. Admin APIs write configuration and audit rows. Event APIs enqueue and return `202 Accepted`.

## Database schema

Flyway `V1__init_schema.sql` creates:

| Table | Role |
| --- | --- |
| `experiments` | Key, status, rollout in basis points, salt, default variant |
| `variants` | Weighted arms, control flag, optional JSON payload |
| `targeting_rules` | Attribute, operator, JSON values |
| `user_overrides` | Forced variant per `(experiment, user)` |
| `audit_log` | Immutable before/after JSON for every config change |
| `exposure_events` | Idempotent exposures keyed by `event_id` |
| `conversion_events` | Idempotent conversions keyed by `event_id` |

Rollout and weights are stored as basis points (`0–10_000`) so the API can speak percentages while the engine stays in integer buckets.

Results count **distinct users**. The first exposure for a user wins (`DISTINCT ON (user_id) … ORDER BY occurred_at`). A conversion counts only if that user was exposed. Duplicate `event_id`s never insert.

## Deterministic hashing

Assignment must be sticky, cheap, and independent across experiments. FlagLab uses MurmurHash3 x86 32-bit.

Two hashes are computed per evaluation:

```
rolloutBucket = murmur(experimentKey + ":rollout:" + salt + ":" + userId) mod 10000
variantBucket = murmur(experimentKey + ":variant:" + salt + ":" + userId) mod 10000
```

The unsigned 32-bit hash is reduced with `% 10_000`.

**Stickiness.** The hash inputs do not include time or request id, so the same user always lands in the same buckets.

**Monotonic rollout.** A user is in the experiment when `rolloutBucket < rolloutBps`. Raising rollout from 1,000 to 2,500 bps only adds users whose bucket is in `[1000, 2500)`. Previously included users stay included. Variant assignment uses a different hash, so growing traffic does not reshuffle arms.

**Orthogonality.** The experiment key is part of the hash material. Changing the key changes the digest, so two experiments behave like independent randomizations.

**Re-randomization.** The optional `salt` is also hashed. Changing the salt reshuffles assignment without renaming the experiment.

**Weighted variants.** Variant weights are cumulative basis points. `variantBucket` walks that cumulative line and picks the first arm whose range contains the bucket.

Evaluation order:

1. Explicit override
2. Status must be `RUNNING`
3. All targeting rules must match (AND)
4. Rollout bucket
5. Weighted variant bucket

Users who fail targeting or rollout receive the default variant (the control unless configured otherwise) and `inExperiment=false`.

## Caching

`ExperimentCache` stores immutable snapshots in Caffeine (`experiments` cache, size and TTL from config). Evaluation reads the snapshot. Any create, update, lifecycle change, or override evicts that experiment key.

This is a classic cache-aside tradeoff: evaluation stays fast, and a missed eviction would serve stale targeting until TTL. FlagLab evicts on every write path that can change assignment. TTL is a safety net, not the primary consistency mechanism.

## Batched ingestion pipeline

Each accepted event is offered to an `ArrayBlockingQueue`. If the queue is full, the API returns `429`.

Flush happens when:

- the queue depth reaches `flaglab.ingestion.batch-size`
- the scheduler fires (`flush-interval-ms`)
- the process shuts down (`@PreDestroy`)

Flushes call `JdbcTemplate.batchUpdate` with

```sql
INSERT ... ON CONFLICT (event_id) DO NOTHING
```

That is one round trip per batch instead of one insert per event, and retries are safe. Micrometer counters track accepted, rejected, flushed, and duplicate events. Queue depth is a gauge.

Results flush the buffer first so a just-ingested event is visible to analysis.

## Statistical formulas

Let control have `c1` conversions in `n1` users and treatment have `c2` in `n2`.

**Rates**

```
p1 = c1 / n1
p2 = c2 / n2
absolute lift = p2 - p1
relative lift = (p2 - p1) / p1
```

**Two-proportion z-test (pooled SE)**

```
p  = (c1 + c2) / (n1 + n2)
SE = sqrt( p(1-p) (1/n1 + 1/n2) )
z  = (p2 - p1) / SE
p-value = 2 * (1 - Φ(|z|))
```

**Wilson score interval** for a single rate (better than Wald near 0 and 1):

```
center = (p + z^2/2n) / (1 + z^2/n)
margin = z * sqrt( p(1-p)/n + z^2/4n^2 ) / (1 + z^2/n)
```

**Lift interval** uses the unpooled Wald SE of the difference:

```
(p2 - p1) ± z * sqrt( p1(1-p1)/n1 + p2(1-p2)/n2 )
```

**Sample ratio mismatch.** Observed exposures are compared with the configured weights using chi-square goodness of fit. FlagLab flags a mismatch when `p < 0.001`, a common SRM threshold because a real experiment produces huge samples and tiny p-values under even small bias.

**Sample size** (two-sided, two-arm):

```
n = [ z_{1-α/2} sqrt(2 p̄ (1-p̄)) + z_{1-β} sqrt(p1(1-p1)+p2(1-p2)) ]^2 / (p2-p1)^2
```

`p2` is `baseline + mde` or `baseline * (1 + mde)` when `relative=true`.

Normal CDF, inverse normal, and chi-square survival are implemented in `Distributions` without a statistics library.

## Interview Q&A

**1. Why hash users instead of storing a random assignment row?**  
A stored assignment needs a write on first sight, a lookup on every later evaluation, and a uniqueness constraint under concurrency. Hashing is a few dozen nanoseconds, needs no coordination, and stays sticky as long as the key, salt, and user id stay fixed. The tradeoff is that you cannot easily "reassign one user" without an override table, which FlagLab provides.

**2. How do you keep rollout increases from reshuffling users?**  
Rollout and variant selection use independent hashes. Inclusion is `rolloutBucket < threshold`. Raising the threshold only admits new buckets. Variant identity depends on `variantBucket` and the weight line, not on the rollout percentage.

**3. What is SRM and why can it invalidate a result?**  
Sample ratio mismatch means observed traffic shares differ from the configured split by more than chance. Causes include buggy assignment, bot traffic, logging loss, or targeting that interacts with the hash. If the arms are not the populations you think they are, lift and p-values are not trustworthy. FlagLab runs a chi-square goodness-of-fit test and surfaces `mismatch=true` at `p < 0.001`.

**4. Why batch JDBC writes instead of inserting each event?**  
Event ingestion is write-heavy and bursty. Per-event inserts pay a round trip and transaction overhead thousands of times per second. A bounded queue plus `batchUpdate` amortizes that cost. The bound matters: an unbounded queue turns a database stall into an out-of-memory crash. Returning 429 when the buffer is full is backpressure.

**5. How does idempotency protect the metrics?**  
Clients retry. Without a unique `event_id`, a retry becomes a second exposure or conversion and inflates rates. FlagLab inserts with `ON CONFLICT DO NOTHING` and analyzes distinct users, so duplicates do not change the numerator or denominator.

**6. What is peeking, and why is a single p-value at the end not the whole story?**  
If you recompute the z-test every day and stop at the first `p < 0.05`, the false-positive rate is much higher than 5%. That is peeking. Related problems are multiple metrics and multiple variants, which also inflate false discoveries. FlagLab reports the fixed-horizon z-test and intervals; a production system would add sequential tests or a pre-registered analysis plan.

**7. What are the caching tradeoffs on the evaluation path?**  
Caffeine removes a database read from every evaluation and batch evaluation. The cost is invalidation. FlagLab evicts on config writes and keeps a TTL as backup. Caching the assignment itself is usually unnecessary because hashing is already cheap; caching the *definition* is the win.

**8. Why Testcontainers instead of H2?**  
H2 is not PostgreSQL. FlagLab uses `JSONB`, `ON CONFLICT`, `DISTINCT ON`, and Flyway SQL written for Postgres. An in-memory dialect can pass tests that production would fail. Testcontainers runs real PostgreSQL 16, applies the same migrations, and exercises the JDBC batch path.

**9. How would you re-randomize a botched experiment?**  
Change the experiment `salt`. The hash material changes, so users reshuffle. Keep the old salt in the audit log. Do not reuse the same key+salt if you need a fresh split.

**10. Why Wilson intervals instead of the textbook Wald interval?**  
Wald (`p ± z sqrt(p(1-p)/n)`) undercovers when `n` is small or `p` is near 0 or 1, and it can even leave `[0, 1]`. Wilson stays inside `[0, 1]` and has better coverage for conversion rates, which are often small.
