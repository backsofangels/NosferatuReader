// Keeps the first visible text of the page (a text node and offset) in the page's JS context,
// so anchor-restore.js can find it again after a relayout (font size change).
// Returns 'ok' when an anchor was saved, 'none' otherwise.
(function () {
  var w = window.innerWidth;
  for (var y = 4; y < 400; y += 8) {
    var r = document.caretRangeFromPoint(w * 0.08, y);
    if (r && r.startContainer.nodeType === 3 && r.startContainer.nodeValue.trim().length) {
      window.__anchor = { n: r.startContainer, o: r.startOffset };
      return 'ok';
    }
  }
  return 'none';
})()
