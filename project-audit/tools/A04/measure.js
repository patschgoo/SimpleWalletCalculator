// A04: measures EN/DE labels with the bundled Inter fonts in headless Chromium and applies the app's own fit rules
// (Segmented, FitLabel/ButtonRow, FlowRow, single lines). Usage: node measure.js cases.json fontsDir out.json out.md
const fs = require('fs'); const path = require('path'); const { chromium } = require('playwright');
const [cases, fontsDir, outJson, outMd] = [JSON.parse(fs.readFileSync(process.argv[2], 'utf8')), process.argv[3], process.argv[4], process.argv[5]];
const fonts = { 400: 'inter_regular.ttf', 500: 'inter_medium.ttf', 600: 'inter_semibold.ttf', 700: 'inter_bold.ttf' };
(async () => {
  const browser = await chromium.launch(); const page = await browser.newPage();
  await page.setContent('<html><body></body></html>');
  for (const [w, f] of Object.entries(fonts)) {
    const b64 = fs.readFileSync(path.join(fontsDir, f)).toString('base64');
    await page.evaluate(async ([w, b64]) => { const ff = new FontFace('InterApp', `url(data:font/ttf;base64,${b64})`, { weight: w }); await ff.load(); document.fonts.add(ff); }, [w, b64]);
  }
  const texts = new Set();
  const scales = [1.0, 1.3];
  for (const c of cases) for (const lang of ['en', 'de']) for (const t of c[lang]) for (const s of scales) {
    texts.add(JSON.stringify([t, c.size * s, c.weight]));
    for (const wd of t.split(' ')) texts.add(JSON.stringify([wd, c.size * s, c.weight]));
    if (c.rule && c.rule.startsWith('autosize')) texts.add(JSON.stringify([t, +c.rule.split(':')[1] * s, c.weight]));
  }
  const W = await page.evaluate((list) => { const cv = document.createElement('canvas').getContext('2d'); const out = {};
    for (const k of list) { const [t, px, w] = JSON.parse(k); cv.font = `${w} ${px}px InterApp`; out[k] = cv.measureText(t).width; } return out; }, [...texts]);
  await browser.close();
  const m = (t, px, w) => W[JSON.stringify([t, px, w])];
  const wrapLines = (t, px, w, width) => { let lines = 1, cur = 0; for (const wd of t.split(' ')) { const ww = m(wd, px, w), sp = m(' ', px, w) || px * 0.28; if (cur === 0) cur = ww; else if (cur + sp + ww <= width) cur += sp + ww; else { lines++; cur = ww; } } return lines; };
  const results = [];
  for (const c of cases) for (const lang of ['en', 'de']) for (const s of scales) {
    const L = c[lang], px = c.size * s; let verdict = 'OK', detail = '';
    if (c.kind === 'segmented') {
      const n = L.length, gaps = 8 + 4 * (n - 1); const widths = L.map(t => m(t, px, c.weight) + 2);
      const word = L.map(t => Math.max(...t.split(' ').filter(Boolean).map(x => m(x, px, c.weight) + 2)));
      const equalArea = (c.width - gaps) / n - 4; const equal = c.fitLabels ? Math.max(...widths) <= equalArea : Math.max(...word) <= equalArea;
      if (equal) { const two = L.filter((t, i) => widths[i] > equalArea); verdict = two.length ? 'WRAPS-2-LINES' : 'OK'; detail = `equal pills ${equalArea.toFixed(1)} dp; ` + (two.length ? `on 2 lines: ${two.join(' | ')}` : 'all one line'); }
      else { const avail = c.width - gaps - 12 * n, total = widths.reduce((a, b) => a + b, 0); const sc = total <= avail ? 1 : Math.max(0.3, avail * 0.97 / total);
        verdict = sc < 1 ? `UNEQUAL+SHRUNK ${(sc * 100).toFixed(0)}%` : 'UNEQUAL'; detail = `longest ${Math.max(...(c.fitLabels ? widths : word)).toFixed(1)} > equal ${equalArea.toFixed(1)} dp; widths ${widths.map(x => x.toFixed(0)).join('/')}`; }
    } else if (c.kind === 'buttonrow') {
      const ws = c.weights || L.map(() => 1), sum = ws.reduce((a, b) => a + b, 0), inner = c.width - c.gap * (L.length - 1);
      const needs = L.map((t, i) => { const bw = inner * ws[i] / sum, room = bw - 2 * c.pad, full = m(t, px, c.weight) + 1;
        if (c.extra === 0 && !c.group && c.size === 13) { // DialogChoice: wraps, no shrink
          const longest = Math.max(...t.split(' ').map(x => m(x, px, c.weight))); return { t, room, full, need: longest <= room ? 1 : -1, lines: wrapLines(t, px, c.weight, room) }; }
        return { t, room, full, need: full + 2 * c.extra <= room ? 1 : full <= room ? 1 : Math.max(0.6, room / full * 0.98), ell: room / full * 0.98 < 0.6 }; });
      const minNeed = Math.min(...needs.map(x => x.need));
      if (needs.some(x => x.need === -1)) verdict = 'SPLITS-WORD';
      else if (needs.some(x => x.ell)) verdict = 'ELLIPSIS';
      else if (minNeed < 1) verdict = c.group ? `SHRUNK ${(minNeed * 100).toFixed(0)}% (all)` : `SHRUNK ${(minNeed * 100).toFixed(0)}% (only some: sizes differ)`;
      else if (needs.some(x => x.lines > 1)) verdict = 'WRAPS-2-LINES';
      detail = needs.map(x => `${x.t}: ${x.full.toFixed(0)}/${x.room.toFixed(0)}dp` + (x.lines ? ` ${x.lines}l` : '')).join('; ');
    } else if (c.kind === 'line') {
      const t = L[0], full = m(t, px, c.weight), ratio = full / c.width;
      if (ratio <= 1) verdict = 'OK';
      else if (c.rule.startsWith('autosize')) { const mn = m(t, +c.rule.split(':')[1] * s, c.weight); verdict = mn <= c.width ? `AUTOSHRINK to ${(c.size * s * c.width / full).toFixed(1)}sp` : 'CUT (below min size)'; }
      else if (c.rule === 'ellipsis') verdict = 'ELLIPSIS';
      else if (c.rule === 'clip') verdict = 'CLIPPED';
      else { const lines = wrapLines(t, px, c.weight, c.width); verdict = lines > 1 ? `WRAPS-${lines}-LINES` : 'OK';
        const lastWord = t.split(' ').pop(); if (lines > 1 && m(lastWord, px, c.weight) > 0) {/* lone-word check below */}
        if (lines > 1) { // lone last word: greedy wrap and look at the last line
          let cur = [], rows = []; for (const wd of t.split(' ')) { const tryLine = [...cur, wd].join(' '); if (cur.length && m(tryLine, px, c.weight) > c.width) { rows.push(cur); cur = [wd]; } else cur.push(wd); } rows.push(cur);
          if (rows[rows.length - 1].length === 1) verdict += ' LONE-LAST-WORD'; }
        if (t.split(' ').some(wd => m(wd, px, c.weight) > c.width)) verdict = 'SPLITS-WORD'; }
      detail = `${full.toFixed(1)} / ${c.width} dp`;
    } else if (c.kind === 'flow') {
      const pw = L.map((t, i) => m(t, px, c.weight) + c.chrome[i]); let rows = [[]], cur = 0;
      pw.forEach((w, i) => { if (rows[rows.length - 1].length && cur + c.gap + w > c.width) { rows.push([]); cur = 0; } cur += (rows[rows.length - 1].length ? c.gap : 0) + w; rows[rows.length - 1].push(L[i]); });
      verdict = rows.length === 1 ? 'OK (1 row)' : `${rows.length} ROWS` + (rows[rows.length - 1].length === 1 ? ' LONE-PILL' : '');
      detail = rows.map(r => r.join(', ')).join(' / ');
    }
    results.push({ id: c.id, screen: c.screen, lang, scale: s, verdict, detail, labels: L });
  }
  fs.writeFileSync(outJson, JSON.stringify(results, null, 1));
  const md = ['| id | screen | lang | font | verdict | detail |', '|---|---|---|---|---|---|', ...results.map(r => `| ${r.id} | ${r.screen} | ${r.lang} | ${r.scale} | ${r.verdict} | ${r.detail.replace(/\|/g, '/')} |`)];
  fs.writeFileSync(outMd, '# A04 text-fit measurements (Inter, headless Chromium)\n\nGenerated by project-audit/tools/A04/measure.js from text-fit-cases.json. Rung 4 for the measurement; the layout widths are read from source (see make_cases.py header).\n\n' + md.join('\n') + '\n');
  const bad = results.filter(r => !r.verdict.startsWith('OK'));
  console.log(`cases ${cases.length}, results ${results.length}, not OK ${bad.length}`);
  for (const r of bad) console.log(`${r.id}\t${r.lang}\t${r.scale}\t${r.verdict}\t${r.detail}`);
})();
