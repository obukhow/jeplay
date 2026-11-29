---
name: publish-jeplay-site
description: >-
  Publish static JePlay website files to jeplay.ru over FTP without a full APK
  release. Use when the user asks to опубликовать на сайте, publish the site,
  deploy site HTML/JS/CSS/assets, upload installer page changes, or push
  jaecoo/site updates to jeplay.ru (not a versioned APK release).
---

# Опубликовать на сайте

Upload only the static site under `DiPlay/jaecoo/site/` to [jeplay.ru](https://jeplay.ru).  
For a full APK release (version bump, assemble, tag), use `jeplay-release` / [deploy.md](../../../jaecoo/deploy.md) instead.

## Rules

- Work from `…/carplay-app/DiPlay`.
- Source `/Users/roomine/projects/carplay-app/.local/diplay-release/env.sh`. Never print or commit `JEPLAY_FTP_PASS`, `env.sh`, or keystores.
- Do **not** bump `version.txt`, rebuild the APK, commit, or tag unless the user also asked for a release.
- If `assets/install.js` changed, rebuild the bundle before upload:
  `cd jaecoo/site && npm run build`
- Upload only paths that actually changed (or the whole site tree if the user asked for a full sync).

## FTP layout

| Local (`jaecoo/site/…`) | Remote (`$JEPLAY_FTP_ROOT/…`) |
|-------------------------|-------------------------------|
| `install.html` | `install.html` |
| `index.html` | `index.html` |
| `en/*.html` | `en/*.html` |
| `assets/*` | `assets/*` |
| `debug/*` | `debug/*` |
| `download/*` (non-APK) | `download/*` |

Env (from `env.sh`): `JEPLAY_FTP_HOST`, `JEPLAY_FTP_USER`, `JEPLAY_FTP_PASS`, `JEPLAY_FTP_ROOT` (usually `www/jeplay.ru`).

## Upload

```bash
source /Users/roomine/projects/carplay-app/.local/diplay-release/env.sh
SITE=jaecoo/site
AUTH="$JEPLAY_FTP_USER:$JEPLAY_FTP_PASS"
BASE="ftp://$JEPLAY_FTP_HOST/$JEPLAY_FTP_ROOT"

# If installer JS changed:
(cd "$SITE" && npm run build)

curl -sS --user "$AUTH" -T "$SITE/install.html"              "$BASE/install.html"
curl -sS --user "$AUTH" -T "$SITE/en/install.html"           "$BASE/en/install.html"
curl -sS --user "$AUTH" -T "$SITE/assets/install.bundle.js"  "$BASE/assets/install.bundle.js"
# …add other changed files the same way
```

## Verify

- Fetch the live URLs and confirm the new strings / element ids are present (cache-bust with a query if needed).
- For JS: `curl -sS https://jeplay.ru/assets/install.bundle.js | rg '<unique marker>'`
- For HTML: `curl -sS https://jeplay.ru/install.html | rg '<unique marker>'`
- Report which files were uploaded and that live checks passed.

## Typical installer-only set

After Utilities / WebUSB installer edits:

1. `npm run build` in `jaecoo/site`
2. Upload `install.html`, `en/install.html`, `assets/install.bundle.js`
3. Verify the new UI string on both RU and EN install pages and in the bundle
