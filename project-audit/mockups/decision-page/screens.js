// Screens for the "less empty space" page. Built on lib.js helpers (rebuilt from the Compose code), dark, 360 dp phone.
// Money in euros, German style, like the app.
fmt = function (cents) {
  const v = Math.abs(Math.round(cents)), e = Math.floor(v / 100), c = v % 100;
  return e.toString().replace(/\B(?=(\d{3})+(?!\d))/g, '.') + (c ? ',' + String(c).padStart(2, '0') : '') + ' €';
};
const M = (c) => (c < 0 ? '−' : '') + fmt(c);
const one = (html, style = '') => `<div class="one" style="${style}">${html}</div>`;
// Text the app itself cuts with … (maxLines 1, Ellipsis) whatever the option.
const elp = (html, style = '') => `<div class="one elp" style="text-overflow:ellipsis;${style}">${html}</div>`;
const mark = (html, on) => on ? `<div class="chg">${html}</div>` : html;
const CATN = { groc: ['Groceries', 'Lebensmittel'], eat: ['Eating out', 'Essen gehen'], fuel: ['Fuel', 'Tanken'], shop: ['Shopping', 'Shopping'], hobby: ['Hobbies & fun', 'Hobbys & Freizeit'], family: ['Family & friends', 'Familie & Freunde'], health: ['Health', 'Gesundheit'] };
const cn = id => t(...CATN[id]);

const DD = {
  limit: 140000, spent: 81640, total: 2492955, daysLeft: 14, dayFrac: 18 / 31, fab: 294526,
  accounts: [
    { name: 'Konto 1', icon: 'card', bal: 533215, sub: () => t('2.450 € set aside · 2.882,15 € free', '2.450 € zurückgelegt · 2.882,15 € frei') },
    { name: 'Konto 2', icon: 'piggy', bal: 1055000, sub: () => t('Savings account', 'Sparkonto'), lock: true },
    { name: () => t('Cash', 'Bargeld'), icon: 'cash', bal: 13500, sub: () => t('In your wallet', 'Im Geldbeutel') },
    { name: 'Trade Republic', icon: 'trend', bal: 891240, sub: () => t('412,40 € cash · 8.500 € in stocks · locked', '412,40 € Bargeld · 8.500 € in Aktien · gesperrt'), lock: true }
  ],
  cats: [
    { id: 'groc', spent: 31245, lim: 40000 }, { id: 'eat', spent: 14820, lim: 15000 }, { id: 'fuel', spent: 12130, lim: 16000 },
    { id: 'shop', spent: 9675, lim: 12000 }, { id: 'hobby', spent: 6200, lim: 5000 }, { id: 'family', spent: 4680, lim: 0 }, { id: 'health', spent: 2890, lim: 0 }
  ],
  recent: [
    { day: 'Today', name: 'Lidl', cat: 'groc', amt: -2340 }, { day: 'Today', name: 'Bakery', de: 'Bäckerei', cat: 'eat', amt: -480 },
    { day: 'Yesterday', name: 'Shell', cat: 'fuel', amt: -5210 }, { day: 'Yesterday', name: 'Netflix', ic: 'repeat', col: '#E91E63', amt: -1599 },
    { day: '16 Dec', name: 'Anna paid back', de: 'Anna hat zurückgezahlt', ic: 'user', col: '#38BDF8', amt: 4000 }
  ],
  coming: [
    { d: 2, name: 'Spotify', amt: -1199, tile: '#16A34A' }, { d: 4, name: 'Phone plan', de: 'Handyvertrag', amt: -2500, tile: '#3447D4' },
    { d: 6, name: 'Gift for Dad', de: 'Geschenk für Papa', amt: -8000 }, { d: 10, name: 'Salary', de: 'Lohn', amt: 265000, tile: '#16A34A' },
    { d: 12, name: 'Gym', de: 'Fitnessstudio', amt: -3490, tile: '#FF9800' }
  ],
  recurring: [
    { name: 'Spotify', col: '#16A34A', amt: 1199, days: 2 }, { name: 'Phone plan', de: 'Handyvertrag', col: '#3447D4', amt: 2500, days: 4 },
    { name: 'Salary', de: 'Lohn', col: '#16A34A', amt: 265000, days: 10, income: true }, { name: 'Gym', de: 'Fitnessstudio', col: '#FF9800', amt: 3490, days: 12 },
    { name: 'Rent', de: 'Miete', col: '#7C3AED', amt: 95000, days: 14 }, { name: 'Netflix', col: '#E91E63', amt: 1599, days: 30 }
  ],
  goals: [
    { name: 'Japan trip', de: 'Japanreise', col: 'DB2777', have: 185000, target: 300000, sub: () => t('≈ 230 € a month · + 150 € on payday', '≈ 230 € im Monat · + 150 € am Zahltag'), spent: true },
    { name: 'New laptop', de: 'Neuer Laptop', col: '0284C7', have: 60000, target: 120000, sub: () => t('+ 50 € on payday', '+ 50 € am Zahltag'), spent: true },
    { name: 'Emergency fund', de: 'Notgroschen', col: '16A34A', have: 1055000, target: 1200000, sub: () => t('Konto 2 · + 100 € on payday', 'Konto 2 · + 100 € am Zahltag') },
    { name: 'New bike', de: 'Neues Fahrrad', col: 'EA580C', have: 24000, target: 90000, sub: () => t('≈ 110 € a month', '≈ 110 € im Monat'), spent: true }
  ]
};
const nm = x => typeof x === 'function' ? x() : x;

