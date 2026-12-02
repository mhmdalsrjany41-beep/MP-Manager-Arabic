# Changes in this fork

Based on MP Manager (https://github.com/AbdurazaaqMohammed/MP-Manager), licensed GPL-3.0. LICENSE is unchanged.

Changes:
- Added the missing Arabic translations: about 193 strings (AAPT2 optimizer, SFTP client and server, theme editor, plugin actions, tasks, SQLite, option lists) in `app/src/main/res/values-ar/`, so every translatable string in the app has an Arabic version.
- Build workflow changed to produce a debug-signed APK via `assembleFullDebug`.

## v1.1-ar
- Removed description/summary texts under buttons, sections and settings (names only).
- File lists: folders first (name, then item count and date); files show name, then size and date.
- Removed the accessibility description text attached to file rows.

## v1.2-ar
- Reviewed the first ~1000 Arabic strings (main menus, file manager, dialogs, media player) and fixed the awkward ones (checksums, IP, modified, queue, copy IP).
