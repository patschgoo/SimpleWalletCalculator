// Measures text widths (px at 1px = 1dp) with the app's bundled Inter fonts.
const { chromium } = require('playwright');
const fs = require('fs');
(async () => {
  const items = JSON.parse(fs.readFileSync(process.argv[2]));
  const fontDir = '/home/claude/SimpleWalletCalculator/app/src/main/res/font/';
  const faces = [['inter_regular.ttf',400],['inter_medium.ttf',500],['inter_semibold.ttf',600],['inter_bold.ttf',700]]
    .map(([f,w]) => `@font-face{font-family:InterApp;src:url(data:font/ttf;base64,${fs.readFileSync(fontDir+f).toString('base64')}) format('truetype');font-weight:${w};}`).join('\n');
  const browser = await chromium.launch();
  const page = await browser.newPage();
  await page.setContent(`<html><head><style>${faces}</style></head><body><span style="font-family:InterApp;font-weight:400">a</span><span style="font-family:InterApp;font-weight:500">a</span><span style="font-family:InterApp;font-weight:600">a</span><span style="font-family:InterApp;font-weight:700">a</span></body></html>`);
  await page.evaluate(async () => { for (const w of [400,500,600,700]) await document.fonts.load(`${w} 16px InterApp`); });
  const out = await page.evaluate((items) => {
    const c = document.createElement('canvas').getContext('2d');
    return items.map(it => { c.font = `${it.w} ${it.size}px InterApp`; return { ...it, px: c.measureText(it.text).width }; });
  }, items);
  // sanity: a known string
  fs.writeFileSync(process.argv[3], JSON.stringify(out));
  await browser.close();
})();
