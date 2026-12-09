# Third-party components in desktop-vnc

## noVNC (src/main/assets/novnc/core, vendor)

- Project: https://github.com/novnc/noVNC — version 1.7.0 (tag v1.7.0, unmodified `core/` and `vendor/pako`)
- License: **Mozilla Public License 2.0** for `core/` (`src/main/assets/novnc/LICENSE.txt`); `vendor/pako` is MIT.
- Only the library is bundled; `desktop.html` / `desktop.js` are appbuntu's own glue.
