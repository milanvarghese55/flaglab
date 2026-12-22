# FlagLab load tests

These scripts use [k6](https://k6.io/). Start PostgreSQL and the API first:

```bash
docker compose up -d postgres
./mvnw spring-boot:run
```

Create and start the experiment used by the scripts:

```bash
curl -s -X POST localhost:8080/api/v1/experiments \
  -H 'Content-Type: application/json' \
  -d '{
    "key":"load-checkout",
    "name":"Load checkout",
    "type":"EXPERIMENT",
    "rolloutPercentage":100,
    "variants":[
      {"key":"control","name":"Control","weight":50,"control":true},
      {"key":"treatment","name":"Treatment","weight":50,"control":false}
    ]
  }'
curl -s -X POST localhost:8080/api/v1/experiments/load-checkout/start
```

Run the benchmarks:

```bash
k6 run loadtest/evaluate.js
k6 run loadtest/ingest.js
```

Override the target with `BASE_URL` and `EXPERIMENT_KEY` if needed.
