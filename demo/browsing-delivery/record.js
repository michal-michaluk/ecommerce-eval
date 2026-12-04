// record.js — browsing and delivery: one take, one chapter per acceptance scenario.
//
//   playwright-cli --raw run-code --filename=demo/browsing-delivery/record.js \
//     > demo/browsing-delivery/chapters.json
//
// Requires the two surfaces from scripts/servers.sh (gallery on 6014, evidence viewer on 8099)
// and a GREEN run-apps cluster with a fresh token behind the viewer (8082 shopping, 8090 provider).
// Every chapter lands on its own first answer, then marks, so no card is ever shown over the
// previous chapter's screen.
async page => {
  const SIZE = { width: 1280, height: 720 };
  const OUT = "demo/browsing-delivery/browsing-delivery.webm";
  const VIEWER = "http://127.0.0.1:8099";
  const GALLERY = "http://127.0.0.1:6014/?globals=viewport:responsive&path=/story/";

  const t0 = Date.now();
  const chapters = [];
  const enc = encodeURIComponent;

  async function mark(title, description) {
    chapters.push({ title, t: +((Date.now() - t0) / 1000).toFixed(2) });
    await page.screencast.showChapter(title, { description, duration: 2400 });
    await page.waitForTimeout(700);
  }

  const reveal = async (ms = 1400) => {
    await page.evaluate(() =>
      window.scrollTo({ top: document.body.scrollHeight, behavior: "smooth" })
    );
    await page.waitForTimeout(ms);
  };

  // land() navigates, settles, and only then opens the chapter card.
  const land = async (url, until = "load") => {
    await page.goto(url, { waitUntil: until });
    await page.waitForTimeout(1200);
  };

  const answer = (path) => VIEWER + "/api?p=" + enc(path);
  const anon = (path) => VIEWER + "/anon?p=" + enc(path);
  const provider = (path) => VIEWER + "/provider?p=" + enc(path);

  const show = async (path, hold = 1700, taller = false) => {
    await page.goto(answer(path), { waitUntil: "load" });
    await page.waitForTimeout(hold);
    if (taller) await reveal();
    await page.waitForTimeout(1200);
  };

  await page.screencast.start({ path: OUT, size: SIZE });

  try {
    // ── 1. DoD5 · the catalog route, all five steps ──────────────────────────
    await land(answer("/catalog/elektronika?page=1&sort=relevance"));
    await mark(
      "1. The catalog route: its pages, a page past the end, a read without a token",
      "200 with total 2000 / pages 34 / item_count 2 — page=99 refused PAGE_OUT_OF_RANGE — the same route without a token is 401"
    );
    await reveal();
    await show("/catalog/elektronika?page=1&sort=most-liked", 1500);
    await show("/catalog/elektronika?page=1&page_size=120", 1500);
    await show("/catalog/elektronika?page=99", 1800);
    await page.goto(anon("/catalog/elektronika?page=1"), { waitUntil: "load" });
    await page.waitForTimeout(2400);

    // ── 2. DoD5 · the search route, all four steps ───────────────────────────
    await land(answer("/search?q=iPhone+charger&page=1&sort=relevance"));
    await mark(
      "2. Search: a query, a facet that narrows it, and its two refusals",
      "200 total 2000 — 200 total 1916 with applied {Stan, nowe} — 404 NO_RESULTS for a facet nobody sells — 422 QUERY_REQUIRED for an empty query"
    );
    await reveal(1000);
    await show("/search?q=iPhone+charger&stan=nowe&page=1", 1600, true);
    await show("/search?q=iPhone+charger&stan=używane&page=1", 2000);
    await show("/search?q=&page=1", 1800);

    // ── 3. DoD5 · the offer route, and D26's probe ───────────────────────────
    await land(answer("/offers/17215270927?confirm_at=2026-12-02T17:40"));
    await mark(
      "3. An offer's quote, decided by the confirm_at probe",
      "with confirm_at: 2026-12-03, line_shown true, kup do 18:00 — without it, on a 2026-12-04 clock, 2026-12-07"
    );
    await reveal(1800);
    await show("/offers/17215270927", 1600, true);

    // ── 4. DoD5 refusal · DoD6's out-of-stock case · the 401 step ────────────
    await land(answer("/offers/OUT-0001"));
    await mark(
      "4. An offer nothing can be promised for",
      "line_shown false with reason OUT_OF_STOCK — an offer that does not exist is 404 OFFER_NOT_FOUND — the same route without a token is 401"
    );
    await page.waitForTimeout(1400);
    await show("/offers/00000000000", 2000);
    await page.goto(anon("/offers/17215270927"), { waitUntil: "load" });
    await page.waitForTimeout(2400);

    // ── 5. DoD6 · the provider on its own ────────────────────────────────────
    await land(provider("/offers/OUT-0001"));
    await mark(
      "5. The provider on its own",
      "out of stock is absorbed 200 with stock units 0 — country XX is 404 NO_CONFIGURATION — a query with no result is total 0"
    );
    await page.waitForTimeout(1200);
    await page.goto(provider("/delivery-time-configuration?country=XX"), { waitUntil: "load" });
    await page.waitForTimeout(2200);
    await page.goto(provider("/search?q=iPhone+charger&stan=odnowione"), { waitUntil: "load" });
    await page.waitForTimeout(2200);

    // ── 6. DoD7 · the prototype, its flows, its gate ─────────────────────────
    await land(GALLERY + "catalog-view--default");
    const panel = await page.evaluate(() => {
      const root = document.querySelector("#storybook-panel-root");
      return root ? root.getBoundingClientRect().height : 0;
    });
    if (panel > 1) await page.keyboard.press("Alt+a"); // "Hide addons": the nine stories keep the height
    await page.waitForTimeout(800);
    await mark(
      "6. The prototype: four flows, nine stories, one gate",
      "catalog → offer → back → search → offer, then the gate over the same build: 9/9 stories, 4/4 flows, QUALITY GATE PASSED"
    );
    await page.waitForTimeout(1200);
    for (const [id, hold] of [["open-offer", 2600], ["back-to-catalog", 2200],
                              ["open-search", 2600], ["open-offer-1", 2400]]) {
      const story = page.frames().find(frame => frame.url().includes("iframe.html"));
      await story.waitForSelector("#" + id, { timeout: 15000 });
      await story.click("#" + id);
      await page.waitForTimeout(hold);
    }
    await page.goto(VIEWER + "/gate", { waitUntil: "commit" });
    await page.waitForTimeout(16000);
    await page.evaluate(() => window.scrollTo({ top: 0, behavior: "smooth" }));
    await page.waitForTimeout(1600);

    // ── 7. DoD8 · the live contract, and DoD9's goldens ──────────────────────
    await land(VIEWER + "/runner", "commit");
    await mark(
      "7. The live contract, and the goldens it rewrote",
      "21 of 21 live steps green, exit 0 — and 13 basket goldens at 2026-12-03, 0 occurrences of today"
    );
    await page.waitForTimeout(5000);
    await page.evaluate(() => window.scrollTo({ top: 0, behavior: "smooth" }));
    await page.waitForTimeout(1400);
    await page.goto(VIEWER + "/goldens", { waitUntil: "load" });
    await page.waitForTimeout(2600);
  } finally {
    await page.screencast.stop();
  }

  return JSON.stringify({
    title: "Browsing and delivery — the DoD, demonstrated",
    durationSec: +((Date.now() - t0) / 1000).toFixed(2),
    chapters,
  });
}