function screen(content, tab, scroll = 0) {
  return `<div class="screen" style="width:360px;height:800px">${statusBar()}<div class="content"><div class="scroll" style="transform:translateY(${-scroll}px)">${content}</div></div>${bottomNav(tab)}</div>`;
}
const pencilBox = () => `<div class="ibox" style="width:40px;height:40px;background:${P.surface2};margin:4px 0">${icon('pencil', P.muted, 20)}</div>`;
const pencilPlain = () => `<div style="width:24px;height:24px;display:flex;align-items:center;justify-content:center;margin:-4px -4px -4px 0">${icon('pencil', P.muted, 18)}</div>`;

// ---------- Home ----------
// o.tiles: 'today' | 'line' | 'chips'; o.pencil: 'box' | 'plain'; o.acct: 'top' | 'side' | 'none'; o.coming: 'today' | 'tight'; o.mk: which part gets the red mark
function heroCard2(o) {
  const D = DD, left = D.limit - D.spent, frac = left / D.limit, perDay = Math.floor(left / D.daysLeft);
  const title = one(t('Left to spend in December', 'Noch übrig im Dezember'), `color:${P.muted};font-size:14px;font-weight:500;flex:1;min-width:0`);
  const head = `<div class="row" style="gap:8px;${o.pencil === 'plain' ? 'min-height:20px' : ''}">${title}${mark(o.pencil === 'plain' ? pencilPlain() : pencilBox(), o.mk === 'pencil')}</div>`;
  const tile = (v, l) => `<div class="tile grow"><div class="num" style="font-size:16px;font-weight:600">${v}</div>${one(l, `color:${P.muted};font-size:12px`)}</div>`;
  let pace;
  if (o.tiles === 'line') pace = gap(10) + one(`<span class="num" style="color:${P.text};font-weight:600">≈ ${fmt(perDay)}</span> ${t('a day', 'pro Tag')} · <span style="color:${P.text};font-weight:600">${t('14 days', '14 Tage')}</span> ${t('left', 'übrig')}`, `color:${P.muted};font-size:13px`);
  else if (o.tiles === 'chips') pace = gap(12) + `<div class="row" style="gap:8px">${[[`≈ ${fmt(perDay)}`, t('a day', 'pro Tag')], [t('14 days', '14 Tage'), t('left', 'übrig')]].map(([v, l]) => `<div class="grow" style="height:34px;border-radius:12px;background:${P.surface2};display:flex;align-items:center;justify-content:center;padding:0 8px">${one(`<span class="num" style="font-weight:600">${v}</span> <span style="color:${P.muted}">${l}</span>`, 'font-size:13px')}</div>`).join('')}</div>`;
  else pace = gap(16) + `<div class="row" style="gap:10px">${tile(`≈ ${fmt(perDay)}`, t('a day', 'pro Tag'))}${tile(t('14 days', '14 Tage'), t('left in the month', 'übrig im Monat'))}</div>`;
  const free = (o.tiles === 'today' ? gap(10) : gap(6)) + one(`${t('Free after bills still due:', 'Frei nach noch fälligen Rechnungen:')} <span class="num" style="color:${P.text};font-weight:600">${fmt(D.fab)}</span>`, `font-size:12px;color:${P.muted}`);
  return card(`${head}${gap(4)}
    <div class="row" style="align-items:baseline;gap:8px"><div class="num" style="font-size:44px;font-weight:600;line-height:1.15">${fmt(left)}</div><div class="num" style="font-size:15px;color:${P.muted}">${t('of', 'von')} ${fmt(D.limit)}</div></div>${gap(14)}
    <div style="position:relative;height:16px"><div class="pb" style="position:absolute;top:3px;left:0;right:0;height:10px;background:${P.track}"><div style="width:${frac * 100}%;height:10px;background:${P.acc};border-radius:99px"></div></div>
    <div style="position:absolute;left:calc(${(1 - D.dayFrac) * 100}% - 1px);width:2px;height:16px;border-radius:1px;background:${alpha(P.text, .45)}"></div></div>
    ${mark(pace, o.mk === 'tiles')}${free}`, 20);
}
function acctCards(o) {
  return `<div class="hscroll" style="gap:10px">` + DD.accounts.map(a => {
    const n = one(nm(a.name), `color:${P.muted};font-size:13px;font-weight:500`), v = `<div class="num" style="font-size:18px;font-weight:600">${fmt(a.bal)}</div>`;
    let inner;
    if (o.acct === 'side') inner = `<div class="row" style="gap:6px">${chip(a.icon, P.surface2, P.text, 22, 14, 7)}<div class="grow">${n}</div></div>${gap(6)}${v}`;
    else if (o.acct === 'none') inner = n + gap(2) + v;
    else inner = chip(a.icon, P.surface2, P.text, 32, 18, 10) + gap(10) + n + v;
    return `<div class="card" style="width:${o.acct === 'side' ? 160 : 148}px;flex:none;padding:14px">${inner}</div>`;
  }).join('') + `</div>`;
}
function comingTiles(o) {
  const g = o.coming === 'tight' ? 4 : 18;
  return `<div class="row" style="padding:0 4px"><div class="grow" style="font-size:15px;font-weight:600">${t('Coming up', 'Demnächst')}</div>${link(t('See all', 'Alle ansehen'))}</div>${gap(4)}
  <div class="hscroll">` + DD.coming.map(r => {
    const bg = r.tile || P.surface, ink = r.tile ? inkOn(r.tile) : P.text, tone = r.tile ? ink : (r.amt > 0 ? P.pos : P.text);
    const when = LANG === 'de' ? `In ${r.d} Tagen` : `In ${r.d} days`;
    return `<div class="ctile" style="background:${bg};${!r.tile ? `border:1px solid ${P.edge};` : ''}">${one(when, `color:${ink};opacity:.85;font-size:13px;font-weight:600`)}${gap(g)}
      ${elp(LANG === 'de' && r.de ? r.de : r.name, `color:${ink};font-size:15px;font-weight:600`)}<div class="num" style="font-size:18px;font-weight:700;color:${tone}">${(r.amt > 0 ? '+' : '−') + fmt(Math.abs(r.amt))}</div></div>`;
  }).join('') + `</div>`;
}
function recentCard2() {
  let h = '', prev = null;
  const dl = d => LANG === 'de' ? ({ Today: 'Heute', Yesterday: 'Gestern', '16 Dec': '16.12.' })[d] : d;
  DD.recent.forEach((x, i) => {
    if (x.day !== prev) h += `<div style="color:${P.muted};font-size:12px;font-weight:600;padding:${i ? 10 : 12}px 0 2px">${dl(x.day)}</div>`; else h += divider;
    const col = x.cat ? cat(CATS[x.cat][1]) : x.col, ic = x.cat ? CATS[x.cat][2] : x.ic;
    h += `<div class="row txr">${chip(ic, alpha(col, .18), col, 34, 17, 17)}${one(esc(LANG === 'de' && x.de ? x.de : x.name), 'flex:1;min-width:0;font-size:15px;font-weight:500')}<div class="num" style="font-size:15px;font-weight:600;color:${x.amt > 0 ? P.pos : P.text}">${(x.amt > 0 ? '+' : '−') + fmt(Math.abs(x.amt))}</div></div>`;
    prev = x.day;
  });
  return `<div class="card" style="padding:0 16px 4px;margin-top:4px;border:none">${h}</div>`;
}
function homeScreen(o = {}) {
  o = Object.assign({ tiles: 'today', pencil: 'box', acct: 'top', coming: 'today', mk: '', scroll: 0 }, o);
  const c = `<div class="pad">
    <div class="blk row" style="padding:0 4px"><div class="grow"><div style="color:${P.muted};font-size:13px;font-weight:500">${t('Total balance', 'Gesamtstand')}</div><div class="num" style="font-size:30px;font-weight:500;line-height:1.2;margin-top:2px">${fmt(DD.total)}</div></div>
      <div class="ibox" style="background:${P.surface}">${icon('eye', P.muted, 20)}</div></div>
    <div class="blk" id="hero">${heroCard2(o)}</div>
    <div class="blk" id="accts">${mark(acctCards(o), o.mk === 'acct')}</div>
    <div class="blk row" style="min-height:48px;padding:0 4px"><div class="grow" style="font-size:15px;font-weight:600">${t('Recent', 'Zuletzt')}</div>${link(t('See all', 'Alle ansehen'))}</div>
    ${recentCard2()}
    <div class="blk" id="coming">${mark(comingTiles(o), o.mk === 'coming')}</div>
    <div class="blk">${card(`<div class="row" style="gap:12px">${chip('repeat', P.surface2, P.text)}<div class="grow"><div style="font-size:16px;font-weight:500">${t('Recurring', 'Wiederkehrend')}</div><div style="color:${P.muted};font-size:13px"><span class="num" style="color:${P.text};font-weight:600">${fmt(103788)}</span>${t(' a month', ' im Monat')}</div></div>${icon('chevron', P.muted, 16)}</div>`)}</div></div>`;
  return screen(c, 0, o.scroll);
}

