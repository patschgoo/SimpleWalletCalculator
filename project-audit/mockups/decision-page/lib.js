// SimpleWallet screens rebuilt from the Compose code (dark palette, cobalt accent). 1 dp = 1 CSS px.
const P = {
  bg: '#0E0F12', surface: '#17191D', surface2: '#22252B', line: '#2A2D34', text: '#F1F2F4', muted: '#9BA1AB',
  pos: '#4ADE80', posSoft: 'rgba(74,222,128,.16)', warn: '#FB923C', track: '#30343C', dash: '#4A4F59',
  acc: '#9AA7FF', accInk: '#0E0F12', accSoft: 'rgba(154,167,255,.16)', edge: 'rgba(255,255,255,.07)',
  over: "#FB923C", overSoft: "rgba(251,146,60,.16)", dark: true
};
const DARKP = Object.assign({}, P);
const LIGHTP = { bg: "#F6F6F3", surface: "#FFFFFF", surface2: "#EEEEE9", line: "#E6E5E0", text: "#15171A", muted: "#61656D", pos: "#137A38", posSoft: "rgba(19,122,56,.12)", warn: "#B03A0B", track: "#E1E0DA", dash: "#A5A29A",
  acc: "#3447D4", accInk: "#FFFFFF", accSoft: "rgba(52,71,212,.12)", edge: "transparent", over: "#B03A0B", overSoft: "rgba(176,58,11,.08)", dark: false };
function setTheme(dark) { // swaps the palette and the CSS variables the stylesheet reads
  Object.assign(P, dark ? DARKP : LIGHTP);
  const st = document.documentElement.style;
  ["bg", "surface", "surface2", "line", "text", "muted", "edge", "acc", "accSoft", "accInk"].forEach(k => st.setProperty("--" + k, P[k]));
}
const DARK_CAT = { '16A34A': '4ADE80', 'EA580C': 'FB923C', '0284C7': '38BDF8', '7C3AED': 'A78BFA', 'DB2777': 'F472B6', '4F46E5': '818CF8', '0D9488': '2DD4BF', 'E11D48': 'FB7185', 'A16207': 'FACC15', '059669': '34D399', '64748B': '94A3B8', 'DC2626': 'F87171', '2563EB': '60A5FA', '65A30D': 'A3E635' };
function hex2rgb(h) { return [0, 2, 4].map(i => parseInt(h.substr(i, 2), 16)); }
function cat(h) { // Palette.cat
  if (!P.dark) return '#' + h;
  if (DARK_CAT[h]) return '#' + DARK_CAT[h];
  const [r, g, b] = hex2rgb(h).map(v => Math.round(v + (255 - v) * 0.25));
  return `rgb(${r},${g},${b})`;
}
function alpha(c, a) {
  let r, g, b;
  if (c[0] === '#') [r, g, b] = hex2rgb(c.slice(1)); else[r, g, b] = c.match(/\d+/g).map(Number);
  return `rgba(${r},${g},${b},${a})`;
}
function mix(a, b, t) { const x = hex2rgb(a.slice(1)), y = hex2rgb(b.slice(1)); return 'rgb(' + x.map((v, i) => Math.round(v + (y[i] - v) * t)).join(',') + ')'; }
function inkOn(c) { const [r, g, b] = hex2rgb(c.slice(1)).map(v => v / 255); return 0.2126 * r + 0.7152 * g + 0.0722 * b > 0.6 ? '#16171A' : '#fff'; }

const CATS = {
  groc: ['Groceries', '16A34A', 'cat:groc'], eat: ['Eating out', 'EA580C', 'cat:eat'], fuel: ['Fuel', '0284C7', 'cat:fuel'],
  shop: ['Shopping', '7C3AED', 'cat:shop'], hobby: ['Hobbies & fun', 'F59E0B', 'cat:hobby'], health: ['Health', '059669', 'cat:health'],
  family: ['Family & friends', 'E11D48', 'cat:family'], in_tax: ['Tax back', '0284C7', 'cat:in_tax'], in_sold: ['Sold', 'EA580C', 'cat:in_sold'],
  in_sal: ['Income', '16A34A', 'cat:income']
};

function fmt(cents) { // Money.format for USD: $1,234.50, whole amounts drop the cents
  const v = Math.abs(Math.round(cents));
  const d = Math.floor(v / 100).toString().replace(/\B(?=(\d{3})+(?!\d))/g, ',');
  const r = v % 100;
  return (cents < 0 && v ? '−' : '') + '$' + d + (r ? '.' + String(r).padStart(2, '0') : '');
}
const esc = s => String(s).replace(/&/g, '&amp;').replace(/</g, '&lt;');
function icon(name, color, size = 20, extra = '') {
  if (name.startsWith('cat:') && window.SOLID && SOLID[name.slice(4)]) // CatArt solid shapes (Phosphor fill, picked 13 Dec)
    return `<svg class="ic" width="${size}" height="${size}" viewBox="0 0 256 256" fill="${color}" style="${extra}"><path d="${SOLID[name.slice(4)]}"/></svg>`;
  return `<svg class="ic" width="${size}" height="${size}" viewBox="0 0 24 24" fill="none" stroke="${color}" stroke-width="1.75" stroke-linecap="round" stroke-linejoin="round" style="${extra}"><path d="${IC[name] || IC.grid}"/></svg>`;
}
function chip(ic, bg, fg, size = 40, isz = 20, rad = 12) { return `<div class="chip" style="width:${size}px;height:${size}px;border-radius:${rad}px;background:${bg}">${icon(ic, fg, isz)}</div>`; }
function catChip(id, size = 40, isz = 20, rad = 12) { const c = cat(CATS[id][1]); return chip(CATS[id][2], alpha(c, P.dark ? .18 : .12), c, size, isz, rad); }
const card = (inner, pad = 16, style = '') => `<div class="card" style="padding:${pad}px;${style}">${inner}</div>`;
const divider = `<div class="divider"></div>`;
const gap = h => `<div style="height:${h}px"></div>`;
function segmented(opts, sel, h = 44, fs = 13) {
  return `<div class="seg">${opts.map((o, i) => `<div class="segp${i === sel ? ' on' : ''}" style="min-height:${h}px;font-size:${fs}px">${o}</div>`).join('')}</div>`;
}
function pill(text, on, ic) {
  return `<div class="pill${on ? ' on' : ''}" style="${ic ? 'padding-left:11px' : ''}">${ic ? icon(ic, on ? P.acc : P.muted, 16) : ''}<span>${text}</span></div>`;
}
const sectionLabel = (t, trailing = '') => `<div class="sect"><div class="grow">${t}</div>${trailing}</div>`;
const link = (t, c = P.acc) => `<div class="tbs" style="color:${c}">${t}</div>`;
const progress = (f, col, track, h = 6) => `<div class="pb" style="height:${h}px;background:${track}"><div data-w="${f}" style="width:${Math.max(0, Math.min(1, f)) * 100}%;height:${h}px;background:${col};border-radius:99px"></div></div>`;

