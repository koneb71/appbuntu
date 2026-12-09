// Injected into the ttyd page after it loads (see TerminalWebView).
//
// On Android every soft-keyboard key reaches the page through the IME: a keydown with keyCode 229 followed by an
// `insertText` input event on xterm's hidden textarea. xterm.js (5.x) handles that case by snapshotting the textarea
// on keydown and diffing it in a setTimeout(0). The timeout races with the next key, so typing at speed doubles
// characters ("abbccd") or drops them. ttyd exposes the terminal as window.term, so we take the text straight from
// the beforeinput event, hand it to xterm ourselves and keep the textarea unchanged. Composition (IME suggestions)
// and real key events (keyCode != 229, Enter, Backspace, Ctrl combos) still follow xterm's normal paths.
(function () {
  if (window.__appbuntuImeFix) return;
  window.__appbuntuImeFix = 'pending';
  var tries = 0;
  function install() {
    var ta = document.querySelector('.xterm-helper-textarea');
    var term = window.term;
    if (!ta || !term || typeof term.input !== 'function') {
      if (++tries < 100) setTimeout(install, 100);
      else { window.__appbuntuImeFix = 'failed'; console.warn('android-ime-fix: terminal not found'); }
      return;
    }
    ta.addEventListener('beforeinput', function (e) {
      if (e.isComposing || e.inputType !== 'insertText' || !e.data) return;
      e.preventDefault();
      e.stopImmediatePropagation();
      term.input(e.data, true);
    }, true);
    window.__appbuntuImeFix = 'installed';
  }
  install();
})();