// ---------- Budget ----------
// o.rows: 'today' | 'two' | 'tight'; o.gaps: 16 | 10; o.mk
function catRow(c, o) {
  const col = cat(CATS[c.id][1]), over = c.lim > 0 && c.spent > c.lim, near = c.lim > 0 && !over && c.spent * 100 >= c.lim * 85;
  const w = c.lim === 0 ? 0 : over ? 1 : (c.lim - c.spent) / c.lim;
  const note = over ? fmt(c.spent - c.lim) + t(' over', ' drüber') : fmt(c.lim - c.spent) + t(' left', ' übrig');
  const dot = near ? `<div style="width:7px;height:7px;border-radius:50%;background:${P.over};flex:none"></div>` : '';
  const name = one(cn(c.id), 'flex:1;min-width:0;font-size:16px;font-weight:500');
  if (o.rows === 'eqA' || o.rows === 'eqB') {
    const of = `${fmt(c.spent)} ${t('of', 'von')} ${fmt(c.lim)}`;
    const RW = LANG === 'de' ? 112 : 108;
    if (c.lim === 0) return `<div class="row" style="padding:10px 0;gap:12px">${catChip(c.id, 36, 18, 11)}<div class="grow col" style="gap:5px"><div class="row" style="gap:8px">${name}<div class="num" style="font-size:15px;font-weight:600">${fmt(c.spent)}</div></div>${one(t('No limit', 'Kein Limit'), `color:${P.muted};font-size:12px;margin-top:-2px`)}</div></div>`;
    const big = `<div class="num" style="font-size:14px;font-weight:600;color:${over ? P.over : P.text}">${note}</div>`;
    if (o.rows === 'eqA') return `<div class="row" style="padding:10px 0;gap:12px">${catChip(c.id, 36, 18, 11)}<div class="grow col" style="gap:6px"><div class="row" style="gap:8px">${name}${dot}${big}</div>
      <div class="row" style="gap:10px"><div class="grow">${progress(w, over ? P.over : col, P.track, 6)}</div>${one(of, `width:${RW}px;flex:none;text-align:right;font-size:12px;color:${P.muted}`)}</div></div></div>`;
    return `<div class="row" style="padding:10px 0;gap:12px">${catChip(c.id, 36, 18, 11)}<div class="grow col" style="gap:7px"><div class="row" style="gap:8px">${name}${dot}</div>${progress(w, over ? P.over : col, P.track, 6)}</div>
      <div class="col" style="width:${RW - 12}px;flex:none;align-items:flex-end;gap:2px">${big}${one(of, 'font-size:11.5px;color:' + P.muted + ';text-align:right;width:100%')}</div></div>`;
  }
  if (o.rows === 'twoA' || o.rows === 'twoB') {
    const of = `${fmt(c.spent)} ${t('of', 'von')} ${fmt(c.lim)}`;
    if (c.lim === 0) return `<div class="row" style="padding:10px 0;gap:12px">${catChip(c.id, 36, 18, 11)}<div class="grow col" style="gap:5px"><div class="row" style="gap:8px">${name}<div class="num" style="font-size:15px;font-weight:600">${fmt(c.spent)}</div></div>${one(t('No limit', 'Kein Limit'), `color:${P.muted};font-size:12px;margin-top:-2px`)}</div></div>`;
    const big = `<div class="num" style="font-size:14px;font-weight:600;color:${over ? P.over : P.text}">${note}</div>`;
    const small = `<div class="num" style="font-size:12px;color:${P.muted}">${of}</div>`;
    const top = o.rows === 'twoA' ? big : small, low = o.rows === 'twoA' ? small : big;
    return `<div class="row" style="padding:10px 0;gap:12px">${catChip(c.id, 36, 18, 11)}<div class="grow col" style="gap:6px"><div class="row" style="gap:8px">${name}${dot}${top}</div>
      <div class="row" style="gap:10px"><div class="grow">${progress(w, over ? P.over : col, P.track, 6)}</div>${low}</div></div></div>`;
  }
  if (o.rows === 'two') {
    const right = c.lim > 0 ? `<div class="num" style="font-size:14px;font-weight:600;color:${over ? P.over : P.text}">${note}</div>` : `<div class="num" style="font-size:15px;font-weight:600">${fmt(c.spent)}</div>`;
    return `<div class="row" style="padding:10px 0;gap:12px">${catChip(c.id, 36, 18, 11)}<div class="grow col" style="gap:7px"><div class="row" style="gap:8px">${name}${dot}${right}</div>
      ${c.lim > 0 ? progress(w, over ? P.over : col, P.track, 6) : one(t('No limit', 'Kein Limit'), `color:${P.muted};font-size:12px;margin-top:-4px`)}</div></div>`;
  }
  const tight = o.rows === 'tight';
  return `<div class="row" style="padding:${tight ? 8 : 12}px 0;gap:12px">${tight ? catChip(c.id, 36, 18, 11) : catChip(c.id)}<div class="grow col" style="gap:${tight ? 5 : 8}px"><div class="row" style="gap:8px">${name}${dot}${c.lim === 0 ? `<div class="num" style="font-size:15px;font-weight:600">${fmt(c.spent)}</div>` : ''}</div>
    ${c.lim > 0 ? `${progress(w, over ? P.over : col, P.track, tight ? 6 : 8)}${one(`<span class="num" style="color:${over ? P.over : P.text};font-weight:600">${note}</span> · ${fmt(c.spent)} ${t('of', 'von')} ${fmt(c.lim)}`, `color:${P.muted};font-size:13px`)}` : one(t('No limit', 'Kein Limit'), `color:${P.muted};font-size:13px`)}</div></div>`;
}
function budgetScreen(o = {}) {
  o = Object.assign({ rows: 'today', gaps: 16, pencil: 'box', mk: '', scroll: 0 }, o);
  const D = DD, left = D.limit - D.spent, g = o.gaps;
  const sect = (tt, tr2, first) => `<div class="row${o.mk === 'gaps' || (first && o.mk === 'catlabel') ? ' chg' : ''}" style="padding:${g === 16 ? 8 : 0}px 4px 0;font-size:15px;font-weight:600;margin-bottom:${g === 16 ? -12 : -10}px"><div class="grow" data-label="1">${tt}</div><div class="tbs" style="margin:-8px 0;color:${P.acc}">${tr2}</div></div>`;
  const c = `<div class="pad col" id="page" style="gap:${g}px;padding-top:16px">
    <div class="row" style="padding-left:4px"><div class="grow h1">Budget</div><div class="row" style="background:${P.surface};border-radius:99px"><div class="b48">${icon('back', P.text, 16)}</div><div style="width:112px;text-align:center;font-size:13px;font-weight:600">${t('December', 'Dezember')}</div><div class="b48" style="opacity:.3">${icon('chevron', P.text, 16)}</div></div></div>
    ${segmented([t('List', 'Liste'), t('Chart', 'Diagramm'), t('Calendar', 'Kalender')], 0)}
    <div class="card" style="padding:18px"><div class="row">${one(t('Left this month', 'Diesen Monat übrig'), `flex:1;min-width:0;color:${P.muted};font-size:14px;font-weight:500`)}${pencilBox()}</div>
      <div class="num" style="font-size:40px;font-weight:600;line-height:1.2">${fmt(left)}</div>${gap(14)}${progress(left / D.limit, P.acc, P.track, 12)}${gap(10)}
      <div class="row" style="font-size:14px"><span style="color:${P.muted}">${t('Spent', 'Ausgegeben')}&nbsp;</span><span class="num grow" style="font-weight:600">${fmt(D.spent)}</span><span style="color:${P.muted}">Limit&nbsp;</span><span class="num" style="font-weight:600">${fmt(D.limit)}</span></div></div>
    <div id="catlabel">${sect(o.catTitle || t('Spending by category', 'Ausgaben nach Kategorie'), o.editL || t('Edit limits', 'Limits bearbeiten'), true)}</div>
    ${mark(`<div id="cats" class="card" style="padding:4px 16px">${D.cats.map(c => catRow(c, o)).join(divider)}</div>`, o.mk === 'rows')}
    ${sect(t('Money in', 'Einnahmen'), t('All', 'Alle'))}
    <div class="card" style="padding:12px 16px"><div class="row" style="font-size:13px"><span style="color:${P.muted}">${t('Received', 'Erhalten')}&nbsp;</span><span class="num grow" style="color:${P.pos};font-weight:600">+326 €</span><span style="color:${P.muted}">${t('Expected', 'Erwartet')}&nbsp;</span><span class="num" style="font-weight:600">+2.650 €</span></div></div></div>`;
  return screen(c, 1, o.scroll);
}