// ---------- demo data: one consistent month (today = 18 Dec) ----------
function demo() {
  return {
    limit: 140000, spent: 81640, total: 2492955, daysLeft: 14, dayFrac: 18 / 31, fab: 294526,
    accounts: [
      { name: 'Checking', icon: 'card', bal: 533215, sub: '$2,450 set aside · $2,882.15 free' },
      { name: 'Savings', icon: 'piggy', bal: 1055000, sub: 'Savings account', lock: true },
      { name: 'Cash', icon: 'cash', bal: 13500, sub: 'In your wallet' },
      { name: 'Stocks', icon: 'trend', bal: 891240, sub: '$412.40 cash · $8,500 in stocks · locked', lock: true }
    ],
    recent: [
      { day: 'Today', name: 'Lidl', cat: 'groc', amt: -2340 },
      { day: 'Today', name: 'Bakery', de: 'Bäckerei', cat: 'eat', amt: -480 },
      { day: 'Yesterday', name: 'Shell', cat: 'fuel', amt: -5210 },
      { day: 'Yesterday', name: 'Netflix', ic: 'repeat', col: '#E91E63', amt: -1599 },
      { day: '16 Dec', name: 'Anna paid back', de: 'Anna hat zurückgezahlt', ic: 'user', col: cat('0284C7'), amt: 4000 }
    ],
    coming: [
      { d: 20, when: 'In 2 days', name: 'Spotify', amt: '−$11.99', tile: '#16A34A' },
      { d: 22, de: 'Handyvertrag', when: 'In 4 days', name: 'Phone plan', amt: '−$25', tile: '#3447D4' },
      { d: 24, de: 'Geschenk für Papa', when: 'In 6 days', name: 'Gift for Dad', amt: '−$80' },
      { d: 28, de: 'Gehalt', when: 'In 10 days', name: 'Salary', amt: '+$2,650', tile: '#16A34A' },
      { d: 30, when: 'In 12 days', name: 'Gym', amt: '−$34.90', tile: '#FF9800' },
      { when: 'No date', name: 'Tom owes you', de: 'Tom schuldet dir', amt: '+$120', owed: true }
    ],
    recurring: [
      { name: 'Spotify', col: '#16A34A', amt: 1199, days: 'in 2 days', acct: 'Checking' },
      { name: 'Phone plan', col: '#3447D4', amt: 2500, days: 'in 4 days', acct: 'Checking' },
      { name: 'Salary', col: '#16A34A', amt: 265000, days: 'in 10 days', acct: 'Checking', income: true },
      { name: 'Gym', col: '#FF9800', amt: 3490, days: 'in 12 days', acct: 'Checking' },
      { name: 'Rent', col: '#7C3AED', amt: 95000, days: 'in 14 days', acct: 'Checking' },
      { name: 'Netflix', col: '#E91E63', amt: 1599, days: 'in 30 days', acct: 'Checking' }
    ],
    cats: [
      { id: 'groc', spent: 31245, lim: 40000, prev: 38910 }, { id: 'eat', spent: 14820, lim: 15000, prev: 13150 },
      { id: 'fuel', spent: 12130, lim: 16000, prev: 9840 }, { id: 'shop', spent: 9675, lim: 12000, prev: 16426 },
      { id: 'hobby', spent: 6200, lim: 5000, prev: 4000 }, { id: 'family', spent: 4680, lim: 0, prev: 3000 },
      { id: 'health', spent: 2890, lim: 0, prev: 1400 }
    ],
    trip: { budget: 300000, spent: 113600, rate: 155.2, total: 2419759, recent: [
      { day: "Today", name: "Ramen", cat: "eat", yen: -1280, amt: -825 }, { day: "Today", name: "Train card top-up", ic: "bus", col: cat("0891B2"), yen: -2000, amt: -1289 },
      { day: "Yesterday", name: "Souvenirs", cat: "shop", yen: -3400, amt: -2191 }, { day: "Yesterday", name: "Hotel Kyoto", ic: "plane", col: cat("0EA5E9"), yen: -18500, amt: -11920 },
      { day: "16 Dec", name: "Convenience store", cat: "groc", yen: -760, amt: -490 }] },
    recPaid: 96599, recDue: 7189, recPrev: 103788,
    goals: [
      { name: 'Japan trip', col: 'DB2777', have: 185000, target: 300000, sub: '≈ $230 a month · + $150 on payday', spent: true },
      { name: 'New laptop', col: '0284C7', have: 60000, target: 120000, sub: '+ $50 on payday', spent: true },
      { name: 'Emergency fund', col: '16A34A', have: 1055000, target: 1200000, sub: 'Savings · + $100 on payday' }
    ]
  };
}

// ---------- shell ----------
function statusBar() {
  return `<div class="status"><span>9:41</span><span class="grow"></span>
  <svg width="17" height="12" viewBox="0 0 17 12" fill="${P.text}"><path d="M8.5 2.2c2.4 0 4.6.9 6.3 2.5l1.1-1.2A10.7 10.7 0 0 0 8.5.5C5.700.5 3.100 1.600 1.100 3.500l1.100 1.200a9 9 0 0 1 6.300-2.500zm0 3.400c1.500 0 2.900.6 4 1.600l1.100-1.200a7.400 7.400 0 0 0-10.200 0l1.100 1.200c1.100-1 2.500-1.600 4-1.600zm0 3.300c-.9 0-1.700.4-2.300 1l2.300 2.400 2.300-2.400c-.6-.6-1.400-1-2.300-1z"/></svg>
  <svg width="16" height="12" viewBox="0 0 16 12" fill="${P.text}"><rect x="0" y="8" width="3" height="4" rx=".7"/><rect x="4.300" y="5.500" width="3" height="6.500" rx=".7"/><rect x="8.600" y="3" width="3" height="9" rx=".7"/><rect x="12.900" y="0" width="3" height="12" rx=".7"/></svg>
  <svg width="25" height="12" viewBox="0 0 25 12"><rect x=".5" y=".5" width="21" height="11" rx="3" fill="none" stroke="${P.text}" opacity=".45"/><rect x="2" y="2" width="15" height="8" rx="1.600" fill="${P.text}"/><rect x="23" y="4" width="1.500" height="4" rx=".7" fill="${P.text}" opacity=".5"/></svg></div>`;
}
function bottomNav(tab) {
  const item = (l, ic, on) => `<div class="navi" style="color:${on ? P.acc : P.muted};font-weight:${on ? 600 : 500}">${icon(ic, on ? P.acc : P.muted, 22)}<span>${l}</span></div>`;
  return `<div class="nav"><div class="navline"></div><div class="navrow">${item(t('Home','Start'), 'nav_home', tab === 0)}${item('Budget', 'nav_budget', tab === 1)}
  <div class="navi"><div class="fab" id="fab">${icon('plus', P.accInk, 26)}</div></div>${item(t('Money','Geld'), 'nav_money', tab === 2)}${item(t('Settings','Optionen'), 'nav_settings', tab === 3)}</div><div class="gest"><i></i></div></div>`;
}
function shell(content, tab, overlay = '') {
  return `<div class="screen">${statusBar()}<div class="content" id="content"><div class="scroll" id="scroll">${content}</div></div>${bottomNav(tab)}${overlay}</div>`;
}

