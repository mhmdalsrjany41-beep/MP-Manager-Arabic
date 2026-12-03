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

## v1.3-ar
- In-app update: the app checks this repo's releases on launch, shows an "تحديث" button, downloads the universal APK and prompts to install, then shows "تم التحديث بنجاح" on the next launch.
- All builds are now signed with one fixed key (kept as a GitHub Actions secret, not in the repo), so updates install over each other. versionName 1.3, versionCode 20.

## v1.4-ar
- Removed the accessibility labels that put the word "أيقونة" before item names (sidebar/list items, dropdown options, file pickers, theme editor icon rows).

## v1.5
- زر "تجميع المشروع" صار في الشريط العلوي بعد زر "المزيد" مباشرة.
- "المجلد الأب" صارت "المجلد الرئيسي"، و"ملف أو مجلد جديد" صارت "إنشاء" (نفس حوار الإنشاء).
- مراجعة يدوية إضافية لملف معاينة الويب والنصوص الطويلة.
- اللغة: الإعدادات > اللغة (العربية / English وغيرها)؛ مجلد values الإنجليزي الأصلي لم يُمس.

## v1.5.1
- زر "التحقق من التحديثات" صار ظاهراً دائماً في الإعدادات.

## v1.5.2
- نافذة تحميل التحديث مع شريط تقدم ونسبة، ثم يفتح التثبيت تلقائياً؛ مع إعادة المحاولة عند الفشل.

## v1.6
- قائمة المزيد: البحث عن الملفات المكررة، أكبر الملفات، الملفات الأخيرة.

## v1.7
- الافتراضي صار عرض لوحة واحدة فقط (المجلد المفتوح). عرض لوحتين من قائمة المزيد: عرض لوحتين.
- نسخ/نقل إلى اللوحة المخفية يعرض تأكيداً باسم المجلد؛ مقارنة المجلدات تفعّل عرض لوحتين.
- زر "تفكيك" مباشر في نافذة معلومات APK، وزر "حسناً" في خيارات التفكيك، وبعد التفكيك يُفتح مجلد المشروع، وتحديث القائمة بعد التجميع.
- التعديل السريع: زر "حفظ" ينشئ نسخة جديدة باسم الملف_edited.apk بجانب الأصلي دون تعديل الأصل.
- التعديل السريع يعمل على نسخة _edited.apk، وفيه أزرار: كافة الأنشطة والخصائص، مفاتيح تبديل Manifest، الأذونات.

## v1.7.1
- زر "تجميع المشروع" ظاهر دائماً في الشريط العلوي؛ خارج مجلد المشروع يعرض "افتح مجلد مشروع مفكوك أولاً".
- "تجميع المشروع" أيضاً داخل قائمة المزيد.
- التعديل السريع: زر "تثبيت" وزر "حفظ كـ APK معدل".

## v1.7.2
- إصلاح: كشف مجلد المشروع كان يفشل بسبب ترتيب الملفات، فلا يعمل زر تجميع المشروع. وإظهار رسالة "تم التجميع" بعد البناء.

## v1.7.3
- زر تجميع المشروع يعمل الآن من داخل المجلدات الفرعية للمشروع: يبحث عن جذر المشروع في المجلدات الأعلى.

## v1.7.4
- ترجمة إعدادات المحرر وقوائمه ورسائله التي كانت بالإنجليزية.
- تسمية تبويب الإعدادات "آخر".
- حقل رمز GitHub في الإعدادات ثم آخر (محفوظ على الجهاز فقط، خارج النسخ الاحتياطي، ولا يُسجَّل).
- زر تجميع المشروع: مشاريع Gradle تُجمَّع عبر GitHub Actions في مستودع خاص بحساب المستخدم، ثم يُنزَّل ملف APK ويُعرض التثبيت.

## v1.7.5
- فحص التحديثات أسرع: عند فتح التطبيق وعند الرجوع إليه (مرة كل 10 دقائق كحد أقصى) وفوراً بعد أول تشغيل لنسخة جديدة.
- لا يُكتم إشعار نسخة جديدة أكثر من ساعة بعد إغلاق النافذة.
- المحدّث يختار دائماً أعلى نسخة بين كل الإصدارات ويقفز مباشرة إليها، حتى لو فاتته نسخ كثيرة.

## v1.7.6
- التجميع عبر الإنترنت: يُعاد توقيع ملف APK بمفتاح التوقيع الخاص بالمستخدم (v1 وv2 وv3 مع zipalign) قبل التثبيت، ليبقى التوقيع ثابتاً بين النسخ.
- مفتاح توقيع خاص قوي (RSA 3072) يُنشأ تلقائياً على الجهاز ويصبح الافتراضي، مع إبقاء المفتاح القديم المضمّن كخيار، وزر لإنشاء مفتاح جديد (الإعدادات ثم آخر).
- رسالة بعد التجميع تبيّن هل الملف موقّع.

## v1.7.7
- بحث واستبدال في ملفات المجلد مع معاينة قبل التطبيق، ونسخة احتياطية تلقائية لكل تغيير.
- سجل التغييرات لكل مجلد مع استعادة (تُحفظ النسخة الحالية قبل الاستعادة).
- معلومات المشروع: الحزمة والإصدار وSDK والمكوّنات والصلاحيات الخطرة وأهم الحزم والمكتبات الأصلية.
- تجميع مجلد فُكّ بأداة أخرى (بدون values/public.xml) يعرض الآن رسالة واضحة بدل خطأ برمجي.
- زر تجميع في وضع عرض APK: لم يعد يبني مجلداً قديماً بالخطأ، بل يوقّع الملف المعدّل (ويثبّته اختيارياً).
- مجلد من أداة أخرى (Apktool M): يبحث التطبيق عن الـ APK الأصلي ويعرض زر "تفكيك من جديد".
- دمج 18 تعديلاً من الأصل (إصلاح انهيار محرر ARSC، تجمد المحرر مع الأسطر الطويلة، دعم مفاتيح SFTP، ذاكرة مؤقتة وتهيئة غير متزامنة، أزرار وحوارات Material 3، تحسينات البناء) مع الإبقاء على الترجمة وتعديلاتنا.
- مراجعة الترجمة: ترجمة الكلمات الناقصة، توحيد "اللوحة"، "جارٍ"، Shizuku، والفاصلة العربية.
- v1.7.8: التفكيك يتخطى الملفات ذات البيانات المضغوطة التالفة ويعرض تحذيراً بالعربية بدل الفشل، وزر التجميع لم يعد يضغط مسار المجلد.
- Security hardening (1.7.8): MCP server asks for the access token by default, the token check is constant-time, FTP server refuses an empty username or password, updates are installed only when signed with the same certificate as the running app, and the GitHub token is stored encrypted with the Android Keystore. app/release.keystore is the upstream author's public file and is not the key used to sign these releases.
- 1.7.9: the update check now runs on every open and every return to the app (skips only a check from the last 10 seconds or while the update prompt is open); cancelling the prompt no longer hides it for an hour.
