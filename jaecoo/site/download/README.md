# APK downloads

Publish release APKs here using the name from `../version.txt`:

```text
../version.txt          →  0.2.21.102
JePlay-0.2.21.102.apk    →  this folder
wifi-version.txt        →  0.1.6
JePlay-WifiManager-0.1.6.apk
auto-version.txt        →  0.5.3
JePlay-Automatizator-0.5.3.apk
```

The install page fetches `version.txt`, then downloads `JePlay-<version>.apk` from this directory.
After JePlay installs, the same installer also fetches `wifi-version.txt` and installs
`JePlay-WifiManager-<version>.apk` (Utilities can install/uninstall it separately).
Utilities also installs `JePlay-Automatizator-<version>.apk` from `auto-version.txt`.
Optional: add `SHA256SUMS.txt` for the in-app updater.