// ---------- Home ----------
let LANG = 'en';
let LOOK = { out: 'plain', sum: 'tiles', rec: 'tiles' };
const RED = () => P.dark ? '#F87171' : '#B91C1C';
const OUT = () => LOOK.out === 'red' ? RED() : P.text;
function setLook(o) { LOOK = Object.assign({ out: 'plain', sum: 'tiles', rec: 'tiles' }, o); if (LOOK.out === 'red') { P.over = RED(); P.overSoft = alpha(RED(), .16); } }
const t = (en, de) => LANG === 'de' ? de : en;
const TRAVEL = '#B45309';
function setAccent(hex) { P.acc = hex; P.accSoft = alpha(hex, P.dark ? .16 : .12); }
const fmtYen = v => (v < 0 ? '−' : '') + '¥' + Math.abs(v).toString().replace(/\B(?=(\d{3})+(?!\d))/g, ',');
function heroTile(v, l) { return `<div class="tile grow"><div class="num" style="font-size:16px;font-weight:600">${v}</div><div style="color:${P.muted};font-size:12px">${l}</div></div>`; }
function heroCard(D) {
  const left = D.limit - D.spent, frac = left / D.limit, perDay = Math.floor(left / D.daysLeft);
  return card(`<div class="row"><div class="grow" style="color:${P.muted};font-size:14px;font-weight:500">${t('Left to spend in December', 'Noch übrig im Dezember')}</div>
    <div class="ibox" style="width:40px;height:40px;background:${P.surface2};margin:4px 0">${icon('pencil', P.muted, 20)}</div></div>${gap(4)}
    <div class="row" style="align-items:baseline;gap:8px"><div class="num" id="heroBig" style="font-size:44px;font-weight:600;line-height:1.15">${fmt(left)}</div><div class="num" style="font-size:15px;color:${P.muted};font-weight:400">${t('of', 'von')} ${fmt(D.limit)}</div></div>${gap(14)}
    <div style="position:relative;height:16px"><div class="pb" style="position:absolute;top:3px;left:0;right:0;height:10px;background:${P.track}"><div id="heroBar" style="width:${frac * 100}%;height:10px;background:${P.acc};border-radius:99px"></div></div>
    <div style="position:absolute;left:calc(${(1 - D.dayFrac) * 100}% - 1px);width:2px;height:16px;border-radius:1px;background:${alpha(P.text,.45)}"></div></div>${gap(16)}
    <div class="row" style="gap:10px">${heroTile(`<span id="heroDay">≈ ${fmt(perDay)}</span>`, t('a day', 'pro Tag'))}${heroTile(D.daysLeft + t(' days', ' Tage'), t('left in the month', 'übrig im Monat'))}</div>${gap(10)}
    <div style="font-size:12px;color:${P.muted}">${t('Free after bills still due:', 'Frei nach noch fälligen Rechnungen:')} <span class="num" id="heroFab" style="color:${P.text};font-weight:600">${fmt(D.fab)}</span></div>`, 20);
}
function tripHero(D) {
  const T = D.trip, left = T.budget - T.spent;
  return `<div class="row" style="gap:8px;padding-bottom:8px">${pill('Trip ¥', true, 'plane')}${pill('Month $', false)}</div>` + card(`<div class="row"><div class="grow" style="color:${P.muted};font-size:14px;font-weight:500">Left of trip budget</div>
    <div style="height:40px;margin:4px 0;border-radius:99px;background:${TRAVEL};color:#fff;font-size:13px;font-weight:600;padding:0 14px;display:flex;align-items:center">Turn off</div></div>${gap(4)}
    <div class="row" style="align-items:baseline;gap:8px"><div class="num" id="tripBig" style="font-size:44px;font-weight:600;line-height:1.15">${fmtYen(left)}</div><div class="num" style="font-size:15px;color:${P.muted};font-weight:400">of ${fmtYen(T.budget)}</div></div>
    <div class="num" style="font-size:14px;font-weight:500;color:${P.muted}">≈ ${fmt(Math.round(left / T.rate * 100))}</div>${gap(14)}
    <div style="height:16px;padding-top:3px"><div class="pb" style="height:10px;background:${P.track}"><div id="tripBar" style="width:${left / T.budget * 100}%;height:10px;background:${TRAVEL};border-radius:99px"></div></div></div>${gap(16)}
    <div class="row" style="gap:10px">${heroTile(fmtYen(T.spent), 'on this trip')}${heroTile(D.daysLeft + ' days', 'left in the month')}</div>`, 20);
}
function txRow(x) {
  const col = x.cat ? cat(CATS[x.cat][1]) : x.col;
  const ic = x.cat ? CATS[x.cat][2] : x.ic;
  const amt = x.yen ? fmtYen(x.yen) : (x.amt > 0 ? '+' : '−') + fmt(Math.abs(x.amt));
  return `<div class="row txr" ${x.id ? `id="${x.id}"` : ''}>${chip(ic, alpha(col, P.dark ? .18 : .12), col, 34, 17, 17)}<div class="grow ell" style="font-size:15px;font-weight:500">${esc(LANG === 'de' && x.de ? x.de : x.name)}</div>
    <div class="col" style="align-items:flex-end"><div class="num" style="font-size:15px;font-weight:600;color:${x.amt > 0 ? P.pos : OUT()}">${amt}</div>${x.yen ? `<div style="color:${P.muted};font-size:12px">≈ −${fmt(Math.abs(x.amt))}</div>` : ''}</div></div>`;
}
function recentCard(list) {
  let h = '', prev = null;
  const dl = d => LANG === 'de' ? ({ Today: 'Heute', Yesterday: 'Gestern', '16 Dec': '16.12.' })[d] : d;
  list.forEach((x, i) => {
    if (x.day !== prev) h += `<div style="color:${P.muted};font-size:12px;font-weight:600;padding:${i ? 10 : 12}px 0 2px">${dl(x.day)}</div>`; else h += divider;
    h += txRow(x); prev = x.day;
  });
  return `<div class="card" id="recent" style="padding:0 16px 4px;margin-top:4px;border:none">${h}</div>`;
}
function comingUp(D, style = 'tiles') {
  const when = r => LANG === 'de' ? (r.d ? `In ${r.d - 18} Tagen` : 'Kein Datum') : r.when;
  const name = r => LANG === 'de' && r.de ? r.de : r.name;
  let body;
  if (style === 'tiles') body = `<div class="hscroll">` + D.coming.map(r => {
    const bg = r.tile || (r.owed ? P.posSoft : P.surface), ink = r.tile ? inkOn(r.tile) : P.text;
    const tone = r.tile ? ink : (r.owed ? P.pos : OUT());
    return `<div class="ctile" style="background:${bg};${!r.tile && !r.owed ? `border:1px solid ${P.edge};` : ''}"><div style="color:${ink};opacity:.85;font-size:13px;font-weight:600">${when(r)}</div>${gap(18)}
      <div class="ell" style="color:${ink};font-size:15px;font-weight:600">${name(r)}</div><div class="num" style="font-size:18px;font-weight:700;color:${tone}">${r.amt}</div></div>`;
  }).join('') + `</div>`;
  else {
    const tone = r => r.amt[0] === '+' ? P.pos : OUT();
    const rows = D.coming.map(r => style === 'compact'
      ? `<div class="row" style="min-height:52px;padding:8px 0;gap:12px">${r.tile ? `<div class="chip" style="width:34px;height:34px;border-radius:50%;background:${r.tile};border:1px solid ${P.line};color:${inkOn(r.tile)};font-size:15px;font-weight:700">${r.name[0]}</div>` : r.owed ? chip('user', P.posSoft, P.pos, 34, 17, 17) : chip('gift', P.surface2, P.muted, 34, 17, 17)}
          <div class="grow ell" style="font-size:15px;font-weight:500">${name(r)}</div><div class="col" style="align-items:flex-end"><div class="num" style="font-size:15px;font-weight:600;color:${tone(r)}">${r.amt}</div><div style="color:${P.muted};font-size:12px">${when(r).replace(/^I/, 'i')}</div></div></div>`
      : `<div class="row" style="padding:10px 0;gap:14px;align-items:stretch"><div class="col" style="width:40px;align-items:center;justify-content:center"><div class="num" style="font-size:20px;font-weight:700">${r.d || '–'}</div><div style="color:${P.muted};font-size:12px">${r.d ? 'Dec' : 'any'}</div></div>
          <div style="width:1px;background:${P.line}"></div><div class="grow col" style="justify-content:center"><div class="ell" style="font-size:16px;font-weight:500">${name(r)}</div><div style="color:${P.muted};font-size:13px">${r.owed ? 'Lent' : 'Checking'}</div></div>
          <div class="num" style="font-size:16px;font-weight:600;color:${tone(r)};align-self:center">${r.amt}</div></div>`).join(divider);
    body = `<div class="card" style="padding:4px 16px">${rows}</div>`;
  }
  return `<div class="row" style="padding:0 4px"><div class="grow" style="font-size:15px;font-weight:600">${t('Coming up', 'Demnächst')}</div>${link(t('See all', 'Alle ansehen'))}</div>${gap(4)}<div id="comingBody">${body}</div>
    <div style="color:${P.acc};font-size:13px;font-weight:600;padding:14px 8px 0 4px;min-height:48px">${t('See all 8', 'Alle 8 ansehen')}</div>`;
}
function recurringSummary(D) {
  const tot = D.recurring.filter(r => !r.income).reduce((a, r) => a + r.amt, 0);
  return card(`<div class="row" style="gap:12px">${chip('repeat', P.surface2, P.text)}<div class="grow"><div style="font-size:16px;font-weight:500">${t('Recurring payments', 'Wiederkehrende Zahlungen')}</div>
    <div style="color:${P.muted};font-size:13px"><span class="num" style="color:${P.text};font-weight:600">${fmt(tot)}</span>${t(' a month', ' im Monat')}</div><div style="color:${P.muted};font-size:13px">${t('5 payments · 1 income', '5 Zahlungen · 1 Einnahme')}</div></div>${icon('chevron', P.muted, 16)}</div>${gap(10)}
    <div class="row">${D.recurring.map(r => `<div style="width:22px;height:22px;border-radius:50%;background:${P.surface};padding:2px;margin-right:-6px"><div style="width:18px;height:18px;border-radius:50%;background:${r.col};border:1px solid ${P.line}"></div></div>`).join('')}</div>`);
}
function home(D, o = {}) {
  const accts = D.accounts.map(a => `<div class="card" style="width:148px;flex:none;padding:14px">${chip(a.icon, P.surface2, P.text, 32, 18, 10)}${gap(10)}
    <div style="color:${P.muted};font-size:13px;font-weight:500">${a.name}</div><div class="num" style="font-size:18px;font-weight:600">${fmt(a.bal)}</div></div>`).join('');
  return `<div class="pad">
    <div class="blk row" style="padding:0 4px"><div class="grow"><div style="color:${P.muted};font-size:13px;font-weight:500">${t('Total balance', 'Gesamtstand')}</div><div class="num" id="total" style="font-size:30px;font-weight:500;line-height:1.2;margin-top:2px">${fmt(o.trip ? D.trip.total : D.total)}</div></div>
      <div class="ibox" style="background:${P.surface}">${icon('eye', P.muted, 20)}</div></div>
    <div class="blk" id="hero">${o.trip ? tripHero(D) : heroCard(D)}</div>
    <div class="blk hscroll" style="gap:10px">${accts}</div>
    <div class="blk row" style="min-height:48px;padding:0 4px"><div class="grow" style="font-size:15px;font-weight:600">${t('Recent', 'Zuletzt')}</div>${link(t('See all', 'Alle ansehen'))}</div>
    ${recentCard(o.trip ? D.trip.recent : D.recent)}
    <div class="blk" id="coming">${comingUp(D, o.coming)}</div>
    <div class="blk">${recurringSummary(D)}</div></div>`;
}

