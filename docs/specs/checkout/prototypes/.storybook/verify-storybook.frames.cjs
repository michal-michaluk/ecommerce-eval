// Storybook quality gate for Storybook 8 — adapted from specification/references/verify-storybook.cdp.js.
//
// Six deltas vs. the upstream script, each proven necessary on Storybook 8.6:
//  1. the preview renders inside an <iframe>, so `#storybook-root` must be read from the preview frame
//     (upstream reads it from the manager page and reports every story as "empty");
//  2. the sidebar only renders the links of the expanded group, so story links are enumerated from the
//     built `/index.json` instead — that is the complete, deterministic list;
//  3. a step waits for its selector and for the destination id in the URL instead of sleeping a fixed 700 ms:
//     on a cold static build the destination story renders later than that, and a fixed sleep reports a
//     present `#back` as missing. Both waits carry an 8 s ceiling, so a genuinely absent selector or a
//     genuinely wrong destination still fails the gate;
//  4. a gallery with zero indexed stories fails instead of passing on nothing, and a missing --flow file fails
//     instead of silently running no flows;
//  5. with --flow, every `[data-go]` anchor the stories render must appear as a step of that file, so an edge added
//     to a story but not to `flows.json` fails the gate rather than passing unseen. An anchor without an `id` fails
//     too, because no step could exercise it;
//  6. the first missing selector ends its flow (`break`) rather than cascading — one flow reports at most one failure,
//     and the remaining flows still run;
//  7. a story or a step whose failure is transport-level (`net::ERR_*`, i.e. the static server reset a request) is
//     retried once; a content-level failure is not. `python3 -m http.server` is a threaded dev server whose listen
//     backlog (`socketserver.TCPServer.request_queue_size`) is 5: under connection pressure Chromium gets
//     `net::ERR_CONNECTION_RESET` on a manager bundle, the story renders 0 chars and the gate reports a failure no
//     artifact carries. Reproduced by hammering `/iframe.html` from 48 parallel curls while the gate ran; a retry of the
//     same URL then renders the same bytes, so the retry is not a passing grade for a broken gallery — a genuinely
//     absent asset, a genuinely empty story and a genuinely missing selector all fail again on the second attempt;
//  8. the preview frame is identified by the story id in its own URL, not by "the first frame that is an iframe", and it
//     is re-resolved on every attempt: the manager updates `?path=` before the iframe swaps documents, and a frame whose
//     document is already being torn down still answers `page.frames()` while its `$` returns nothing. Without both, the
//     outgoing preview answered for the incoming story and a present selector read as missing
//     (`checkout-recipient-edit--default step 2: #delivery-banner not found`, with 32 of 32 anchors collected).
//
// Usage: node verify-storybook.frames.cjs [url] [--flow flows.json]
const { chromium } = require('playwright');
const path = require('path');
const fs = require('fs');

const URL = process.argv[2] && !process.argv[2].startsWith('--') ? process.argv[2] : 'http://localhost:6013';
const flowIdx = process.argv.indexOf('--flow');
const FLOW = flowIdx !== -1 && process.argv[flowIdx + 1] ? path.resolve(process.argv[flowIdx + 1]) : null;

const previewFrame = (page, storyId) =>
  page.frames().find((f) => f.url().includes('iframe.html') && (!storyId || f.url().includes(`id=${storyId}`))) || null;

async function waitForPreview(page, storyId) {
  for (let i = 0; i < 40; i++) {
    const f = previewFrame(page, storyId);
    if (f) {
      const root = await f.$('#storybook-root');
      if (root) return f;
    }
    await page.waitForTimeout(250);
  }
  return null;
}

// Every preview read goes through this: the frame is resolved again on each attempt, and a read that throws because the
// frame was detached mid-flight is an attempt that has not answered yet, not a failure.
const attempt = async (page, storyId, fn, timeout = 8000) => {
  const deadline = Date.now() + timeout;
  while (Date.now() < deadline) {
    const frame = previewFrame(page, storyId);
    if (frame) {
      try {
        const value = await fn(frame);
        if (value) return value;
      } catch (e) {
        // the frame detached between resolution and read
      }
    }
    await page.waitForTimeout(100);
  }
  return null;
};

// A console error Chromium raises when the connection died, not when the artifact is wrong: the resource may be
// retried, an error of any other kind may not.
const isTransport = (msgs) => msgs.length > 0 && msgs.every((m) => m.includes('net::ERR_'));

// The same re-resolution around the click: a handle resolved a moment ago dies when the manager swaps documents, and a
// click that never landed is not a click that failed to find its selector. `false` still means "not clickable in 8 s".
const click = async (page, storyId, selector, timeout = 8000) => {
  const deadline = Date.now() + timeout;
  while (Date.now() < deadline) {
    const frame = previewFrame(page, storyId);
    const el = frame ? await frame.$(selector) : null;
    if (el) {
      try {
        await el.click();
        return true;
      } catch (e) {
        // the element detached before the click landed
      }
    }
    await page.waitForTimeout(100);
  }
  return false;
};

const settle = async (page, fn, timeout = 8000) => {
  const deadline = Date.now() + timeout;
  while (Date.now() < deadline) {
    if (await fn()) return true;
    await page.waitForTimeout(100);
  }
  return false;
};

