{
const KEY = 'sw-audit4-14dec';
let st = { picks: {}, notes: {} };
try { st = Object.assign(st, JSON.parse(localStorage.getItem(KEY) || '{}')); } catch (e) {}
const save = () => { try { localStorage.setItem(KEY, JSON.stringify(st)); } catch (e) {} };
const $ = s => document.querySelector(s);
let lastPane = null;
window.CUT = [];

function scaled(html, s, w = 360, h = 800) {
  return `<div class="zz" style="transform:scale(${s});width:${w}px;height:${h}px">${html}</div>`;
}
function marks(root, isToday) {
  root.querySelectorAll('.zz').forEach(z => {
    const scr = z.querySelector('.screen'); if (!scr) return;
    const s = z.getBoundingClientRect().width / 360, sr = scr.getBoundingClientRect();
    if (isToday(z)) return;
    z.querySelectorAll('.chg').forEach(el => {
      const r = el.getBoundingClientRect(); if (!r.height && !r.width) return;
      const m = document.createElement('div'); m.className = 'mk';
      const pad = 5, top = (r.top - sr.top) / s - pad, left = Math.max(2, (r.left - sr.left) / s - pad);
      const w = Math.min(356 - left, r.width / s + 2 * pad), hh = Math.max(14, r.height / s + 2 * pad);
      if (top > 800 || top + hh < 36) return;
      Object.assign(m.style, { top: top + 'px', left: left + 'px', width: w + 'px', height: hh + 'px', borderWidth: (3 / s) + 'px' });
      scr.appendChild(m);
    });
  });
}
function heightOf(html, id) {
  const tmp = document.createElement('div'); tmp.style.cssText = 'position:absolute;left:-9999px;top:0;width:360px';
  tmp.innerHTML = html; document.body.appendChild(tmp);
  const el = tmp.querySelector('#' + id); const h = el ? el.getBoundingClientRect().height : 0;
  if (id === 'page') { const sc = tmp.querySelector('.pad'); const hp = sc ? sc.getBoundingClientRect().height : 0; tmp.remove(); return hp; }
  tmp.remove(); return h;
}
function checkCut(root, label) {
  root.querySelectorAll('.one:not(.elp)').forEach(el => { if (el.scrollWidth > el.clientWidth + 1) window.CUT.push(label + ': ' + el.textContent.trim()); });
}

function render() {
  window.CUT = [];
  const main = $('#items');
  main.innerHTML = ITEMS.map(it => {
    const htmls = it.opts.map(o => o.f());
    const base = heightOf(htmls[0], it.m);
    it._saved = htmls.map(h => Math.round(base - heightOf(h, it.m)));
    it._h = htmls;
    const frames = it.opts.map((o, i) => `<div class="fr" data-i="${i}"><div class="fl">${o.k === 'Today' ? 'Today (Current app)' : o.k}${o.k === it.rec ? '<span class="rec">Recommended</span>' : ''}${i && it._saved[i] > 0 ? `<span class="sv">−${it._saved[i]} dp</span>` : ''}</div>
      <div class="ph">${scaled(htmls[i], 240 / 360)}</div><div class="cap">${o.cap()}</div></div>`).join('');
    const btns = (p) => it.opts.map((o, i) => `<button data-p="${p}" data-i="${i}">${o.k}</button>`).join('');
    const pane = p => `<div class="pane" data-p="${p}"><div class="ch">${btns(p)}<span class="ar"></span><button data-mv="-1" aria-label="Previous">‹</button><button data-mv="1" aria-label="Next">›</button></div><div class="car"></div></div>`;
    const pk = it.opts.map(o => `<button data-k="${o.k}">${o.k === 'Today' ? 'Today' : o.k + (o.k === it.rec ? ' (recommended)' : '')}</button>`).join('');
    return `<section class="it" id="item-${it.n}" data-n="${it.n}"><h2>${it.n}. ${it.title()}</h2><div class="ctx">${it.ctx()}</div>
      <div class="strip">${frames}</div><div class="cmp">${pane(0)}${pane(1)}</div>
      <div class="pick"><span>Choose your option</span>${pk}</div>
      <textarea placeholder="Your own idea or a change to an option (a note wins over the buttons)">${esc(st.notes[it.n] || '')}</textarea><div class="nw"></div></section>`;
  }).join('');
  ITEMS.forEach(it => {
    const sec = $('#item-' + it.n);
    marks(sec.querySelector('.strip'), z => z.closest('.fr').dataset.i === '0');
    sec.querySelectorAll('.ph').forEach((ph, i) => checkCut(ph, `${it.n}${it.opts[i].k} (${LANG})`));
    sec.querySelectorAll('.pane').forEach(p => fillPane(it, p, p.dataset.p === '0' ? 0 : Math.max(1, it.opts.findIndex(o => o.k === it.rec))));
    sec.querySelectorAll('.fr').forEach(f => f.onclick = () => go(sec.querySelector('.pane[data-p="1"]'), +f.dataset.i, true));
    sec.querySelectorAll('.pick button').forEach(b => b.onclick = () => { const k = b.dataset.k; if (st.picks[it.n] === k) delete st.picks[it.n]; else st.picks[it.n] = k; save(); sync(); });
    const ta = sec.querySelector('textarea'); ta.oninput = () => { const v = ta.value.trim(); if (v) st.notes[it.n] = ta.value; else delete st.notes[it.n]; save(); sync(); };
  });
  $('#cutnote').textContent = window.CUT.length ? `⚠ ${window.CUT.length} text(s) cut off` : `No cut-off text in ${LANG === 'de' ? 'German' : 'English'}`;
  sync();
}
function fillPane(it, p, start) {
  const car = p.querySelector('.car'), w = car.clientWidth || 300;
  const s = Math.min(0.9, (w - 4) / 360);
  car.innerHTML = it._h.map((h, i) => `<div class="slide"><div class="pv" style="width:${360 * s + 3}px;height:${800 * s + 3}px">${scaled(h, s)}</div><div class="cap" style="text-align:center">${it.opts[i].k === 'Today' ? 'Today (Current app)' : it.opts[i].k}${i && it._saved[i] > 0 ? ` · saves ${it._saved[i]} dp` : ''}</div></div>`).join('');
  marks(car, z => z.closest('.slide') === car.firstElementChild);
  p._it = it; p._i = start;
  requestAnimationFrame(() => { car.scrollLeft = start * car.clientWidth; btnState(p); });
  car.onscroll = () => { const i = Math.round(car.scrollLeft / Math.max(1, car.clientWidth)); if (i !== p._i) { p._i = i; btnState(p); } };
  p.querySelectorAll('.ch button[data-i]').forEach(b => b.onclick = () => go(p, +b.dataset.i));
  p.querySelectorAll('.ch button[data-mv]').forEach(b => b.onclick = () => go(p, p._i + +b.dataset.mv));
  p.onpointerdown = () => lastPane = p;
}
function go(p, i, smooth) {
  const n = p._it.opts.length; i = Math.max(0, Math.min(n - 1, i)); p._i = i; lastPane = p;
  const car = p.querySelector('.car'); car.scrollTo({ left: i * car.clientWidth, behavior: smooth === false ? 'auto' : 'smooth' }); btnState(p);
}
function btnState(p) { p.querySelectorAll('.ch button[data-i]').forEach(b => b.classList.toggle('on', +b.dataset.i === p._i)); }
document.addEventListener('keydown', e => {
  if (!lastPane || e.target.tagName === 'TEXTAREA') return;
  if (e.key === 'ArrowLeft') go(lastPane, lastPane._i - 1); if (e.key === 'ArrowRight') go(lastPane, lastPane._i + 1);
});

function decided(n) { return st.picks[n] || (st.notes[n] && st.notes[n].trim()); }
function sync() {
  const N = ITEMS.length, done = ITEMS.filter(it => decided(it.n));
  $('#cnt').textContent = `${done.length} of ${N} picked`;
  const open = ITEMS.filter(it => !decided(it.n));
  $('#left').textContent = `${open.length}/${N} left`;
  $('#pop').innerHTML = open.length ? open.map(it => `<a href="#item-${it.n}">${it.n}</a>`).join('') : '<span style="color:#9BA1AB;font-size:13px">All decided</span>';
  $('#chips').innerHTML = done.length ? done.map(it => `<a href="#item-${it.n}">${it.n}${st.picks[it.n] ? (st.picks[it.n] === 'Today' ? ' Today' : st.picks[it.n]) : ''}${st.notes[it.n] && st.notes[it.n].trim() ? ' ✎' : ''}</a>`).join('') : 'Nothing picked yet';
  ITEMS.forEach(it => {
    const sec = $('#item-' + it.n); if (!sec) return;
    sec.querySelectorAll('.pick button').forEach(b => b.classList.toggle('on', st.picks[it.n] === b.dataset.k));
    sec.querySelector('.nw').textContent = st.notes[it.n] && st.notes[it.n].trim() ? 'Your note wins over the buttons for this item.' : '';
  });
}
function copyText() {
  const parts = [], notes = [];
  ITEMS.forEach(it => {
    const p = st.picks[it.n], nt = (st.notes[it.n] || '').trim();
    if (p) parts.push(`${it.n}: ${p === 'Today' ? 'keep today' : p}`); else if (nt) parts.push(`${it.n}: see note`);
    if (nt) notes.push(`${it.n}) ${nt}`);
  });
  return parts.join(', ') + (notes.length ? ', notes: ' + notes.join('; ') : '');
}
$('#copy').onclick = async () => {
  const txt = copyText() || 'Nothing picked yet';
  try { await navigator.clipboard.writeText(txt); $('#copy').textContent = 'Copied ✓'; setTimeout(() => $('#copy').textContent = 'Copy my decisions', 1600); }
  catch (e) { $('#fbt').value = txt; $('#fallback').style.display = 'block'; $('#fbt').select(); }
};
$('#fbx').onclick = () => $('#fallback').style.display = 'none';
$('#left').onclick = () => { const p = $('#pop'); p.style.display = p.style.display === 'flex' ? 'none' : 'flex'; };
$('#pop').onclick = e => { if (e.target.tagName === 'A') $('#pop').style.display = 'none'; };
let armT = null;
$('#clr').onclick = () => {
  const b = $('#clr');
  if (b.classList.contains('arm')) { clearTimeout(armT); b.classList.remove('arm'); b.textContent = 'Clear'; st = { picks: {}, notes: {} }; save(); document.querySelectorAll('textarea').forEach(t => { if (t.id !== 'fbt') t.value = ''; }); sync(); return; }
  b.classList.add('arm'); b.textContent = 'Tap again to clear all';
  armT = setTimeout(() => { b.classList.remove('arm'); b.textContent = 'Clear'; }, 3000);
};
$('#top').onclick = () => window.scrollTo({ top: 0, behavior: 'smooth' });
function setLang(l) { LANG = l; $('#en').classList.toggle('on', l === 'en'); $('#de').classList.toggle('on', l === 'de'); render(); }
$('#en').onclick = () => setLang('en'); $('#de').onclick = () => setLang('de');
let rt = null; window.addEventListener('resize', () => { clearTimeout(rt); rt = setTimeout(() => document.querySelectorAll('.pane').forEach(p => fillPane(p._it, p, p._i)), 200); });
Promise.all(['400','500','600','700'].map(w => document.fonts.load(w + ' 16px Inter'))).catch(() => {}).then(render);
}
