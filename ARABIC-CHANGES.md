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
- 

## v1.2-ar (manual rewrite pass)
- Read all strings in values-ar (strings.xml, aapt2, network, theme editor, web preview, OCR, tools, plugin, partition, file manager updates).
- Removed English words in parentheses after Arabic terms (e.g. الفئة (Class) became الفئة). English stays only for names such as APK, DEX, Smali, SFTP.
- One Arabic term per concept: فئة (class), دالة (method), تجميع (compile), تفكيك (decompile), ملف التعريف (profile), المظهر (theme), المجلدات (folders), ذاكرة التخزين المؤقت (cache).
- Progress texts no longer start with جارٍ; confirmation questions use "هل تريد ..." instead of "هل أنت متأكد أنك تريد ...".
- Fixed plural forms written as "ملف(ملفات)" and counts such as "%d عناصر".
- Compile button on decompiled project folders is now a labeled button: "تجميع المشروع".