(async () => {
  const index = await (await fetch(`${URL}/index.json`)).json();
  const stories = Object.entries(index.entries).map(([id, e]) => ({ id, name: `${e.title} / ${e.name}` }));

  // A gallery with no stories would otherwise pass silently (`bad = 0` below) — the gate must never be green on nothing.
  if (!stories.length) {
    console.log(`QUALITY GATE FAILED (0 stories indexed on ${URL} — nothing was verified)`);
    process.exit(1);
  }
  if (FLOW && !fs.existsSync(FLOW)) {
    console.log(`QUALITY GATE FAILED (flows file not found: ${FLOW})`);
    process.exit(1);
  }

  const browser = await chromium.launch();
  const page = await browser.newPage();
  const errors = [];
  page.on('console', (m) => {
    if (m.type() === 'error') errors.push(`[console] ${m.text()}`);
  });
  page.on('pageerror', (e) => errors.push(`[pageerror] ${e.message}`));

  console.log(`checking ${stories.length} stories on ${URL}`);
  const failed = [];
  const anchors = {};

  const visit = async (story) => {
    const before = errors.length;
    await page.goto(`${URL}/?path=/story/${story.id}`, { waitUntil: 'networkidle', timeout: 20000 });
    const len = await attempt(page, story.id, async (f) => f.$eval('#storybook-root', (el) => el.innerHTML.trim().length));
    const rendered =
      (await attempt(page, story.id, (f) =>
        f.$$eval('[data-go]', (els) => els.map((el) => ({ id: el.id ? `#${el.id}` : null, to: el.dataset.go }))),
      )) || [];
    const newErrors = errors.slice(before);
    return { len: len || 0, rendered, newErrors, ok: len > 0 && newErrors.length === 0 };
  };

  for (const story of stories) {
    let seen = await visit(story);
    if (!seen.ok && isTransport(seen.newErrors)) {
      console.log(`  retry ${story.id} — transport reset, not a content failure`);
      seen = await visit(story);
    }
    anchors[story.id] = seen.rendered;
    console.log(
      `  ${seen.ok ? 'PASS' : 'FAIL'} ${story.id} (root ${seen.len} chars${seen.newErrors.length ? ', ' + seen.newErrors.length + ' errors' : ''})`,
    );
    if (!seen.ok) failed.push({ id: story.id, len: seen.len, errors: seen.newErrors });
  }

  const flowFailed = [];
  const coverageFailed = [];
  let flows = [];
  if (FLOW) {
    ({ flows } = JSON.parse(fs.readFileSync(FLOW, 'utf8')));

    const wired = new Set();
    for (const flow of flows) {
      let current = flow.start;
      for (const step of flow.steps) {
        wired.add(`${current} ${step.click} ${step.expect}`);
        current = step.expect;
      }
    }
    let edgeCount = 0;
    for (const [storyId, list] of Object.entries(anchors)) {
      for (const a of list) {
        edgeCount++;
        if (!a.id) coverageFailed.push(`${storyId}: a [data-go] anchor without an id cannot be exercised`);
        else if (!wired.has(`${storyId} ${a.id} ${a.to}`)) coverageFailed.push(`${storyId} ${a.id} -> ${a.to} has no step in ${path.basename(FLOW)}`);
      }
    }
    console.log(
      `coverage: ${edgeCount} rendered anchors, ${wired.size} wired steps, ${coverageFailed.length} uncovered`,
    );

    for (const flow of flows) {
      console.log(`flow ${flow.name || flow.start}`);
      await page.goto(`${URL}/?path=/story/${flow.start}`, { waitUntil: 'networkidle' });
      await waitForPreview(page, flow.start);
      let at = flow.start;
      for (const [i, step] of flow.steps.entries()) {
        const before = errors.length;
        let clicked = await click(page, at, step.click);
        if (!clicked && isTransport(errors.slice(before))) {
          console.log(`  retry ${at} ${step.click} — transport reset, not a content failure`);
          await page.goto(`${URL}/?path=/story/${at}`, { waitUntil: 'networkidle' });
          clicked = await click(page, at, step.click);
        }
        if (!clicked) {
          flowFailed.push(`${flow.start} step ${i + 1}: selector ${step.click} not found`);
          break;
        }
        const arrived = step.expect ? await settle(page, async () => page.url().includes(step.expect)) : true;
        const url = page.url();
        const stateOk = arrived && (!step.expect || url.includes(step.expect));
        // the click must move the manager (sidebar keeps working), never escape into a standalone iframe.html
        const stayed = url.startsWith(`${URL}/?path=/story/`);
        console.log(`  ${stateOk && stayed ? 'PASS' : 'FAIL'} ${step.click} -> ${url}`);
        if (!stateOk) flowFailed.push(`${flow.start} step ${i + 1}: expected ${step.expect}, got ${url}`);
        if (!stayed) flowFailed.push(`${flow.start} step ${i + 1}: escaped the manager to ${url}`);
        at = step.expect || at;
      }
    }
  }

  await browser.close();
  const bad = failed.length + flowFailed.length + coverageFailed.length;
  console.log(bad ? `\nQUALITY GATE FAILED (${bad})` : '\nQUALITY GATE PASSED');
  failed.forEach((f) => console.log(`  ${f.id} root ${f.len} chars, ${f.errors.length} errors: ${f.errors[0] || ''}`));
  flowFailed.forEach((f) => console.log('  ' + f));
  coverageFailed.forEach((f) => console.log('  uncovered: ' + f));
  process.exit(bad ? 1 : 0);
})();