// ---------- Budget ----------
function budgetHead(view) {
  return `<div class="row" style="padding-left:4px"><div class="grow h1">Budget</div><div class="row" style="background:${P.surface};border-radius:99px">
    <div class="b48">${icon('back', P.text, 16)}</div><div style="width:112px;text-align:center;font-size:13px;font-weight:600">December</div><div class="b48" style="opacity:.3">${icon('chevron', P.text, 16)}</div></div></div>
    ${segmented(['List', 'Chart', 'Calendar'], view)}`;
}
function catBar(c) {
  const [name, hexc] = CATS[c.id], col = cat(hexc), over = c.lim > 0 && c.spent > c.lim, near = c.lim > 0 && !over && c.spent * 100 >= c.lim * 85;
  const w = c.lim === 0 ? 0 : over ? 1 : (c.lim - c.spent) / c.lim;
  const note = over ? fmt(c.spent - c.lim) + ' over' : fmt(c.lim - c.spent) + ' left';
  return `<div class="row" style="padding:12px 0;gap:12px">${catChip(c.id)}<div class="grow col" style="gap:8px"><div class="row" style="gap:8px"><div class="grow ell" style="font-size:16px;font-weight:500">${name}</div>
    ${near ? `<div style="width:7px;height:7px;border-radius:50%;background:${P.over}"></div>` : ''}${c.lim === 0 ? `<div class="num" style="font-size:15px;font-weight:600">${fmt(c.spent)}</div>` : ''}</div>
    ${c.lim > 0 ? `<div class="catbar">${progress(w, over ? P.over : col, P.track, 8)}</div><div style="color:${P.muted};font-size:13px"><span class="num" style="color:${over ? P.over : P.text};font-weight:600">${note}</span> · ${fmt(c.spent)} of ${fmt(c.lim)}</div>` : `<div style="color:${P.muted};font-size:13px">No limit</div>`}</div></div>`;
}
function budgetList(D) {
  const left = D.limit - D.spent;
  const withLimit = D.cats.filter(c => c.lim > 0), noLimit = D.cats.filter(c => !c.lim);
  const recRow = `${divider}<div style="padding:12px 0 4px"><div style="color:${P.muted};font-size:13px;font-weight:600">↻ Recurring · not in your limit</div><div style="color:${P.muted};font-size:12px;margin-top:2px">Paid ${fmt(D.recPaid)} · still due ${fmt(D.recDue)}</div></div>${divider}
    <div class="row" style="padding:10px 0;gap:12px">${chip('repeat', alpha(P.muted, P.dark ? .18 : .12), P.muted, 36, 18, 11)}<div class="grow col" style="gap:2px"><div class="row" style="gap:6px"><div style="font-size:15px;font-weight:500">Recurring</div><div style="color:${P.muted};font-size:12px;font-weight:600;background:${P.surface2};border-radius:99px;padding:0 6px">↻</div></div>
    ${['Rent · Paid 1 Dec · $950', 'Netflix · Paid 17 Dec · $15.99', 'Spotify · in 2 days · $11.99', 'Phone plan · in 4 days · $25', 'Gym · in 12 days · $34.90'].map(t => `<div style="color:${P.muted};font-size:12px">${t}</div>`).join('')}</div><div class="num" style="font-size:15px;font-weight:600">${fmt(D.recPaid + D.recDue)}</div></div>`;
  return `<div class="pad col" style="gap:16px;padding-top:16px">${budgetHead(0)}
    <div class="card" style="padding:18px"><div class="row"><div class="grow" style="color:${P.muted};font-size:14px;font-weight:500">Left this month</div><div class="ibox" style="width:40px;height:40px;background:${P.surface2};margin:4px 0">${icon('pencil', P.muted, 20)}</div></div>
      <div class="num" style="font-size:40px;font-weight:600;line-height:1.2">${fmt(left)}</div>${gap(14)}<div id="drain">${progress(left / D.limit, P.acc, P.track, 12)}</div>${gap(10)}
      <div class="row" style="font-size:14px"><span style="color:${P.muted}">Spent&nbsp;</span><span class="num grow" style="font-weight:600">${fmt(D.spent)}</span><span style="color:${P.muted}">Limit&nbsp;</span><span class="num" style="font-weight:600">${fmt(D.limit)}</span></div>${gap(6)}
      <div style="color:${P.muted};font-size:12px">Recurring ${fmt(D.recPaid + D.recDue)} not counted · change in Settings</div></div>
    ${sectionLabel('Spending by category', link('Edit limits'))}
    <div class="card" style="padding:4px 16px">${withLimit.concat(noLimit).map(catBar).join(divider)}${recRow}</div>
    ${sectionLabel('Money in', link('All'))}
    <div class="card" style="padding:12px 16px"><div class="row" style="font-size:13px"><span style="color:${P.muted}">Received&nbsp;</span><span class="num grow" style="color:${P.pos};font-weight:600">+$326</span><span style="color:${P.muted}">Expected&nbsp;</span><span class="num" style="font-weight:600">+$2,650</span></div></div></div>`;
}
function donut(slices, size = 112, w = 18) {
  const r = (size - w) / 2, c = 2 * Math.PI * r, total = slices.reduce((a, s) => a + s[0], 0);
  let start = 0, h = `<circle cx="${size / 2}" cy="${size / 2}" r="${r}" fill="none" stroke="${P.surface2}" stroke-width="${w}"/>`;
  const gapDeg = 2;
  slices.forEach(([v, col]) => {
    const sweep = 360 * v / total, len = Math.max(0.5, sweep - gapDeg) / 360 * c;
    h += `<circle class="slice" cx="${size / 2}" cy="${size / 2}" r="${r}" fill="none" stroke="${col}" stroke-width="${w}" stroke-dasharray="${len} ${c}" data-len="${len}" data-c="${c}" transform="rotate(${-90 + start + gapDeg / 2} ${size / 2} ${size / 2})"/>`;
    start += sweep;
  });
  return `<svg width="${size}" height="${size}" style="flex:none">${h}</svg>`;
}
function budgetChart(D) {
  const cats = D.cats.slice().sort((a, b) => b.spent - a.spent);
  const everyday = cats.reduce((a, c) => a + c.spent, 0), out = everyday + D.recPaid;
  const prevOut = cats.reduce((a, c) => a + c.prev, 0) + D.recPrev;
  const slices = cats.map(c => [c.spent, cat(CATS[c.id][1])]).concat([[D.recPaid, P.muted]]);
  const rows = [{ name: 'Recurring ↻', ic: 'repeat', col: P.muted, now: D.recPaid, before: D.recPrev }].concat(cats.map(c => ({ name: CATS[c.id][0], ic: CATS[c.id][2], col: cat(CATS[c.id][1]), now: c.spent, before: c.prev })));
  const maxV = Math.max(...rows.map(r => Math.max(r.now, r.before)));
  const bars = rows.map(r => {
    const d = r.now - r.before;
    return `<div class="col" style="gap:4px"><div class="row" style="gap:8px">${icon(r.ic, r.col, 18)}<div class="grow" style="font-size:15px;font-weight:500">${r.name}</div><div class="num" style="font-size:15px;font-weight:600">${fmt(r.now)}</div>
      <div class="num" style="font-size:13px;font-weight:600;color:${d < 0 ? P.pos : P.over}">${d > 0 ? '+' : '−'}${fmt(Math.abs(d))}</div></div><div class="vbar">${progress(r.now / maxV, r.col, 'transparent', 7)}</div><div class="vbar">${progress(r.before / maxV, P.track, 'transparent', 7)}</div></div>`;
  }).join(gap(14));
  return `<div class="pad col" style="gap:16px;padding-top:16px">${budgetHead(1)}${sectionLabel('Money out')}
    ${card(`<div class="row" style="gap:16px">${donut(slices)}<div class="grow col" style="gap:2px"><div class="num" style="font-size:22px;font-weight:600">${fmt(out)}</div><div style="color:${P.muted};font-size:13px">out in December</div>
      <div style="color:${P.muted};font-size:12px">${fmt(everyday)} everyday · ${fmt(D.recPaid)} recurring</div><div style="color:${P.pos};font-size:13px;font-weight:600">${fmt(prevOut - out)} less than November</div></div></div>`)}
    ${sectionLabel('December vs. November')}${card(bars + gap(12) + `<div style="color:${P.muted};font-size:12px">Coloured = December, grey = November.</div>`)}</div>`;
}

