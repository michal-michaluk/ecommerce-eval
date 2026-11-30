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
//     and the remaining flows still run.
//
// Usage: node verify-storybook.frames.cjs [url] [--flow flows.json]
const { chromium } = require('playwright');
const path = require('path');
const fs = require('fs');

const URL = process.argv[2] && !process.argv[2].startsWith('--') ? process.argv[2] : 'http://localhost:6013';
const flowIdx = process.argv.indexOf('--flow');
const FLOW = flowIdx !== -1 && process.argv[flowIdx + 1] ? path.resolve(process.argv[flowIdx + 1]) : null;

const previewFrame = (page) => page.frames().find((f) => f.url().includes('iframe.html')) || null;

async function waitForPreview(page) {
  for (let i = 0; i < 40; i++) {
    const f = previewFrame(page);
    if (f) {
      const root = await f.$('#storybook-root');
      if (root) return f;
    }
    await page.waitForTimeout(250);
  }
  return null;
}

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

  for (const story of stories) {
    const before = errors.length;
    await page.goto(`${URL}/?path=/story/${story.id}`, { waitUntil: 'networkidle', timeout: 20000 });
    const frame = await waitForPreview(page);
    const len = frame ? await frame.$eval('#storybook-root', (el) => el.innerHTML.trim().length) : 0;
    anchors[story.id] = frame
      ? await frame.$$eval('[data-go]', (els) => els.map((el) => ({ id: el.id ? `#${el.id}` : null, to: el.dataset.go })))
      : [];
    const newErrors = errors.slice(before);
    const ok = len > 0 && newErrors.length === 0;
    console.log(`  ${ok ? 'PASS' : 'FAIL'} ${story.id} (root ${len} chars${newErrors.length ? ', ' + newErrors.length + ' errors' : ''})`);
    if (!ok) failed.push({ id: story.id, len, errors: newErrors });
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
      await waitForPreview(page);
      for (const [i, step] of flow.steps.entries()) {
        const frame = await waitForPreview(page);
        const ready = frame ? await settle(page, async () => !!(await frame.$(step.click))) : false;
        const el = ready ? await frame.$(step.click) : null;
        if (!el) {
          flowFailed.push(`${flow.start} step ${i + 1}: selector ${step.click} not found`);
          break;
        }
        await el.click();
        const arrived = step.expect ? await settle(page, async () => page.url().includes(step.expect)) : true;
        const url = page.url();
        const stateOk = arrived && (!step.expect || url.includes(step.expect));
        // the click must move the manager (sidebar keeps working), never escape into a standalone iframe.html
        const stayed = url.startsWith(`${URL}/?path=/story/`);
        console.log(`  ${stateOk && stayed ? 'PASS' : 'FAIL'} ${step.click} -> ${url}`);
        if (!stateOk) flowFailed.push(`${flow.start} step ${i + 1}: expected ${step.expect}, got ${url}`);
        if (!stayed) flowFailed.push(`${flow.start} step ${i + 1}: escaped the manager to ${url}`);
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
