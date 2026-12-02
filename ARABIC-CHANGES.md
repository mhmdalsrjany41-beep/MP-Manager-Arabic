# Changes in this fork

Based on MP Manager (https://github.com/AbdurazaaqMohammed/MP-Manager), licensed GPL-3.0. LICENSE is unchanged.

Changes:
- Added the missing Arabic translations: about 193 strings (AAPT2 optimizer, SFTP client and server, theme editor, plugin actions, tasks, SQLite, option lists) in `app/src/main/res/values-ar/`, so every translatable string in the app has an Arabic version.
- Build workflow changed to produce a debug-signed APK via `assembleFullDebug`.