// ---------- Money ----------
function moneyHead(part) { return `<div class="h1" style="padding-left:4px">Money</div>${segmented(['Accounts', 'Goals', 'Coming up'], part)}`; }
function splitSum(D) {
  const cols = [P.acc, P.pos, cat('A16207'), cat('7C3AED')], sum = D.accounts.reduce((a, x) => a + x.bal, 0), pcts = [21, 42, 1, 36];
  return `<div class="row" id="splitbar" style="height:14px;border-radius:7px;overflow:hidden;gap:2px">${D.accounts.map((a, i) => `<div style="flex:${Math.max(a.bal, sum / 60)};height:14px;background:${cols[i]}"></div>`).join('')}</div>${gap(12)}
    ${D.accounts.map((a, i) => `<div class="row" style="padding:3px 0;gap:10px">${chip(a.icon, alpha(cols[i], P.dark ? .2 : .14), cols[i], 26, 15, 8)}<div class="grow" style="color:${P.muted};font-size:13px">${a.name}</div><div class="num" style="font-size:13px;font-weight:600">${pcts[i]}%</div></div>`).join('')}${gap(10)}${divider}
    <div class="row" style="padding-top:10px"><div class="grow" style="font-size:14px">After planned &amp; owed</div><div class="num" style="font-size:16px;font-weight:600;color:${P.acc}">${fmt(D.total + 4000)}</div></div>`;
}
function moneyAccounts(D) {
  const st = (l, v, c) => `<div class="tile grow"><div style="color:${P.muted};font-size:12px">${l}</div><div class="num" style="font-size:16px;font-weight:600;color:${c}">${v}</div></div>`;
  const rows = D.accounts.map(a => `<div class="row" style="padding:12px 0;gap:12px">${chip(a.icon, P.surface2, P.text)}<div class="grow"><div class="row" style="gap:8px"><div class="grow" style="font-size:16px;font-weight:500">${a.name}</div>${a.lock ? icon('lock', P.muted, 13) : ''}
    <div class="num" style="font-size:16px;font-weight:600">${fmt(a.bal)}</div></div><div style="color:${P.muted};font-size:13px;line-height:17px">${a.sub}</div></div></div>`).join(divider);
  return `<div class="pad col" style="gap:16px;padding-top:16px">${moneyHead(0)}
    <div class="card" style="padding:18px"><div class="row"><div class="grow" style="color:${P.muted};font-size:14px;font-weight:500">Net worth today</div><div style="margin:6px 0">${pill('Trip', false, 'plane')}</div></div>
      <div class="num" style="font-size:40px;font-weight:600;line-height:1.2">${fmt(D.total)}</div><div style="color:${P.muted};font-size:13px">Accounts, cash and stocks. Money owed to you counts when it arrives.</div>${gap(14)}
${LOOK.sum === 'split' ? splitSum(D) : `      <div class="row" style="gap:8px">${st('Savings', '$13,000', P.pos)}${st('Stocks', '$8,912.40', P.text)}</div>${gap(8)}
      <div class="row tile" style="padding:12px"><div class="grow" style="color:${P.muted};font-size:13px">After planned &amp; owed</div><div class="num" style="font-size:16px;font-weight:600;color:${P.acc}">${fmt(D.total + 4000)}</div>`}</div></div>
    ${sectionLabel('Accounts', link('Manage'))}
    <div class="card" style="padding:4px 16px">${rows}${divider}<div style="padding:14px 0;color:${P.acc};font-size:15px;font-weight:600">+ Cash in another currency</div></div>
    ${sectionLabel('Money in', `<span class="num" style="font-size:13px;font-weight:600;color:${P.pos}">+$2,650 a month</span>`)}
    <div class="card" style="padding:4px 16px"><div class="row" style="padding:12px 0;gap:12px">${chip('arrowIn', P.posSoft, P.pos)}<div class="grow"><div style="font-size:16px;font-weight:500">Salary</div><div style="color:${P.muted};font-size:13px">Monthly · 28 Dec</div></div><div class="num" style="font-size:16px;font-weight:600;color:${P.pos}">+$2,650</div></div></div></div>`;
}
function ring(frac, col) {
  const s = 56, w = 6, r = (s - w) / 2, c = 2 * Math.PI * r;
  return `<div style="position:relative;width:56px;height:56px;flex:none"><svg width="56" height="56"><circle cx="28" cy="28" r="${r}" fill="none" stroke="${P.surface2}" stroke-width="${w}"/>
    <circle class="ring" cx="28" cy="28" r="${r}" fill="none" stroke="${col}" stroke-width="${w}" stroke-linecap="round" stroke-dasharray="${c * frac} ${c}" data-len="${c * frac}" data-c="${c}" transform="rotate(-90 28 28)"/></svg>
    <div class="num" style="position:absolute;inset:0;display:flex;align-items:center;justify-content:center;font-size:12px;font-weight:600"><span class="ringpct" data-v="${Math.round(frac * 100)}">${Math.round(frac * 100)}%</span></div></div>`;
}
function moneyGoals(D) {
  const sb = (t, filled) => `<div style="border-radius:10px;background:${filled ? P.acc : P.surface2};color:${filled ? P.accInk : P.text};font-size:12.5px;font-weight:600;min-height:32px;padding:6px 11px;display:flex;align-items:center;margin:8px 0">${t}</div>`;
  const rows = D.goals.map(g => `<div class="row" style="padding:10px 0;gap:12px">${ring(g.have / g.target, cat(g.col))}<div class="grow col" style="gap:2px"><div class="ell" style="font-size:16px;font-weight:500">${g.name}</div>
    <div class="num" style="font-size:14px;font-weight:500">${fmt(g.have)} of ${fmt(g.target)}</div><div style="color:${P.muted};font-size:12px">${g.sub}</div><div class="row" style="gap:6px;margin-top:5px">${sb('+ Set aside', true)}${g.spent ? sb('Spent', false) : ''}</div></div></div>`).join(divider);
  return `<div class="pad col" style="gap:16px;padding-top:16px">${moneyHead(1)}${sectionLabel('Goals', link('+ New goal'))}<div class="card" style="padding:4px 16px">${rows}</div>
    ${sectionLabel('Done goals (2)', link('Show'))}</div>`;
}

