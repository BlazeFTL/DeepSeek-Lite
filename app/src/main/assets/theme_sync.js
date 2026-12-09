(function () {
  if (window.__deepseekLiteTheme || !window.deepseekLiteTheme) return;
  window.__deepseekLiteTheme = true;
  var last = "";
  function send() {
    try {
      var c = getComputedStyle(document.body).backgroundColor;
      if (!c || c === "transparent" || c === "rgba(0, 0, 0, 0)") {
        c = getComputedStyle(document.documentElement).backgroundColor;
      }
      if (c && c !== "transparent" && c !== "rgba(0, 0, 0, 0)" && c !== last) {
        last = c;
        window.deepseekLiteTheme.postMessage(c);
      }
    } catch (e) {}
  }
  function changed() {
    send();
    setTimeout(send, 400);
  }
  function start() {
    send();
    try {
      new MutationObserver(changed).observe(document.body, { attributes: true, attributeFilter: ["class", "style", "data-ds-dark-theme"] });
    } catch (e) {}
    try {
      new MutationObserver(changed).observe(document.documentElement, { attributes: true, attributeFilter: ["class", "style", "data-ds-dark-theme"] });
    } catch (e) {}
    try {
      var mq = window.matchMedia("(prefers-color-scheme: dark)");
      if (mq.addEventListener) mq.addEventListener("change", changed);
    } catch (e) {}
    document.addEventListener("visibilitychange", send);
    setTimeout(send, 800);
    setTimeout(send, 2500);
  }
  if (document.readyState === "loading") document.addEventListener("DOMContentLoaded", start);
  else start();
})();
