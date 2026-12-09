(() => {
'use strict';
// DeepSeek Code Collapser v3.3. Injected at document start, so the body waits for the DOM.
if (window.top !== window || window.__ftlCodeCollapser) return;
window.__ftlCodeCollapser = true;

const boot = () => {
const LINES = 10;
const EXPAND_SVG = '<svg width="14" height="14" viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round"><path d="M2 6V2h4M14 6V2h-4M2 10v4h4M14 10v4h-4"/></svg>';
const CLOSE_SVG = '<svg width="14" height="14" viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round"><path d="M4 4l8 8M12 4l-8 8"/></svg>';
const DOWNLOAD_SVG = '<svg width="14" height="14" viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round"><path d="M8 2v8M5 7l3 3 3-3M2 13h12"/></svg>';
const style = document.createElement('style');
style.textContent = `
.md-code-block{position:relative}
.md-code-block.ftl-collapsed pre{overflow:hidden!important}
.ftl-foot{display:block;width:100%;box-sizing:border-box;padding:9px 10px;margin:0;border:0;border-top:1px solid rgba(128,128,128,.25);background:transparent;color:inherit;font:500 12px/1.2 system-ui,sans-serif;text-align:center;cursor:pointer;border-radius:0 0 12px 12px}
.ftl-foot:hover{background:rgba(128,128,128,.12)}
.ftl-icon{display:inline-flex;align-items:center;justify-content:center;gap:4px;height:24px;padding:0 6px;margin-left:2px;border:0;background:transparent;color:inherit;cursor:pointer;border-radius:6px;flex:none;font:500 12px/1 system-ui,sans-serif;white-space:nowrap}
.ftl-icon:hover{background:rgba(128,128,128,.15)}
.ftl-float{position:absolute;top:6px;right:8px;z-index:2}
.ftl-overlay{position:fixed;inset:0;z-index:99999}
.ftl-panel{display:flex;flex-direction:column;width:100%;height:100%;margin:0!important;border-radius:0!important;overflow:hidden}
.ftl-head{display:flex;align-items:center;justify-content:space-between;gap:8px;padding:10px 12px;border-bottom:1px solid rgba(128,128,128,.25);flex:none}
.ftl-lang{font:600 13px/1 system-ui,sans-serif;opacity:.8}
.ftl-actions{display:flex;gap:6px}
.ftl-hbtn{display:inline-flex;align-items:center;justify-content:center;gap:4px;padding:6px 10px;border:1px solid rgba(128,128,128,.35);border-radius:8px;background:transparent;color:inherit;font:500 12px/1 system-ui,sans-serif;cursor:pointer}
.ftl-hbtn:hover{background:rgba(128,128,128,.15)}
.ftl-body{flex:1;overflow:auto;overscroll-behavior:contain;-webkit-overflow-scrolling:touch}
.ftl-body pre{counter-reset:ftl-ln;display:block;width:max-content;min-width:100%;box-sizing:border-box;max-height:none!important;overflow:visible!important;margin:0!important;line-height:1.55}
.ftl-body pre>span,.ftl-body pre>code>span{display:block;counter-increment:ftl-ln;min-height:1.55em;line-height:inherit}
.ftl-body pre>span::before,.ftl-body pre>code>span::before{content:counter(ftl-ln);position:sticky;left:0;display:inline-block;width:var(--ftl-lnw,3ch);margin-right:12px;padding-right:8px;text-align:right;opacity:.45;user-select:none;background:var(--ftl-bg,#fff)}
`;
document.head.appendChild(style);

const copyText = async (t, btn) => {
  try { await navigator.clipboard.writeText(t); }
  catch {
    const ta = document.createElement('textarea');
    ta.value = t;
    ta.style.cssText = 'position:fixed;opacity:0';
    document.body.appendChild(ta);
    ta.select();
    document.execCommand('copy');
    ta.remove();
  }
  btn.textContent = 'Copied';
  setTimeout(() => { btn.textContent = 'Copy'; }, 1200);
};

const downloadText = (text, lang) => {
  const blob = new Blob([text], { type: 'text/plain' });
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = 'code.' + ((lang || 'txt').toLowerCase().replace(/[^a-z0-9]+/g, '') || 'txt');
  document.body.appendChild(a);
  a.click();
  a.remove();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
};

let ov = null, pushed = false;
const onKey = e => { if (e.key === 'Escape') closeFull(); };
const teardown = () => {
  if (ov) ov.remove();
  ov = null;
  document.removeEventListener('keydown', onKey);
  window.dispatchEvent(new Event('ftl-overlay'));  //element blocker button moves back
};
const closeFull = () => {
  if (!ov) return;
  teardown();
  if (pushed) { pushed = false; history.back(); }
};
window.addEventListener('popstate', () => {
  if (ov) { teardown(); pushed = false; }
});

const openFull = (w, pre) => {
  teardown();
  const cs = getComputedStyle(pre);
  let bg = cs.backgroundColor;
  if (!bg || bg === 'rgba(0, 0, 0, 0)') bg = getComputedStyle(w).backgroundColor;
  if (!bg || bg === 'rgba(0, 0, 0, 0)') bg = getComputedStyle(document.body).backgroundColor;
  const liveHost = pre.querySelector('code') || pre;
  const rawText = liveHost.innerText || liveHost.textContent || '';
  ov = document.createElement('div');
  ov.className = 'ftl-overlay';
  const panel = document.createElement('div');
  panel.className = 'ftl-panel md-code-block ' + (w.classList.contains('md-code-block-dark') ? 'md-code-block-dark' : 'md-code-block-light');
  panel.style.background = bg;
  panel.style.color = cs.color;
  const head = document.createElement('div');
  head.className = 'ftl-head';
  const lang = document.createElement('span');
  lang.className = 'ftl-lang';
  lang.textContent = w.querySelector('.md-code-block-banner span')?.textContent || 'Code';
  const actions = document.createElement('div');
  actions.className = 'ftl-actions';
  const copyBtn = document.createElement('button');
  copyBtn.type = 'button';
  copyBtn.className = 'ftl-hbtn';
  copyBtn.textContent = 'Copy';
  const dlBtn = document.createElement('button');
  dlBtn.type = 'button';
  dlBtn.className = 'ftl-hbtn';
  dlBtn.title = 'Download';
  dlBtn.innerHTML = DOWNLOAD_SVG;
  const closeBtn = document.createElement('button');
  closeBtn.type = 'button';
  closeBtn.className = 'ftl-hbtn';
  closeBtn.title = 'Close';
  closeBtn.innerHTML = CLOSE_SVG;
  actions.append(copyBtn, dlBtn, closeBtn);
  head.append(lang, actions);
  const body = document.createElement('div');
  body.className = 'ftl-body';
  const clone = pre.cloneNode(true);
  clone.style.maxHeight = 'none';
  clone.style.overflow = 'visible';
  const host = clone.querySelector('code') || clone;
  let ok = host.children.length > 1;
  if (ok) for (const el of host.children) if (el.tagName !== 'SPAN') { ok = false; break; }
  if (ok) {
    for (const n of Array.from(host.childNodes)) {
      if (n.nodeType === 3 && !n.textContent.trim()) n.remove();
    }
  } else {
    host.textContent = '';
    for (const ln of rawText.replace(/\n$/, '').split('\n')) {
      const s = document.createElement('span');
      s.textContent = ln;
      host.appendChild(s);
    }
  }
  clone.style.setProperty('--ftl-lnw', String(host.children.length).length + 'ch');
  clone.style.setProperty('--ftl-bg', bg);
  body.appendChild(clone);
  panel.append(head, body);
  ov.appendChild(panel);
  document.body.appendChild(ov);
  window.dispatchEvent(new Event('ftl-overlay'));  //element blocker button moves clear of Copy / Download / Close
  document.addEventListener('keydown', onKey);
  closeBtn.addEventListener('click', closeFull);
  ov.addEventListener('click', e => { if (e.target === ov) closeFull(); });
  copyBtn.addEventListener('click', () => copyText(clone.innerText || '', copyBtn));
  dlBtn.addEventListener('click', () => downloadText(clone.innerText || '', lang.textContent));
  if (!pushed) { history.pushState({ ftlOverlay: 1 }, ''); pushed = true; }
};

const update = (w, force) => {
  const pre = w.querySelector('pre');
  if (!pre) return;
  const think = !!w.closest('.ds-think-content');
  const code = pre.querySelector('code') || pre;
  const kids = code.children;
  const useKids = kids.length > 1 && getComputedStyle(kids[0]).display === 'block';
  let lines;
  if (useKids) lines = kids.length;
  else {
    const t = code.innerText || '';
    lines = t.split('\n').length - (t.endsWith('\n') ? 1 : 0);
  }
  if (!force && w.__ftlLines === lines && w.__ftlThink === think) return;
  w.__ftlLines = lines;
  w.__ftlThink = think;
  const icon = w.__ftlIcon, foot = w.__ftlFoot;
  if (think || lines <= LINES) {
    w.classList.remove('ftl-collapsed');
    pre.style.maxHeight = '';
    icon.style.display = 'none';
    foot.style.display = 'none';
    return;
  }
  icon.style.display = '';
  foot.style.display = '';
  w.__ftlLabel.textContent = 'View All (' + (lines - LINES) + ' more lines)';
  w.classList.add('ftl-collapsed');
  const cs = getComputedStyle(pre);
  const pb = parseFloat(cs.paddingBottom) || 0;
  let h;
  if (useKids && kids.length >= LINES) {
    h = kids[LINES - 1].getBoundingClientRect().bottom - pre.getBoundingClientRect().top + pb;
  } else {
    const lh = parseFloat(cs.lineHeight) || parseFloat(cs.fontSize) * 1.5;
    h = (parseFloat(cs.paddingTop) || 0) + lh * LINES + pb;
  }
  pre.style.maxHeight = Math.ceil(h) + 'px';
  pre.scrollTop = 0;
};

const init = w => {
  if (w.__ftl) return;
  const pre = w.querySelector('pre');
  if (!pre) return;
  w.__ftl = true;
  const icon = document.createElement('button');
  icon.type = 'button';
  icon.className = 'ftl-icon';
  icon.title = 'Expand';
  icon.innerHTML = EXPAND_SVG;
  const iconLabel = document.createElement('span');
  iconLabel.textContent = 'Expand';
  icon.appendChild(iconLabel);
  const btns = w.querySelectorAll('.md-code-block-banner .ds-button');
  const last = btns[btns.length - 1];
  if (last) last.insertAdjacentElement('afterend', icon);
  else { icon.classList.add('ftl-float'); w.appendChild(icon); }
  const foot = document.createElement('button');
  foot.type = 'button';
  foot.className = 'ftl-foot';
  const label = document.createElement('span');
  foot.appendChild(label);
  pre.insertAdjacentElement('afterend', foot);
  w.__ftlIcon = icon;
  w.__ftlFoot = foot;
  w.__ftlLabel = label;
  const open = e => { e.stopPropagation(); openFull(w, pre); };
  icon.addEventListener('click', open);
  foot.addEventListener('click', open);
  update(w, true);
};

let queued = false;
const scan = () => {
  queued = false;
  document.querySelectorAll('.md-code-block:not(.ftl-panel)').forEach(w => { init(w); update(w); });
};
new MutationObserver(() => {
  if (!queued) { queued = true; requestAnimationFrame(scan); }
}).observe(document.body, { childList: true, subtree: true, characterData: true });
scan();
};

if (document.head && document.body) boot();
else document.addEventListener('DOMContentLoaded', boot, { once: true });
})();