// ---------- Recurring page ----------
function recTop(D, tot) {
  const pays = D.recurring.filter(r => !r.income).slice().sort((x, y) => y.amt - x.amt);
  const inc = `<div class="num" style="font-size:14px;font-weight:600;color:${P.pos}">Money in: +$2,650 a month</div>`;
  if (LOOK.rec === 'split') return `<div class="card" style="padding:18px"><div class="row"><div class="grow" style="color:${P.muted};font-size:14px;font-weight:500">Per month</div><div style="width:150px">${segmented(['Month', 'Year'], 0)}</div></div>
    <div class="num" style="font-size:40px;font-weight:600;line-height:1.2">${fmt(tot)}</div>${gap(12)}<div class="row" style="height:12px;border-radius:6px;overflow:hidden;gap:2px">${pays.map(r => `<div style="flex:${Math.max(r.amt, tot / 80)};height:12px;background:${r.col}"></div>`).join('')}</div>${gap(10)}${inc}
    <div style="color:${P.muted};font-size:13px">Not part of your spending limit.</div></div>`;
  if (LOOK.rec === 'days') { const hits = { 2: '#16A34A', 4: '#3447D4', 12: '#FF9800', 14: '#7C3AED' };
    return `<div class="card" style="padding:18px"><div style="color:${P.muted};font-size:14px;font-weight:500">Next 30 days</div><div class="num" style="font-size:40px;font-weight:600;line-height:1.2">$1,021.89</div>${gap(12)}
    <div class="row" style="height:26px;gap:2px;align-items:flex-end">${[...Array(30)].map((_, i) => `<div style="flex:1;height:${hits[i] ? 26 : 12}px;border-radius:3px;background:${hits[i] || P.surface2}"></div>`).join('')}</div>
    <div class="row" style="padding-top:6px;color:${P.muted};font-size:12px"><div class="grow">Today</div><div>16 Jan 2027</div></div>${gap(8)}<div class="num" style="font-size:13px;font-weight:500;color:${P.muted}">Per month ${fmt(tot)} · per year ${fmt(tot * 12)}</div>${inc}</div>`; }
  return card(segmented(['Month', 'Year'], 0) + gap(12) + `<div style="color:${P.muted};font-size:14px;font-weight:500">Per month</div><div class="num" style="font-size:32px;font-weight:600;line-height:1.2">${fmt(tot)}</div>${gap(6)}
      <div class="num" style="font-size:14px;font-weight:600;color:${P.pos}">Money in: +$2,650 a month</div>${gap(4)}<div style="color:${P.muted};font-size:13px;line-height:18px">Booked on their day by themselves. Not part of your spending limit.</div>`);
}

