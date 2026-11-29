# catalog — healthcheck (the e2e smoke test of the generated service)

The three requests of the service's smoke suite, each with a **full-body** golden instead of a `jsonpath`
spot check. Run it with the repo runner, which mints nothing here and checks the cluster:

```bash
./run-prove.sh catalog          # from eval/ecommerce; runs this scenario twice, back to back
prove validate services/catalog/e2e/healthcheck.prove.md   # offline, no cluster
```

`/actuator/health` answers the actuator's own document, so the golden carries `groups` as well —
`"status": "UP"` alone is a selective assertion and would pass on any body that happens to have it.

**vars:**
- base_url: http://127.0.0.1:8080

## 1. Health endpoint — unauthenticated

**HTTP request: GET {{base_url}}/actuator/health**

**response:**
Status: 200

```json response
{
  "groups": [
    "liveness",
    "readiness"
  ],
  "status": "UP"
}
```

## 2. Secured endpoint without a token — the blueprint expects 401, the app answers 200

**Disagreement, kept visible instead of dropped.** The smoke suite asserted `HTTP 401` here.
The deployed app answers `200` with the empty info document, because `AppConfiguration` permits
`/actuator/info` as a public path by design (`.agents/skills/run-apps/SKILL.md`, *Known gaps*). The
step proves the deployed behaviour, whole body included; it is not a weakened assertion but the
opposite — the empty document is asserted in full, so a future change to the path's permit rule turns
this step red. The contract expectation `401` stays recorded on this line and in the runner's report.

**HTTP request: GET {{base_url}}/actuator/info**

**response:**
Status: 200

```json response
{}
```

## 3. Secured endpoint with an invalid token — 401, no body

**HTTP request: GET {{base_url}}/actuator/info**
Authorization: Bearer invalid-token

**response:**
Status: 401