// ---------- Money: accounts ----------
// o.note: 'today' | 'none' | 'info'
function moneyScreen(o = {}) {
  o = Object.assign({ note: 'today', mk: '', scroll: 0 }, o);
  const D = DD;
  const st = (l, v, c) => `<div class="tile grow">${one(l, `color:${P.muted};font-size:12px`)}<div class="num" style="font-size:16px;font-weight:600;color:${c}">${v}</div></div>`;
  const rows = D.accounts.map(a => `<div class="row" style="padding:12px 0;gap:12px">${chip(a.icon, P.surface2, P.text)}<div class="grow"><div class="row" style="gap:8px">${one(nm(a.name), 'flex:1;min-width:0;font-size:16px;font-weight:500')}${a.lock ? icon('lock', P.muted, 13) : ''}
    <div class="num" style="font-size:16px;font-weight:600">${fmt(a.bal)}</div></div><div style="color:${P.muted};font-size:13px;line-height:17px">${nm(a.sub)}</div></div></div>`).join(divider);
  const info = `<div style="width:24px;height:24px;border-radius:50%;border:1.5px solid ${P.muted};color:${P.muted};font-size:13px;font-weight:700;display:flex;align-items:center;justify-content:center;margin-left:6px">i</div>`;
  const head = `<div class="row">${one(t('Net worth today', 'Vermögen heute'), `color:${P.muted};font-size:14px;font-weight:500`)}${o.note === 'info' ? mark(info, o.mk === 'note') : ''}<div class="grow"></div><div style="margin:6px 0">${pill(t('Trip', 'Reise'), false, 'plane')}</div></div>`;
  const sentence = `<div style="color:${P.muted};font-size:13px">${t('Accounts, cash and stocks. Money owed to you counts when it arrives.', 'Konten, Bargeld und Aktien. „Schuldet dir“ zählt, sobald es da ist.')}</div>`;
  const c = `<div class="pad col" style="gap:16px;padding-top:16px"><div class="h1" style="padding-left:4px">${t('Money', 'Geld')}</div>${segmented([t('Accounts', 'Konten'), t('Goals', 'Ziele'), t('Coming up', 'Demnächst')], 0)}
    <div class="card" id="nw" style="padding:18px">${head}
      <div class="num" style="font-size:40px;font-weight:600;line-height:1.2">${fmt(D.total)}</div>${o.note === 'today' ? mark(sentence, o.mk === 'note') : ''}${o.note === 'none' && o.mk === 'note' ? `<div class="chg" style="height:4px"></div>` : ''}${gap(14)}
      <div class="row" style="gap:8px">${st(t('Savings', 'Ersparnisse'), '13.000 €', P.pos)}${st(t('Stocks', 'Aktien'), '8.912,40 €', P.text)}</div>${gap(8)}
      <div class="row tile" style="padding:12px;gap:8px"><div style="flex:1;min-width:0;color:${P.muted};font-size:13px">${t('After planned & owed', 'Nach Geplantem & Offenem')}</div><div class="num" style="font-size:16px;font-weight:600;color:${P.acc}">${fmt(D.total + 4000)}</div></div></div>
    <div class="sect"><div class="grow">${t('Accounts', 'Konten')}</div>${link(t('Manage', 'Verwalten'))}</div>
    <div class="card" style="padding:4px 16px">${rows}${divider}<div style="padding:14px 0;color:${P.acc};font-size:15px;font-weight:600">${t('+ Cash in another currency', '+ Bargeld in anderer Währung')}</div></div></div>`;
  return screen(c, 2, o.scroll);
}