function recurringPage(D) {
  const tot = D.recurring.filter(r => !r.income).reduce((a, r) => a + r.amt, 0);
  const cards = D.recurring.map(r => `<div class="row" style="border-radius:20px;background:${mix(P.surface, r.col, .2)};padding:14px;gap:12px">
    <div class="chip" style="width:42px;height:42px;border-radius:13px;background:${r.col};color:${inkOn(r.col)};font-size:17px;font-weight:700">${r.name[0]}</div>
    <div class="grow"><div style="font-size:16px;font-weight:600">${r.name}</div><div style="color:${P.muted};font-size:13px">${r.income ? 'Money in · ' : ''}Monthly · ${r.acct}</div></div>
    <div class="col" style="align-items:flex-end;gap:4px"><div class="num" style="font-size:17px;font-weight:600;color:${r.income ? P.pos : OUT()}">${r.income ? '+' : '−'}${fmt(r.amt)}</div>
    <div style="background:rgba(241,242,244,.08);border-radius:99px;padding:2px 8px;font-size:12px;font-weight:600">${r.days}</div></div></div>`).join('');
  return `<div class="pad col" style="gap:16px;padding-top:8px"><div class="row" style="gap:8px"><div class="ibox" style="background:${P.surface}">${icon('back', P.text, 20)}</div><div class="grow h1" style="font-size:22px">Recurring</div></div>
    <div id="rectop">${recTop(D, tot)}</div>
    <div class="row" style="gap:6px"><div style="color:${P.muted};font-size:13px;padding:0 4px">Sort</div>${pill('Next payment', true)}${pill('Price', false)}</div>${cards}</div>`;
}

// ---------- the + sheet (new spending) ----------
function entrySheet(amount = '23.40', note = 'Lidl', guessed = true) {
  const keys = ['1', '2', '3', '4', '5', '6', '7', '8', '9', '.', '0', '<'];
  const has = amount && amount !== '0';
  const catId = guessed ? 'groc' : null, col = guessed ? cat(CATS.groc[1]) : cat('64748B');
  return `<div class="scrim" id="scrim"></div><div class="sheet" id="sheet"><div class="grab"></div>
    <div class="row" style="gap:8px"><div class="grow">${segmented(['Spent', 'Received', 'Move', 'Lent'], 0, 40, 12)}</div><div class="ibox" style="background:${P.surface}">${icon('close', P.text, 20)}</div></div>
    <div class="grow col" style="gap:12px">
    <div class="row" style="justify-content:center;align-items:baseline;gap:6px;padding:6px 0"><div class="num" id="amt" style="font-size:56px;font-weight:600;line-height:1.15">${amount || '0'}</div>
      <div class="num" style="font-size:28px;font-weight:500;color:${P.muted};background:${P.surface2};border-radius:10px;padding:2px 8px">$ ▾</div></div>
    <div class="row" style="height:48px;border-radius:14px;background:${P.surface};border:1px solid ${P.edge};padding:0 14px;gap:10px">${icon('pencil', P.muted, 18)}<div id="note" style="font-size:16px;color:${note ? P.text : P.muted}">${note ? esc(note) : 'What for? e.g. Lidl, Amazon'}</div></div>
    <div class="row" id="catrow" style="border-radius:14px;background:${P.surface};padding:8px 14px 8px 8px;gap:10px"><div class="chip" style="width:34px;height:34px;border-radius:10px;background:${alpha(col, .2)}">${icon(guessed ? 'cat:groc' : 'grid', col, 18)}</div>
      <div class="grow"><div style="font-size:15px;font-weight:600">${guessed ? 'Groceries' : 'Other'}</div>${guessed ? `<div class="row" style="gap:4px">${icon('sparkle', col, 11)}<span style="color:${P.muted};font-size:12px;font-weight:500">Guessed from the name</span></div>` : ''}</div>
      <div style="color:${P.acc};font-size:14px;font-weight:600">Change</div></div>
    <div class="row" style="border-radius:14px;background:${P.surface};padding:12px 14px;gap:10px"><div class="grow" style="font-size:14px">From Checking · today</div><div style="color:${P.acc};font-size:14px;font-weight:600">Change</div></div></div>
    <div class="keys">${keys.map(k => `<div class="key" data-k="${k}">${k === '<' ? icon('backspace', P.text, 24) : `<span class="num">${k}</span>`}</div>`).join('')}</div>
    <div class="big${has ? '' : ' off'}" id="save"><div style="font-size:16px;font-weight:700">${has ? 'Add −$' + amount : 'Enter an amount'}</div>${has && guessed ? `<div style="font-size:12px;font-weight:500;opacity:.85">Groceries</div>` : ''}</div>
    <div class="gest" style="margin:-6px 0 -10px"><i></i></div></div>`;
}

