// Small building blocks for the round 4 audit decision page. Built on lib.js + screens.js (rebuilt from the Compose code), dark, 360 dp phone.
const T = (en, de) => t(en, de === undefined ? en : de);
const Mm = c => (c < 0 ? '−' : '') + fmt(Math.abs(c));
const Mp = c => (c < 0 ? '−' : '+') + fmt(Math.abs(c));
const ANNA = 'Anna';

function S(body, tab = 0, overlay = '') {
  return `<div class="screen" style="width:360px;height:800px">${statusBar()}<div class="content"><div class="pad" style="padding-top:4px">${body}</div></div>${bottomNav(tab)}${overlay}</div>`;
}
function topbar(title, back = true, trailing = '') {
  return `<div class="row" style="gap:6px;min-height:52px">${back ? `<div class="b48" style="margin-left:-12px">${icon('back', P.text, 22)}</div>` : ''}${one(title, 'font-size:20px;font-weight:600;flex:1;min-width:0')}${trailing}</div>`;
}
const big = (title) => `<div style="font-size:26px;font-weight:600;padding:8px 0 4px">${title}</div>`;
const crd = (inner, pad = 16, st = '') => `<div style="margin-top:12px">${card(inner, pad, st)}</div>`;
const mut = (h, st = '') => `<div style="color:${P.muted};font-size:12px;line-height:1.35;${st}">${h}</div>`;
const txt = (h, st = '') => `<div style="font-size:14px;line-height:1.4;${st}">${h}</div>`;
const amt = (c, st = '') => `<span class="num" style="font-weight:600;${st}">${c}</span>`;
function lrow(left, right = '', sub = '', ic = '', st = '') {
  return `<div class="row" style="gap:12px;min-height:52px;padding:6px 0;${st}">${ic}<div class="grow">${one(left, 'font-size:15px;font-weight:500')}${sub ? one(sub, `color:${P.muted};font-size:12px`) : ''}</div>${right}</div>`;
}
const rows = arr => arr.join(divider);
function btnRow(labels, primary = -1, st = '') {
  return `<div class="row" style="gap:8px;${st}">${labels.map((l, i) => softBtn(l, i === primary ? P.acc : P.surface2, i === primary ? P.accInk : P.text)).join('')}</div>`;
}
function sw(on) { return `<div style="width:44px;height:26px;border-radius:99px;background:${on ? P.acc : P.surface2};border:1px solid ${on ? P.acc : P.line};position:relative;flex:none"><div style="position:absolute;top:3px;${on ? 'right:3px' : 'left:3px'};width:18px;height:18px;border-radius:50%;background:${on ? P.accInk : P.muted}"></div></div>`; }
function tick(on, dis) { return `<div style="width:22px;height:22px;border-radius:6px;flex:none;border:2px solid ${dis ? P.line : on ? P.acc : P.muted};background:${on ? P.acc : 'none'};display:flex;align-items:center;justify-content:center">${on ? icon('check', P.accInk, 14) : dis ? icon('lock', P.muted, 12) : ''}</div>`; }
function radio(on) { return `<div style="width:20px;height:20px;border-radius:50%;flex:none;border:2px solid ${on ? P.acc : P.muted};display:flex;align-items:center;justify-content:center">${on ? `<i style="width:10px;height:10px;border-radius:50%;background:${P.acc};display:block"></i>` : ''}</div>`; }
function tag(text, col = P.acc) { return `<span style="display:inline-block;font-size:11px;font-weight:600;color:${col};background:${alpha(col, .16)};border-radius:99px;padding:1px 7px;margin-left:4px">${text}</span>`; }
function chipBtn(text, on, st = '') { return `<div class="pill${on ? ' on' : ''}" style="justify-content:center;${st}"><span class="one">${text}</span></div>`; }
function dialog(title, body, buttons, primary = buttons.length - 1, mk) {
  const box = `<div style="font-size:18px;font-weight:600;line-height:1.3">${title}</div>${gap(10)}${mark(txt(body, `color:${P.muted}`), mk)}${gap(18)}${btnRow(buttons, primary)}`;
  return `<div class="scrim"></div><div style="position:absolute;left:24px;right:24px;top:250px;background:${P.surface};border-radius:24px;padding:22px 20px 18px;border:1px solid ${P.edge}">${box}</div>`;
}
function toast(text) { return `<div style="position:absolute;left:24px;right:24px;bottom:104px;background:#2E3138;color:${P.text};border-radius:12px;padding:12px 14px;font-size:13px;line-height:1.35">${text}</div>`; }
function bottomSheet(title, body, top = 330) {
  return `<div class="scrim"></div><div class="sheet" style="top:${top}px"><div class="grab"></div>${sheetHeader(title)}${body}</div>`;
}
function acct(name, bal, sub = '', ic = 'bank', st = '') {
  return lrow(name, amt(typeof bal === 'string' ? bal : fmt(bal), 'font-size:15px'), sub, chip(ic, P.surface2, P.text, 36, 18, 10), st);
}
function hero(left, of, title, extra = '', over = false) {
  return card(`${one(title || T('Left to spend in December', 'Noch übrig im Dezember'), `color:${P.muted};font-size:14px;font-weight:500`)}${gap(4)}
   <div class="row" style="align-items:baseline;gap:8px"><div class="num" style="font-size:40px;font-weight:600;line-height:1.15;color:${over ? P.over : P.text}">${left}</div>${of ? `<div class="num" style="font-size:14px;color:${P.muted}">${T('of', 'von')} ${of}</div>` : ''}</div>${gap(12)}${progress(over ? 0 : .55, P.acc, P.track, 10)}${extra}`, 20);
}
function goalRow(name, have, target, col = 'DB2777', sub = '') {
  const c = cat(col);
  return `<div class="row" style="gap:12px;min-height:60px">${chip('target', alpha(c, .18), c, 40, 20, 20)}<div class="grow">${one(name, 'font-size:15px;font-weight:500')}${gap(5)}${progress(have / target, c, P.track, 6)}${sub ? gap(3) + mut(sub) : ''}</div><div class="num" style="font-weight:600;font-size:14px">${fmt(have)}</div></div>`;
}
function catLine(id, spent, extra = '') {
  return `<div class="row" style="gap:12px;min-height:50px">${catChip(id, 36, 18, 18)}<div class="grow">${one(cn(id), 'font-size:15px;font-weight:500')}${extra}</div><div class="num" style="font-weight:600">${spent}</div></div>`;
}
function homeCash(text, sub, st = '') {
  return crd(`<div class="row" style="gap:12px">${chip('cash', alpha('#4ADE80', .16), '#4ADE80', 40, 20, 12)}<div class="grow">${txt(text, 'font-weight:600')}${sub ? mut(sub) : ''}</div></div>`, 14, st);
}
function settingsRow(title, sub, ic) {
  return lrow(title, icon('chevron', P.muted, 18), sub, chip(ic, P.surface2, P.text, 36, 18, 10));
}
// A tiny widget frame drawn on a wallpaper (for widget items)
function wallpaper(inner) {
  return `<div class="screen" style="width:360px;height:800px;background:linear-gradient(160deg,#1d2a44,#3a2340 60%,#121418)">${statusBar()}<div style="padding:40px 16px">${inner}</div></div>`;
}
function wbox(inner, w, h, st = '') { return `<div style="width:${w}px;height:${h}px;border-radius:22px;background:rgba(23,25,29,.92);padding:12px;${st}">${inner}</div>`; }
// Plain list card used by "fix" items: rows with a status dot
function fixList(rows, ticked) {
  return rows.map(([txtv, kind], i) => {
    const on = ticked === 'all' || (ticked === 'broken' && kind === 'b');
    const dot = on ? `<div style="width:18px;height:18px;border-radius:50%;background:${P.pos};display:flex;align-items:center;justify-content:center;flex:none">${icon('check', '#0E0F12', 14)}</div>` : `<div style="width:18px;height:18px;border-radius:50%;border:2px solid ${kind === 'b' ? P.over : P.muted};flex:none"></div>`;
    const lab = kind === 'b' ? T('Really broken', 'Wirklich kaputt') : T('Preventive', 'Vorbeugend');
    return `<div class="row" style="gap:8px;padding:3px 0;align-items:flex-start">${dot}<div class="grow" style="font-size:11.5px;line-height:1.28">${txtv} <span style="font-size:10px;color:${kind === 'b' ? P.over : P.muted};font-weight:600;white-space:nowrap">· ${lab}</span></div></div>`;
  }).join('');
}