// ---------- Money: goals ----------
// o.btn: 'today' | 'icons' | 'side'
function goalRing(frac, col, s) {
  const w = s > 50 ? 6 : 5, r = (s - w) / 2, c = 2 * Math.PI * r;
  return `<div style="position:relative;width:${s}px;height:${s}px;flex:none"><svg width="${s}" height="${s}"><circle cx="${s / 2}" cy="${s / 2}" r="${r}" fill="none" stroke="${P.surface2}" stroke-width="${w}"/>
    <circle cx="${s / 2}" cy="${s / 2}" r="${r}" fill="none" stroke="${col}" stroke-width="${w}" stroke-linecap="round" stroke-dasharray="${c * frac} ${c}" transform="rotate(-90 ${s / 2} ${s / 2})"/></svg>
    <div class="num" style="position:absolute;inset:0;display:flex;align-items:center;justify-content:center;font-size:${s > 50 ? 12 : 11}px;font-weight:600">${Math.round(frac * 100)}%</div></div>`;
}
function goalsScreen(o = {}) {
  o = Object.assign({ btn: 'today', mk: '', scroll: 0 }, o);
  const sb = (tx, filled) => `<div style="border-radius:10px;background:${filled ? P.acc : P.surface2};color:${filled ? P.accInk : P.text};font-size:12.5px;font-weight:600;min-height:32px;padding:6px 11px;display:flex;align-items:center;justify-content:center;margin:8px 0;white-space:nowrap">${tx}</div>`;
  const ib = (ic, filled, label) => `<div style="width:48px;height:48px;display:flex;align-items:center;justify-content:center;margin:-6px -4px"><div title="${label}" style="width:36px;height:36px;border-radius:12px;background:${filled ? P.acc : P.surface2};display:flex;align-items:center;justify-content:center">${icon(ic, filled ? P.accInk : P.text, 18)}</div></div>`;
  const rows = DD.goals.map(g => {
    const name = one(LANG === 'de' ? g.de : g.name, 'font-size:16px;font-weight:500');
    const amt = one(`${fmt(g.have)} ${t('of', 'von')} ${fmt(g.target)}`, 'font-size:14px;font-weight:500', true);
    const sub = `<div style="color:${P.muted};font-size:12px">${nm(g.sub)}</div>`;
    const setL = t('+ Set aside', '+ Zurücklegen'), spL = t('Spent', 'Ausgegeben');
    if (o.btn === 'icons') return `<div class="row" style="padding:10px 0;gap:12px">${goalRing(g.have / g.target, cat(g.col), 48)}<div class="grow col" style="gap:2px">${name}${amt}${sub}</div>
      ${mark(`<div class="row" style="gap:6px">${g.spent ? ib('bag', false, spL) : ''}${ib('plus', true, setL)}</div>`, o.mk === 'btn' && g === DD.goals[0])}</div>`;
    const pig = (label, tile) => tile
      ? `<div style="width:72px;flex:none;align-self:stretch;margin:2px 0;border-radius:12px;background:${P.acc};color:${P.accInk};display:flex;flex-direction:column;align-items:center;justify-content:center;gap:2px;padding:6px 4px">${icon('piggy', P.accInk, 20)}<div style="font-size:11px;font-weight:600;text-align:center;line-height:1.15">${label}</div></div>`
      : `<div style="border-radius:10px;background:${P.acc};color:${P.accInk};font-size:12.5px;font-weight:600;min-height:30px;padding:4px 9px 4px 7px;display:flex;align-items:center;gap:4px;margin:-6px 0;white-space:nowrap">${icon('piggy', P.accInk, 15)}${label}</div>`;
    if (o.btn === 'pig' || o.btn === 'words') return `<div class="row" style="padding:10px 0;gap:10px">${goalRing(g.have / g.target, cat(g.col), 44)}<div class="grow col" style="gap:2px">
      <div class="row" style="gap:8px"><div class="grow">${name}</div>${mark(o.btn === 'pig' ? pig(t('Set aside', 'Zurücklegen')) : pig(t('Set money aside', 'Geld zurücklegen')), o.mk === 'btn' && g === DD.goals[0])}</div>${amt}${sub}</div></div>`;
    const spentL = t('Spent', 'Ausgegeben');
    const pill2 = (ic, label, filled) => `<div style="border-radius:10px;background:${filled ? P.acc : 'transparent'};border:1.5px solid ${filled ? P.acc : P.line};color:${filled ? P.accInk : P.text};font-size:12.5px;font-weight:600;height:30px;padding:0 9px 0 7px;display:flex;align-items:center;justify-content:center;gap:4px;white-space:nowrap">${icon(ic, filled ? P.accInk : P.text, 15)}${label}</div>`;
    if (o.btn === 'sp1') { // Set aside beside name, Spent as outlined pill beside the amount
      return `<div class="row" style="padding:10px 0;gap:10px">${goalRing(g.have / g.target, cat(g.col), 44)}<div class="grow col" style="gap:4px">
        <div class="row" style="gap:8px"><div class="grow">${name}</div>${mark(pill2('piggy', t('Set aside', 'Zurücklegen'), true), o.mk === 'btn' && g === DD.goals[0])}</div>
        <div class="row" style="gap:8px"><div class="grow">${g.spent ? amt.replace('font-size:14px', 'font-size:13px') : amt}</div>${g.spent ? mark(pill2('', spentL, false).replace(/<svg[\s\S]*?<\/svg>/, ''), o.mk === 'btn' && g === DD.goals[0]) : ''}</div>${sub}</div></div>`;
    }
    if (o.btn === 'sp2') { // both pills stacked on the right, equal width
      const W = LANG === 'de' ? 96 : 84;
      const p3 = (l, f) => pill2('', l, f).replace(/<svg[\s\S]*?<\/svg>/, '').replace('padding:0 9px 0 7px', 'padding:0 6px');
      return `<div class="row" style="padding:10px 0;gap:10px">${goalRing(g.have / g.target, cat(g.col), 40)}<div class="grow col" style="gap:2px">${name}${amt.replace('font-size:14px', 'font-size:13px')}${sub}</div>
        ${mark(`<div class="col" style="gap:6px;width:${W}px;flex:none">${p3(t('Set aside', 'Zurücklegen'), true)}${g.spent ? p3(spentL, false) : ''}</div>`, o.mk === 'btn' && g === DD.goals[0])}</div>`;
    }
    if (o.btn === 'sp3') { // one "Money" button that opens a small menu
      const menu = g === DD.goals[0] && o.menu ? `<div style="position:absolute;right:0;top:30px;z-index:3;background:${P.surface2};border:1px solid ${P.line};border-radius:14px;padding:6px;width:170px;box-shadow:0 10px 30px rgba(0,0,0,.5)">
        ${[['piggy', t('Set aside', 'Zurücklegen'), t('Put money into this goal', 'Geld in dieses Ziel legen')], ['bag', spentL, t('You bought it', 'Du hast es gekauft')], ['back', t('Release', 'Freigeben'), t('Money back to free', 'Geld wieder frei')]].map(([ic, l, d]) => `<div class="row" style="gap:10px;padding:8px">${icon(ic, P.text, 18)}<div><div style="font-size:14px;font-weight:600">${l}</div><div style="font-size:11px;color:${P.muted}">${d}</div></div></div>`).join('')}</div>` : '';
      return `<div class="row" style="padding:10px 0;gap:10px">${goalRing(g.have / g.target, cat(g.col), 44)}<div class="grow col" style="gap:2px">
        <div class="row" style="gap:8px;position:relative"><div class="grow">${name}</div>${mark(`<div style="border-radius:10px;background:${P.acc};color:${P.accInk};font-size:12.5px;font-weight:600;height:30px;padding:0 8px 0 9px;display:flex;align-items:center;gap:3px;white-space:nowrap;margin:-6px 0">${t('Money', 'Geld')}${icon('chevron', P.accInk, 14, 'transform:rotate(90deg)')}</div>`, o.mk === 'btn' && g === DD.goals[0])}${menu}</div>${amt}${sub}</div></div>`;
    }
    if (o.btn === 'tile') return `<div class="row" style="padding:10px 0;gap:12px">${goalRing(g.have / g.target, cat(g.col), 48)}<div class="grow col" style="gap:2px">${name}${amt}${sub}</div>${mark(pig(t('Set aside', 'Zurücklegen'), true), o.mk === 'btn' && g === DD.goals[0])}</div>`;
    if (o.btn === 'side') return `<div class="row" style="padding:10px 0;gap:12px">${goalRing(g.have / g.target, cat(g.col), 48)}<div class="grow col" style="gap:2px">
      <div class="row" style="gap:8px"><div class="grow">${name}</div>${mark(sb(setL, true).replace('margin:8px 0', 'margin:-6px 0;min-height:30px;padding:4px 10px'), o.mk === 'btn' && g === DD.goals[0])}</div>${amt}${sub}</div></div>`;
    return `<div class="row" style="padding:10px 0;gap:12px">${goalRing(g.have / g.target, cat(g.col), 56)}<div class="grow col" style="gap:2px">${name}${amt}${sub}
      <div class="row" style="gap:6px;margin-top:5px">${sb(setL, true)}${g.spent ? sb(spL, false) : ''}</div></div></div>`;
  }).join(divider);
  const c = `<div class="pad col" style="gap:16px;padding-top:16px"><div class="h1" style="padding-left:4px">${t('Money', 'Geld')}</div>${segmented([t('Accounts', 'Konten'), t('Goals', 'Ziele'), t('Coming up', 'Demnächst')], 1)}
    <div class="sect"><div class="grow">${t('Goals', 'Ziele')}</div>${link(t('+ New goal', '+ Neues Ziel'))}</div>
    ${mark(`<div class="card" id="goals" style="padding:4px 16px">${rows}</div>`, o.mk === 'rows')}
    <div class="sect"><div class="grow">${t('Done goals (2)', 'Erledigte Ziele (2)')}</div>${link(t('Show', 'Anzeigen'))}</div></div>`;
  return screen(c, 2, o.scroll);
}

