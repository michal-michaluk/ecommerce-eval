'use strict';

// The element-09 MockProvider: one container, no logic (D24). Every answer is a document in
// seed.json, looked up by route and returned as it stands — no price arithmetic, no calendar logic,
// no quantile, no page arithmetic (RULE-4), and `page`/`sort` are never rewritten. The goldens of
// prototypes/mock-provider.prove.md are the contract and seed.json holds those bodies verbatim as
// documents (the served text is compact JSON); `offers` carries the two offer documents those goldens
// state and the two the checkout contract reads (C11) — no golden asserts the latter, so they are
// answers the seed states beyond the contract.

const http = require('node:http');
const fs = require('node:fs');
const path = require('node:path');

const seed = JSON.parse(fs.readFileSync(path.join(__dirname, 'seed.json'), 'utf8'));
const PORT = Number(process.env.PORT || 8090);

const matchKey = (params) => Object.keys(params).sort().map((name) => `${name}=${params[name]}`).join('&');
const searches = new Map(seed.search.map(({ match, body }) => [matchKey(match), body]));

function answer(response, status, body) {
  const payload = JSON.stringify(body);
  response.writeHead(status, {
    'content-type': 'application/json',
    'content-length': Buffer.byteLength(payload),
  });
  response.end(payload);
}

function route(request, response) {
  const url = new URL(request.url, 'http://mock-provider.invalid');
  const [resource, parameter] = url.pathname.split('/').filter(Boolean);
  const offerNumber = parameter && decodeURIComponent(parameter);

  if (resource === 'offers' && offerNumber) {
    const offer = seed.offers[offerNumber];
    return offer
      ? answer(response, 200, offer)
      : answer(response, 404, { code: 'OFFER_NOT_FOUND', offer_number: offerNumber });
  }

  if (resource === 'delivery-time-configuration' && !parameter) {
    const country = url.searchParams.get('country');
    const configuration = seed.delivery_time_configurations[country];
    return configuration
      ? answer(response, 200, configuration)
      : answer(response, 404, { code: 'NO_CONFIGURATION', country });
  }

  if (resource === 'catalog' && parameter) {
    return answer(response, 200, seed.catalog[decodeURIComponent(parameter)] ?? seed.empty_result_set);
  }

  if (resource === 'search' && !parameter) {
    const params = Object.fromEntries(url.searchParams);
    const body = searches.get(matchKey(params)) ?? seed.empty_result_set;
    return answer(response, 200, { ...body, query: params.q ?? null });
  }

  return answer(response, 404, { code: 'NOT_FOUND', path: url.pathname });
}

http
  .createServer((request, response) => {
    try {
      route(request, response);
    } catch (unexpected) {
      answer(response, 500, { code: 'MOCK_FAILURE' });
    }
  })
  .listen(PORT, () => console.log(`mock-provider listens on ${PORT}`));
