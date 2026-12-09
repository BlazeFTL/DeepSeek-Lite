(() => {
'use strict';
// DeepSeek Think Collapser v1.0. Injected at document start.
// The thinking block stays open while the model thinks, then collapses once it is done.
// Old chats open with it collapsed. Tapping the header still opens and closes it.
// Only stable markup is used: .ds-think-content, the title bar as first child of its parent, a title span that holds a shimmer span while thinking.
if (window.top !== window || window.__ftlThinkCollapse) return;
window.__ftlThinkCollapse = true;

const HOLD = 200;      // ms a block must stay "done" before it collapses
const THROTTLE = 100;  // ms between scans while the page streams

const style = document.createElement('style');
style.textContent = '.ftl-tk-hold>.ds-think-content{display:none!important}';
const addStyle = () => {
  const t = document.head || document.documentElement;
  if (!t) return setTimeout(addStyle, 10);
  if (!style.isConnected) t.appendChild(style);
};
addStyle();

const parts = think => {
  const wrap = think.parentElement;
  if (!wrap) return null;
  const head = wrap.firstElementChild;
  if (!head || head === think || head.classList.contains('ds-think-content')) return null;
  const inner = head.firstElementChild;
  if (!inner || !inner.querySelector('.ds-icon')) return null;
  const title = inner.querySelector(':scope > span');
  if (!title) return null;
  return { wrap, head, title };
};

let last = 0, raf = 0, timer = 0;

const scan = () => {
  raf = 0;
  if (document.hidden) return;
  last = performance.now();
  const now = Date.now();
  const seen = new Set();
  let pending = false;
  try {
    document.querySelectorAll('.ds-think-content').forEach(think => {
      const p = parts(think);
      if (!p || seen.has(p.wrap)) return;
      seen.add(p.wrap);
      const w = p.wrap;
      const thinking = !!p.title.querySelector('span');
      if (thinking) {
        w.__ftlDone = false;
        w.__ftlSince = 0;
        w.classList.remove('ftl-tk-hold');
        return;
      }
      if (w.__ftlDone) return;
      if (!w.__ftlSince) {
        w.__ftlSince = now;
        w.classList.add('ftl-tk-hold');
        pending = true;
        return;
      }
      if (now - w.__ftlSince < HOLD) {
        pending = true;
        return;
      }
      w.__ftlDone = true;
      w.classList.remove('ftl-tk-hold');
      p.head.click();
    });
  } catch (e) {}
  if (pending) setTimeout(kick, HOLD / 2);
};

const kick = () => {
  if (raf || timer) return;
  const wait = THROTTLE - (performance.now() - last);
  if (wait > 6) {
    timer = setTimeout(() => { timer = 0; raf = requestAnimationFrame(scan); }, wait);
  } else {
    raf = requestAnimationFrame(scan);
  }
};

const start = () => {
  if (!document.documentElement) return setTimeout(start, 10);
  new MutationObserver(kick).observe(document.documentElement, { childList: true, subtree: true, characterData: true });
  document.addEventListener('visibilitychange', () => { if (!document.hidden) kick(); });
  kick();
};
start();
})();