// ---------- Recurring ----------
// o.top: 'today' | 'side' | 'nosentence'; o.gaps: 14 | 8
function recurringScreen(o = {}) {
  o = Object.assign({ top: 'today', gaps: 14, mk: '', scroll: 0 }, o);
  const tot = DD.recurring.filter(r => !r.income).reduce((a, r) => a + r.amt, 0);
  const inc = one(`${t('Money in: +', 'Einnahmen: +')}${fmt(265000)}${t(' a month', ' im Monat')}`, `font-size:14px;font-weight:600;color:${P.pos}`);
  const sentence = `<div style="color:${P.muted};font-size:13px;line-height:18px">${t('Booked on their day by themselves. Not part of your spending limit.', 'Werden an ihrem Tag von selbst gebucht. Nicht Teil deines Ausgabenlimits.')}</div>`;
  let top;
  if (o.top === 'side') top = card(mark(`<div class="row" style="gap:10px">${one(t('Per month', 'Pro Monat'), `flex:1;min-width:0;color:${P.muted};font-size:14px;font-weight:500`)}<div style="width:150px">${segmented([t('Month', 'Monat'), t('Year', 'Jahr')], 0, 36, 12)}</div></div>`, o.mk === 'top') +
    `<div class="num" style="font-size:32px;font-weight:600;line-height:1.2">${fmt(tot)}</div>${gap(4)}${inc}`);
  else top = card(segmented([t('Month', 'Monat'), t('Year', 'Jahr')], 0) + gap(12) + `<div style="color:${P.muted};font-size:14px;font-weight:500">${t('Per month', 'Pro Monat')}</div><div class="num" style="font-size:32px;font-weight:600;line-height:1.2">${fmt(tot)}</div>${gap(6)}
      ${inc}${o.top === 'today' ? gap(4) + mark(sentence, o.mk === 'top') : ''}`);
  const cards = DD.recurring.map(r => `<div class="row" style="border-radius:20px;background:${mix(P.surface, r.col, .2)};padding:14px;gap:12px">
    <div class="chip" style="width:42px;height:42px;border-radius:13px;background:${r.col};color:${inkOn(r.col)};font-size:17px;font-weight:700">${r.name[0]}</div>
    <div class="grow">${one(LANG === 'de' && r.de ? r.de : r.name, 'font-size:16px;font-weight:600')}${elp((r.income ? t('Money in · ', 'Einnahme · ') : '') + t('Monthly', 'Monatlich') + ' · Konto 1', `color:${P.muted};font-size:13px`)}</div>
    <div class="col" style="align-items:flex-end;gap:4px"><div class="num" style="font-size:17px;font-weight:600;color:${r.income ? P.pos : P.text}">${r.income ? '+' : '−'}${fmt(r.amt)}</div>
    <div style="background:rgba(241,242,244,.08);border-radius:99px;padding:2px 8px;font-size:12px;font-weight:600;white-space:nowrap">${LANG === 'de' ? `in ${r.days} Tagen` : `in ${r.days} days`}</div></div></div>`);
  const list = o.gaps === 14 ? cards.join(gap(14)) : cards.join(gap(o.gaps));
  const c = `<div class="pad col" style="gap:14px;padding-top:8px"><div class="row" style="gap:8px"><div class="ibox" style="background:${P.surface}">${icon('back', P.text, 20)}</div><div class="grow h1" style="font-size:22px">${t('Recurring', 'Wiederkehrend')}</div></div>
    <div id="rectop">${top}</div>
    <div class="row" style="gap:6px"><div style="color:${P.muted};font-size:13px;padding:0 4px">${t('Sort', 'Sortieren')}</div>${pill(t('Next payment', 'Nächste Zahlung'), true)}${pill(t('Price', 'Preis'), false)}</div>
    ${mark(`<div class="col">${list}</div>`, o.mk === 'gaps')}</div>`;
  return screen(c, -1, o.scroll);
}

function inLang(l, f) { const k = LANG; LANG = l; try { return f(); } finally { LANG = k; } }
