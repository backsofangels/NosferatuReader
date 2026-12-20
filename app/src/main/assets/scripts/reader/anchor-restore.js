// Scrolls to the page that now holds the text saved by anchor-save.js.
// Page width is scrollWidth / page count. Returns 'ok', or 'none' if there is no usable anchor.
(function () {
  var a = window.__anchor;
  if (!a || !a.n.isConnected) return 'none';
  var rg = document.createRange();
  rg.setStart(a.n, a.o);
  rg.setEnd(a.n, Math.min(a.o + 1, a.n.nodeValue.length));
  var se = document.scrollingElement;
  var pw = se.scrollWidth / Math.round(se.scrollWidth / window.innerWidth);
  var page = Math.floor((rg.getBoundingClientRect().left + se.scrollLeft) / pw);
  se.scrollLeft = page * pw;
  return 'ok';
})()