// the launcher icon: the wallet line icon in white on the dark tile
function appIcon(size) {
  return `<div style="width:${size}px;height:${size}px;border-radius:${size * .23}px;background:#17191D;border:1px solid rgba(255,255,255,.08);display:flex;align-items:center;justify-content:center;flex:none">${icon('nav_money', P.acc, size * .52)}</div>`;
}

// ---------- added 13 Dec 2026: stock page (PR 73) and bills picker (PR 68/69) ----------
function sheetHeader(title, sub, ic) {
  return `<div class="row" style="gap:12px">${ic ? chip(ic, P.accSoft, P.acc, 48, 24, 14) : ''}<div class="grow col" style="gap:2px"><div style="font-size:18px;font-weight:600">${title}</div>${sub ? `<div style="color:${P.muted};font-size:13px">${sub}</div>` : ''}</div>
    <div class="ibox" style="background:${P.surface}">${icon('close', P.text, 20)}</div></div>`;
}
const softBtn = (t, bg = P.surface2, fg = P.text, id = '') => `<div ${id ? `id="${id}"` : ''} class="grow" style="height:48px;border-radius:12px;background:${bg};color:${fg};display:flex;align-items:center;justify-content:center;font-size:14px;font-weight:600">${t}</div>`;
function stockPage() {
  const hist = [['1 Dec', 'Bought 0.85 × $117.60', 'Savings plan', -10000], ['14 Nov', 'Dividend', '', 4820], ['1 Nov', 'Bought 0.88 × $113.40', 'Savings plan', -10000],
    ['1 Oct', 'Bought 0.9 × $111.10', 'Savings plan', -10000], ['12 Sep', 'Sold 5 × $109.30', 'fee $1', 54550], ['1 Sep', 'Bought 0.92 × $108.70', 'Savings plan', -10000]];
  const rows = hist.map(([d, l, x, a]) => `<div class="row" style="padding:10px 0;gap:0"><div style="width:52px;color:${P.muted};font-size:12.5px">${d}</div><div class="grow"><div style="font-size:14px;font-weight:500">${l}</div>${x ? `<div style="color:${P.muted};font-size:12px">${x}</div>` : ''}</div>
    <div class="num" style="font-size:14px;font-weight:600;color:${a >= 0 ? P.pos : P.text}">${a >= 0 ? '+' : '−'}${fmt(Math.abs(a))}</div></div>`).join(divider);
  return `<div class="scrim" id="scrim"></div><div class="sheet" id="sheet" style="top:120px"><div class="grab"></div>
    ${sheetHeader('MSCI World ETF', 'Stocks · 72 shares × $118.05', 'trend')}
    <div><div class="num" id="stockval" style="font-size:34px;font-weight:500;line-height:1.2">$8,499.60</div>
    <div style="font-size:13px;color:${P.muted};margin-top:2px">Bought for $7,560 · avg $105 · <b style="color:${P.pos};font-weight:600">+$939.60 (+12.4%)</b></div></div>
    <div class="row" style="gap:8px">${softBtn('Buy', P.surface2, P.text, 'buy')}${softBtn('Sell', P.surface2, P.text, 'sell')}${softBtn('Dividend', P.accSoft, P.acc, 'div')}</div>
    <div style="color:${P.pos};font-size:13px;font-weight:600">Dividends this year: $96.40</div>
    <div style="font-size:15px;font-weight:600">History</div>
    <div class="card" id="hist" style="padding:2px 14px">${rows}</div></div>`;
}
const PIECE = { 2000: '2563EB', 1000: 'DC2626', 500: '64748B', 100: 'A8A29E', 25: 'A8A29E', 10: 'CA8A04', 5: 'B45309' };
const pieceLab = v => v >= 100 ? '$' + v / 100 : v + '¢';
function pieceRow(v, sub, n, id = '') {
  const c = cat(PIECE[v] || '64748B'), sq = v >= 100;
  const btn = ic => `<div style="width:40px;height:40px;border-radius:12px;background:${P.surface2};display:flex;align-items:center;justify-content:center">${icon(ic, P.text, 18)}</div>`;
  return `<div class="row" ${id ? `id="${id}"` : ''} style="padding:6px 0;gap:10px"><div style="width:58px;height:32px;border-radius:${sq ? 8 : 16}px;background:${alpha(c, .15)};color:${c};font-size:14px;font-weight:600;display:flex;align-items:center;justify-content:center">${pieceLab(v)}</div>
    <div class="grow" style="color:${P.muted};font-size:13px">${sub}</div>${btn('minus')}<div class="num" style="min-width:28px;text-align:center;font-size:16px;font-weight:600">${n}</div>${btn('plus')}</div>`;
}
function billsSheet(step = 2) { // step 0 nothing picked, 1 $5 picked, 2 change shown
  const paid = step >= 1, ok = step >= 2;
  const chipB = (t, v) => { const c = cat(PIECE[v]); return `<div style="border-radius:99px;background:${alpha(c, .15)};color:${c};font-size:12px;font-weight:600;padding:3px 9px">${t}</div>`; };
  return `<div class="scrim" id="scrim"></div><div class="sheet" id="sheet" style="top:150px"><div class="grab"></div>
    ${sheetHeader('What did you pay with?', 'Bakery −$4.80 · Cash')}
    <div class="card" style="padding:4px 14px">${pieceRow(2000, 'of 3', 0)}${pieceRow(1000, 'of 2', 0)}${pieceRow(500, 'of 2', paid ? 1 : 0, 'p5')}${pieceRow(100, 'of 4', 0)}${pieceRow(25, 'of 6', 0)}</div>
    <div class="card" id="chg" style="padding:10px 14px;opacity:${ok ? 1 : 0}"><div class="row"><div class="grow"><div style="font-size:14px;font-weight:600">Change back $0.20</div><div class="row" style="gap:6px;margin-top:4px">${chipB('2 × 10¢', 10)}</div></div><div style="color:${P.acc};font-size:13px;font-weight:600">Change</div></div></div>
    <div class="row" style="border-radius:12px;background:${ok ? P.posSoft : P.overSoft};padding:9px 12px;gap:8px">${icon(ok ? 'check' : 'adjust', ok ? P.pos : P.warn, 18)}<div style="color:${ok ? P.pos : P.warn};font-size:13px;font-weight:600">${ok ? 'Paid $5 · $0.20 back · comes to $4.80' : '$0 of $4.80 · $4.80 still to pick'}</div></div>
    <div style="text-align:center;color:${P.acc};font-size:13px;font-weight:600">Skip, I'll count later</div>
    <div class="big${ok ? '' : ' off'}" id="save"><div style="font-size:16px;font-weight:700">Add −$4.80</div><div style="font-size:12px;font-weight:500;opacity:.85">Your count stays right</div></div>
    <div class="gest" style="margin:-6px 0 -10px"><i></i></div></div>`;
}
