// Thin wrapper around noVNC's RFB. Everything secret arrives through the Android JS bridge (window.appbuntu),
// never through the URL, so nothing sensitive lands in WebView history or logs.
import RFB from './core/rfb.js';

const overlay = document.getElementById('overlay');
const msg = document.getElementById('msg');
const retry = document.getElementById('retry');
let rfb = null;

function show(text, canRetry) {
  msg.textContent = text;
  retry.style.display = canRetry ? '' : 'none';
  overlay.classList.remove('hidden');
}

function connect() {
  if (!window.appbuntu) { show('bridge missing', true); return; }
  const url = window.appbuntu.wsUrl();
  const password = window.appbuntu.vncPassword();
  show('Connecting to desktop…', false);
  if (rfb) { try { rfb.disconnect(); } catch (e) {} rfb = null; }
  rfb = new RFB(document.getElementById('screen'), url, { credentials: { password } });
  window.appbuntuRfb = rfb; // for DevTools inspection in debug builds
  rfb.scaleViewport = true;     // fit the remote framebuffer to the WebView
  rfb.resizeSession = true;     // ask the server to match our size (Xvnc honours SetDesktopSize)
  rfb.clipViewport = false;
  rfb.showDotCursor = true;
  rfb.qualityLevel = 6;
  rfb.compressionLevel = 2;
  rfb.addEventListener('connect', () => { overlay.classList.add('hidden'); window.appbuntu.onState('connected'); });
  rfb.addEventListener('disconnect', (e) => {
    show(e.detail.clean ? 'Desktop disconnected' : 'Connection lost', true);
    window.appbuntu.onState('disconnected');
  });
  rfb.addEventListener('credentialsrequired', () => rfb.sendCredentials({ password }));
  rfb.addEventListener('securityfailure', (e) => show('VNC authentication failed: ' + e.detail.reason, true));
}

retry.addEventListener('click', connect);
window.appbuntuConnect = connect;
window.appbuntuFocus = () => { try { rfb && rfb.focus(); } catch (e) {} };
window.appbuntuSendKey = (keysym, code, down) => { try { rfb && rfb.sendKey(keysym, code, down); } catch (e) {} };
window.appbuntuCtrlAltDel = () => { try { rfb && rfb.sendCtrlAltDel(); } catch (e) {} };
connect();
