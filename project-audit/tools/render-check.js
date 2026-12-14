const { chromium } = require('playwright');
(async () => {
  const b = await chromium.launch(); const p = await b.newPage({ viewport: { width: 1280, height: 900 } });
  const errs = []; p.on('pageerror', e => errs.push(e.message)); p.on('console', m => { if (m.type() === 'error') errs.push(m.text()); });
  await p.goto('file:///mnt/project-files/mockups/audit4-14dec/index.html'); await p.waitForTimeout(1500);
  console.log('errors', errs);
  console.log('items', await p.$$eval('section.it', a => a.length), 'cut EN', await p.evaluate(() => window.CUT));
  await p.click('#de'); await p.waitForTimeout(1200);
  console.log('cut DE', await p.evaluate(() => window.CUT));
  await p.click('#en'); await p.waitForTimeout(800);
  const secs = await p.$$('section.it');
  for (let i = 0; i < secs.length; i++) { await secs[i].scrollIntoViewIfNeeded(); await secs[i].$('.strip').then(s => s.screenshot({ path: `/tmp/rc/strip-${i + 1}.png` })); }
  await b.close();
})();
