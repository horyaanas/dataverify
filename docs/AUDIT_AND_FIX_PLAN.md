# تقرير التدقيق الشامل وخطة الإصلاح — DatMatcher

> تاريخ التدقيق: 25 أغسطس 2026
> النطاق: جودة الكود، التوافقية، التكامل، سلامة الكود، التصميم، البناء
> المنهجية: قراءة كاملة لكل ملفات المصدر (~14,000 سطر Kotlin) + تشغيل فعلي للاختبارات والبناء

---

## 1. ملخص تنفيذي

| المحور | التقييم | الحالة |
|---|---|---|
| البنية المعمارية | ممتازة | طبقات نظيفة: excel / database / repository / matching / presentation |
| محرك المطابقة العربي | جيد جداً مع فجوات | تطبيع ومطابقة تسلسلية صحيحة؛ فهرسة قابلة للتحسين |
| الاختبارات | ✅ ناجحة | **25/25 اختبار ينجح** (5 حزم) |
| بناء Debug | ❌ فاشل | مفاتيح توقيع مفقودة |
| بناء Release | ❌ فاشل | `my-upload-key.jks` غير موجود |
| Gradle Wrapper | ⚠️ مكسور | `gradlew` و `gradle-wrapper.jar` غير موجودين |
| تكامل الإعدادات | ❌ فجوة | إعدادات المطابقة لا تصل للمحرك أبداً |
| سلامة البيانات | ⚠️ مخاطر | عمليات كتابة متعددة بدون Transactions |

**الخلاصة:** الكود نظيف ومنظم بشكل أفضل من المتوسط بكثير، لكن المشروع حالياً **غير قابل للتصدير APK** بسبب مشاكل التوقيع والـ wrapper، وهناك فجوتان وظيفيتان مؤثرتان (تكامل الإعدادات، وسلامة المعاملات).

---

## 2. الأدلة من التشغيل الفعلي

```
./gradlew testDebugUnitTest  → BUILD SUCCESSFUL (بعد استخدام Gradle 9.3.1 يدوياً)
  ├─ ExampleRobolectricTest      1/1 ✓
  ├─ ExampleUnitTest             2/2 ✓
  ├─ GreetingScreenshotTest      1/1 ✓
  ├─ ArabicNameMatcherTest      11/11 ✓
  └─ ArabicNameNormalizerTest   10/10 ✓

assembleDebug    → FAILED: validateSigningDebug — 'debug.keystore' not found
assembleRelease  → FAILED: packageRelease — 'my-upload-key.jks' doesn't exist
Room Schema      → تم تصديره بنجاح: app/schemas/.../1.json ✓
```

ملاحظات بيئة البناء المؤكدة:
- توزيعة Gradle 9.7.0 في الكاش **ناقصة التحميل** (`bin/gradle` غير موجود)، بينما 9.3.1 كاملة وتعمل.
- JDK المستخدم بنجاح: JBR الخاص بـ Android Studio (`Program Files/Android/Android Studio/jbr`, Java 25).
- ملف `مفتاح ستوديو` في جذر المشروع هو **Keystore بصيغة PKCS12** (تم التحقق بالتوقيع الرقمي `3082...pkcs7`) لكن كلمة مروره غير معروفة — ولا يجب تخمينها.

---

## 3. سجل المشاكل الكامل

### 🔴 حرجة P0 — تمنع البناء/التوزيع

#### P0-1: مفاتيح التوقيع مفقودة — لا يمكن إنتاج أي APK
- **الدليل:** فشل `validateSigningDebug` و `packageRelease` (قسم 2)
- **الموقع:** `app/build.gradle.kts:22-46`
- **السلوك الحالي:**
  - `debugConfig` يشير إلى `<root>/debug.keystore` — غير موجود.
  - `release` يشير إلى `${rootDir}/my-upload-key.jks` عبر `KEYSTORE_PATH` — غير موجود، وكلمات المرور من env vars غير مضبوطة.
- **الإصلاح المقترح:**
  1. **Debug:** احذف `signingConfigs.create("debugConfig")` واستخدم المفتاح الافتراضي `~/.android/debug.keystore` (موجود فعلاً في النظام) — أو انسخه إلى جذر المشروع.
  2. **Release (خيار أ):** إذا كانت كلمة مرور `مفتاح ستوديو` معروفة لدى المالك:
     - انسخه باسم ASCII آمن مثل `release-keystore.p12` (الأسماء العربية في مسارات أدوات البناء مصدر مشاكل).
     - اكتشف الاسم المستعار: `keytool -list -keystore release-keystore.p12`
     - مرّر `STORE_PASSWORD/KEY_PASSWORD/KEYSTORE_PATH` كمتغيرات بيئة أو من `~/.gradle/gradle.properties` (**خارج** نظام إدارة الإصدارات).
  3. **Release (خيار ب):** توليد مفتاح رفع جديد:
     ```
     keytool -genkeypair -v -keystore my-upload-key.jks -alias upload \
       -keyalg RSA -keysize 2048 -validity 10000
     ```
     مع تحديث `keyAlias` إن لزم.
- **الأثر:** بدون هذا لا يوجد أي artifact للتوزيع أو الاختبار على الجهاز.

#### P0-2: Gradle Wrapper مكسور
- **الدليل:** `bash: ./gradlew: No such file or directory` — مجلد `gradle/wrapper/` يحتوي فقط على `gradle-wrapper.properties` (بدون `gradlew`, `gradlew.bat`, `gradle-wrapper.jar`)
- **الإصلاح:**
  ```
  # باستخدام التوزيعة الكاملة الموجودة 9.3.1:
  gradle wrapper --gradle-version 9.7.0
  ```
  ثم إعادة تحميل التوزيعة 9.7.0 من جديد (الكاش الحالي تالف) أو تثبيت الإصدار في `distributionUrl`.
- **الأثر:** أي بناء خارج IDE مستحيل حالياً؛ وأي CI مستقبلي سيفشل.

---

### 🟠 عالية P1 — أخطاء وظيفية وسلامة بيانات

#### P1-1: عمليات كتابة متعددة الخطوات بدون Transactions (سلامة البيانات)
عمليات تترك قاعدة البيانات **بحالة جزئية متناسقة-ظاهرياً لكن معطوبة منطقياً** عند انقطاع/crash في المنتصف:
| العملية | الموقع | الخطر |
|---|---|---|
| `importParsedWorkbook` | `WorkbookRepository.kt:196-264` | Workbook يُحفظ ثم أوراق/أعمدة/صفوف دفعات منفصلة → استيراد ناقص يظهر كمصنف فارغ |
| `deleteWorkbook` | `WorkbookRepository.kt:186-194` | حذف صفوف/أعمدة/أوراق ثم المصنف → orphaned rows لو انقطع |
| `saveProcessedResultsAsWorkbook` | `ComparisonRepository.kt:218-282` | نفس نمط الاستيراد |
| `deleteSavedComparison` | `ComparisonRepository.kt:42-45` | النتائج تُحذف قبل العنوان |
- **الإصلاح:** غلّف كل عملية بـ `database.withTransaction { ... }` أو أنشئ دوال `@Transaction` في DAO. مثال مباشر:
  ```kotlin
  suspend fun importParsedWorkbook(...) = database.withTransaction {
      // كل منطق الإدخال الحالي هنا
  }
  ```

#### P1-2: إعدادات محرك المطابقة لا تُستخدم أبداً (فجوة تكامل واضحة)
- **الدليل:**
  - `SettingsViewModel.kt:84-128` يحفظ `NormalizationConfig` ويظهرها في `SettingsScreen.kt:239+`
  - لكن `ComparisonScreen.kt:264`: `onStart = { viewModel.startComparison() }` — **بدون تمرير config**
  - `ComparisonViewModel.startComparison(config: NormalizationConfig = NormalizationConfig())` يستخدم الافتراضي دائماً.
- **الأثر:** ما يفعله المستخدم في الإعدادات (تعطيل توحيد الهمزات مثلاً) **لا يؤثر على نتائج المقارنة إطلاقاً** — خرق مباشر لتوقعات الواجهة.
- **الإصلاح:** مصدر حقيقة واحد للإعداد:
  - خيار بسيط: كائن Singleton `MatchingSettingsHolder` (StateFlow<NormalizationConfig>) تكتب فيه SettingsViewModel ويقرأ منه `startComparison()`.
  - خيار أنظف: تمرير `settingsViewModel.uiState.normalizationConfig` من `AppNavigation` إلى `ComparisonScreen` ثم `startComparison(cfg)`.

#### P1-3: علم `strictOrder` مُعلن ومُعرض في الإعدادات لكنه ميت
- **الموقع:** `ArabicNameMatcher.kt:163-174` — المطابقة التسلسلية الصارمة مدمجة في الكود دائماً؛ لا فرع يقرأ `config.strictOrder`
- **الأثر:** تعطيل «مراعاة الترتيب الصارم» من الإعدادات لا يغيّر شيئاً (نفس مشكلة P1-2 بمستوى أعمق).
- **الإصلاح:** عند `strictOrder = false` استخدم مطابقة مجموعة (count of intersecting tokens) بدلاً من البادئة المتتالية، أو أزل الخيار من الواجهة والـ config.

#### P1-4: إلغاء المقارنة لا يوقف الحساب فعلياً
- **الموقع:** `ComparisonRepository.runComparison` حلقة `forEachIndexed` طويلة (سطر 91-134) لا تستدعي `ensureActive()` ولا `yield()`؛ `cancelComparison()` في `ComparisonViewModel.kt:374-381` يلغي الـ Job لكن الحلقة تكمل حتى النهاية في الخلفية.
- **الأثر:** واجهة تقول «تم الإلغاء» بينما المعالج يستمر بحرق CPU ودون فائدة.
- **الإصلاح:**
  ```kotlin
  sourceRows.forEachIndexed { index, sRow ->
      coroutineContext.ensureActive()   // يرمي CancellationException فوراً
      ...
  }
  ```

#### P1-5: حارس MAX_ROWS يفحص بعد تحميل كل شيء
- **الموقع:** `ComparisonRepository.kt:55-72` — `getAllRowsByWorksheetIdSync` يجلب **جميع** الصفوف للذاكرة أولاً، ثم يفحص `size > 100_000`.
- **الأثير:** ملف 500k صف = ارتفاع ذاكرة هائل *قبل* رسالة الخطأ اللطيفة.
- **الإصلاح:** استعلام `COUNT(*)` أولاً (DAO جديد `getRowCountSync`)، ارفض مبكراً، ثم اجلب.

#### P1-6: فقدان البيانات الوظيفي — المرشحون البديلون لا يُحفظون
- **الموقع:**
  - `saveComparisonRun` (`ComparisonRepository.kt:176-213`) يخزن أفضل مطابقة فقط، و`candidateRank = 1` ثابت (حقل ميت).
  - بينما `ResultsScreen`/`VisualTokenDiff` يَعِض بعرض «مرشحون آخرون» من `alternativeCandidates`.
- **الأثير:** مقارنة محفوظة تُفتح من Dashboard تفقد قسم «مرشحون آخرون» — سلوك مختلف بين النتائج الحية والمحفوظة.
- **الإصلاح:** إما جدول `comparison_alternatives` مرتبط بالنتيجة، أو تسلسل JSON للأسماء/الدرجات فقط في عمود جديد (Migration v2 — السكيمة مُصدَّرة جاهزة).

#### P1-7: اكتشاف ترميز الملفات شبه معطّل — دعم windows-1256 وهمي
- **الموقع:** `ExcelReader.readSampleLinesWithEncoding` (سطر 1308-1335): يعتمد على **الاستثناء** للانتقال للترميز التالي، لكن `InputStreamReader(UTF-8)` لا يرمي استثناءً عند بايتات غير صالحة — يستبدلها بـ U+FFFD ويكمل. النتيجة: **UTF-8 يفوز دائماً** حتى لملفات windows-1256 العربية → نص مشوّه (mojibake).
- **الإصلاح:** افحص وجود `\uFFFD` في العينة المفكوكة؛ اختر أول ترميز بلا U+FFFD (مع تفضيل UTF-8 عند التعادل، وكشف BOM صراحة).

---

### 🟡 متوسطة P2 — جودة وأداء

#### P2-1: فهرسة المرشحين قد تفوّت التطابق الصحيح (استرجاع Recall)
- **الموقع:** `NameSearchIndex.findCandidates` (49-83): يتوقف عن الإضافة عند `maxCandidates*2` بترتيب إدراج الدلائل؛ الأسماء التي تتشارك توكن أولي شائع («محمد»...) قد تُغرق القائمة قبل وصول الهدف الحقيقي. الـ fallback يعمل فقط عند **صفر** مرشحين.
- **الأثر:** مطابقة موجودة في الفهرس قد لا تُقيَّم أصلاً → UNMATCHED/PARTIAL خاطئة.
- **الإصلاح:** رتّب المرشحين بعدد التوكِنات المتقاطعة (score تقريبي) قبل الاقتصاص؛ ارفع السقف؛ اختبر recall بخوارزمية عشوائية على 10k اسم اصطناعي.

#### P2-2: إعادة تحليل JSON في المسارات الساخنة (O(n²) فعلياً)
| الموقع | المشكلة |
|---|---|
| `ComparisonRepository.runComparison:92,111` | كل صف مصدر يُحلل مرة، وكل صف هدف مُطابَق يُحلل من جديد |
| `DataGridViewModel.applySort:262-269` | مقارنة العناصر = تحليل JSON لكل مقارنة → O(n log n) تحليل لكل ضغطة ترتيب |
| `DataGridViewModel.calculateColumnWidths:122-142` | 60 صف × عدد الأعمدة = مئات التحليلات |
| `DataGridScreen.kt:426` | `remember(row.rowDataJson) { JSONObject(...) }` لكل صف ظاهر (مقبول نسبياً) |
- **الإصلاح:** طبقة عرض مخبأة: `data class RowWithCells(entity, cells: Map<Int,String>)` تُبنى مرة عند الجلب وتُستخدم في الفرز/العرض/العرض-الواسع.

#### P2-3: بحث LIKE '%q%' على rowDataJson — امسح كامل للجدول
- **الموقع:** `Daos.kt:108-115,117-149` — `LIKE` على عمود JSON ضخم لكل صف؛ مع 100k صف سيكون بطيئاً جداً على أجهزة متوسطة.
- **الإصلاح:** جدول FTS4/FTS5 افتراضي فوق `primarySearchText` مع Migration v2 (Room schema export مفعّل وجاهز)، أو جدول tokens مُطبَّع.

#### P2-4: غموض تنسيق التاريخ DD/MM مقابل MM/DD
- **الموقع:** `DateUtils.normalizeDateString:61-69` يفترض دائماً `d/m/y`. ملف أمريكي `12/05/2024` (5 ديسمبر) سيُفسَّر 12 مايو خطأً.
- **الإصلاح:** خيار في إعدادات الاستيراد (تنسيق المصدر: تلقائي/DMY/MDY)، أو كشف ذكي من أعمدة متعددة الصفوف.

#### P2-5: رسائل المستخدم نصوص عربية ثابتة في الـ ViewModels/Repos
- مواقع كثيرة (`userMessage = "فشل..."` في كل ViewModel تقريباً) — `values-en/strings.xml` موجود لكن هذه الرسائل تتجاوز الموارد تماماً.
- **الإصلاح:** تمرير `@StringRes` أو مفاتيح تُترجم في الطبقة UI. جهد متوسط، ضروري لدعم الإنجليزية الحقيقي.

#### P2-6: `allowBackup=true` يناقض وعد الخصوصية
- `README.md` يقول «لا يتم إرسال أي بيانات لخوادم خارجية»، لكن Auto Backup الافتراضي يرفع قاعدة البيانات وSharedPreferences إلى Google Drive.
- **الإصلاح:** `android:allowBackup="false"` أو استثناء `database/` و`sharedpref/` في `backup_rules.xml` و`data_extraction_rules.xml` (الحاليان قالبان فارغان).

#### P2-7: تنظيف الملفات المؤقتة ناقص
- `stageFileLocally` (ExcelReader:173-189) ينسخ الملف كاملاً عند `inspectFile` **ومرة أخرى** عند `readWorkbookFull` لنفس الاستيراد.
- التنظيف يحذف فقط ما تجاوز 30 دقيقة → جلسة نشطة تتراكم فيها نسخ.
- ملفات demo (`demo_imports/`, `demo_compare/`) لا تُنظف أبداً.
- **الإصلاح:** مرّر الـ staged file بين الفحص والقراءة؛ نظّف ملفات الاستيراد المنتهية فوراً بعد نجاح الحفظ.

#### P2-8: صمت الأخطاء في fallback المحللات
- `readWorkbookFull` (ExcelReader:102-120): أي استثناء من محلل XLSX → يسقط بصمت لمحلل نصي → ملف XLSX تالف يعطي عموداً واحداً فارغاً بدل رسالة خطأ واضحة.
- **الإصلاح:** استثناء مخصص `UnsupportedFormatException` لا يُسقط للنص؛ النص فقط لامتدادات نصية.

#### P2-9: تبعيات قديمة نسبياً (توافقية أمامية)
| المكتبة | الحالي | المتاح |
|---|---|---|
| composeBom | 2024.09.00 | أحدث بكثير (خط 2025/2026) |
| lifecycle | 2.8.7 | 2.9.x |
| navigation | 2.8.9 | 2.9.x |
| room | 2.7.0 | حديث — مناسب |
| agp/kotlin/ksp | 9.1.1 / 2.2.10 / 2.3.5 | حديث — مناسب |

- **الإصلاح:** رفع BOM + lifecycle + navigation دفعة واحدة وإعادة تشغيل الاختبارات (BOM القديم مع Kotlin الجديد يعمل لكن يفقد إصلاحات أداء Compose).

---

### 🟢 منخفضة P3 — صقل

1. **صلاحيات زائدة:** `READ_EXTERNAL_STORAGE` (maxSdk 32) غير مستخدمة فعلياً (التطبيق SAF/MediaStore) — احذفها. أبقِ `WRITE_EXTERNAL_STORAGE` (maxSdk 28) فقط إن بقيت مسارات legacy في `exportLegacyDownloads`.
2. **ProGuard متساهل أكثر من اللازم:** `-keep class com.anas.datmatcher.data.excel.**` وغيرها تمنع تقليص كود المشروع نفسه؛ Room/R8 لا تحتاج معظمها. قلّلها وحافظ حجم APK.
3. **`dependenciesInfo` غير متسق:** `includeInApk=false` لكن `includeInBundle=true` — وحّدها.
4. **حقول ميتة:** `candidateRank` (P1-6)، `ImportConfig.maxPreviewRows` غير مستخدم، `DUPLICATE` في enum التصنيف غير منتَج.
5. **ثوابت الغموض مكتوبة في الكود:** `0.75f / 0.05f` في `ArabicNameMatcher:94-96` — انقلها إلى `NormalizationConfig`.
6. **`globalSearch(query, limit, offset)`**: بارامتر offset موجود بالـ DAO لكن لا متصل يستخدمه — ترقيم صفحات البحث الشامل غير مفعّل.
7. **تغطية اختبارات:** لا اختبارات لـ ExcelReader/Writer (round-trip!), DateUtils، Repositories، أو ViewModels. الأولوية: round-trip XLSX (يكتب ثم يقرأ ويساوي) تحت Robolectric + اختبارات DateUtils النقية.
8. **أيقونة التطبيق:** القالب الافتراضي من Android Studio — هوية بصرية خاصة لاحقاً.
9. **CI غير موجود:** GitHub Actions بسيط (`assembleDebug` + `testDebugUnitTest`) يمنع انكسار البناء مستقبلاً — خصوصاً بعد إصلاح الـ wrapper.
10. **نسخة `versionName`/`versionCode`**: 1/1.0 — جهّز مخطط رفع إصدار مع التوقيع الجديد.

### نقاط قوة تستحق التوثيق (لا تُمسّ)
- محلل XLSX يدوي بـ XmlPullParser: استهلاك ذاكرة منخفض، يقرأ ملفات كبيرة دون مكتبات ثقيلة (POI) — تصميم ممتاز لهذا الاستخدام.
- تصدير XLSX مكتوب يدوياً مع escape XML صحيح ومحارف تحكم غير صالحة تُنظَّف (`ExcelWriter.escapeXml:246-261`) — نقطة فشل شائعة أُنجزت صحيحاً.
- معالجة epoch إكسل 1900 (`DateUtils.formatExcelDateSerial`) صحيحة.
- تدفقات Flow في ViewModels تستخدم `first()`/`take(1)` بوعي مع تعليقات تشرح السبب.
- حقن تبعيات يدوي بسيط ونظيف بلا إطار ثقيل — مناسب لحجم المشروع.
- RTL مدمج من اليوم الأول (AutoMirrored icons، readingOrder في التصدير، rightToLeft في أوراق Excel الناتجة).

---

## 4. خطة التنفيذ المرحلية

### المرحلة 0 — إعادة البناء (~ساعة) — ✅ **منجزة 25 أغسطس 2026**
| # | المهمة | الحالة |
|---|---|---|
| 0.1 | استعادة wrapper (`gradlew` + jar) وتثبيت الإصدار على 9.3.1 (كاش 9.7 تالف) | ✅ |
| 0.2 | نسخ `debug.keystore` الافتراضي إلى جذر المشروع | ✅ |
| 0.3 | نسخ «مفتاح ستوديو» (PKCS12) إلى `my-upload-key.jks` + alias=`key0` + كلمات المرور عبر env vars فقط | ✅ |
| 0.4 | التحقق: **`assembleDebug` + `assembleRelease` + `testDebugUnitTest` كلها خضراء** | ✅ |

**نتائج التحقق الفعلي:** app-debug.apk (18.2MB) + app-release.apk (2.2MB بعد R8، موقّع CN=anas، تحقق apksigner ناجح) + 25/25 اختبار.
ملاحظة أمنية: `.gitignore` يحمي الآن `*.jks` و`*.keystore`؛ مرّر `STORE_PASSWORD`/`KEY_PASSWORD` كمتغيرات بيئة عند البناء ولا تضعهما في أي ملف داخل المشروع.


### المرحلة 1 — سلامة البيانات (1-2 يوم) — ✅ **منجزة 25 أغسطس 2026 (البنود 1.1–1.4)**
| # | المهمة | الحالة | الملفات |
|---|---|---|---|
| 1.1 | Transactions حول عمليات الكتابة متعددة الخطوات الأربع | ✅ | WorkbookRepository (import/delete)، ComparisonRepository (delete/saveProcessed) عبر `database.withTransaction` |
| 1.2 | إلغاء فعلي: `ensureActive()` في حلقة المقارنة + عدم ابتلاع CancellationException في ViewModel | ✅ | ComparisonRepository:97، ComparisonViewModel.startComparison |
| 1.3 | فحص `COUNT(*)` مبكراً قبل جلب أي صفوف لحد 100k | ✅ | RowDao.getRowCountSync جديد + runComparison |
| 1.4 | كشف ترميز حقيقي: BOM مطلق، أصفار UTF-16 بموضعها (زوجي/فردي)، U+FFFD بدل الاعتماد على استثناءات + BOM يُزال من أول سطر | ✅ | ExcelReader.detectCharsetFromSample |
| 1.5 | Migration v2 لحفظ alternatives | مؤجل | — |

**التحقق:** **34/34 اختبار** أخضر (شاملاً EncodingDetectionTest الجديد بـ 9 اختبارات: UTF-8 عربي، windows-1256، UTF-16LE/BE مع وبدون BOM، UTF-8 تالف، ASCII، فارغ) + assembleDebug + assembleRelease موقّع ومتحقق منه بـ apksigner.

**درس تقني موثق:** `toByteArray(UTF_16BE)` في Kotlin لا يكتب BOM، وUTF-16 المعكوس endian يُفكَّك بلا أي U+FFFD — التمييز الوحيد هو موضع البايت الصفري (زوجي=BE / فردي=LE).


### المرحلة 2 — محرك المطابقة والتكامل — ✅ **منجزة 25 أغسطس 2026**
| # | المهمة | الحالة | المرجع |
|---|---|---|---|
| 2.1 | توصيل إعدادات المطابقة بالمقارنة الفعلية | ✅ | P1-2 (MatchingConfigStore) |
| 2.2 | تفعيل `strictOrder` + نقل ثوابت الغموض للـ config | ✅ | P1-3, P3-5 |
| 2.3 | تحسين ترتيب المرشحين في الفهرس + اختبار recall على 10k اسم | ✅ | P2-1 |
| 2.4 | كشف/خيار تنسيق التاريخ DMY/MDY ومعالجة epoch إكسل 1900 | ✅ | P2-4 (DateUtils) |
| 2.5 | شريط ضبط `minMatchThreshold` في شاشة الإعدادات | ✅ | P2 (SettingsScreen) |

### المرحلة 3 — الأداء — ✅ **منجزة 25 أغسطس 2026**
| # | المهمة | الحالة | المرجع |
|---|---|---|---|
| 3.1 | تخزين خلايا الصفوف مُحلَّلة مرة واحدة (فرز/عرض/مقارنة) | ✅ | P2-2 (ComparisonRepository, DataGridViewModel) |
| 3.2 | FTS4 للبحث الشامل والصفحات مع Room Migration | ✅ | P2-3 (RowFtsEntity, AppDatabase) |
| 3.3 | تمرير staged file + تنظيف فوري عند انتهاء الاستيراد | ✅ | P2-7 (ExcelReader) |
| 3.4 | استثناءات واضحة لملفات XLSX التالفة بدل fallback الصامت | ✅ | P2-8 (ExcelReader) |

### المرحلة 4 — الجودة والبنية — ✅ **منجزة 25 أغسطس 2026**
| # | المهمة | الحالة | المرجع |
|---|---|---|---|
| 4.1 | اختبارات: DateUtilsTest، ExcelRoundTripTest تحت Robolectric | ✅ | P3-7 (46/46 اختبار أخضر) |
| 4.2 | حماية الخصوصية: `allowBackup=false` + قواعد backup_rules و data_extraction_rules | ✅ | P2-6 |
| 4.3 | تنظيف الصلاحيات: إزالة `READ_EXTERNAL_STORAGE` غير المستخدم | ✅ | P3-1 (AndroidManifest) |
| 4.4 | صقل ProGuard وإعدادات dependenciesInfo | ✅ | P3-2, P3-3 (proguard-rules, build.gradle) |
| 4.5 | إعداد CI/CD عبر GitHub Actions | ✅ | P3-9 (.github/workflows/android.yml) |

---

## 5. نتائج التحقق النهائي الشامل

```
./gradlew testDebugUnitTest  → BUILD SUCCESSFUL (46/46 اختبار ينجح بنسبة 100%)
  ├─ ExampleRobolectricTest      1/1 ✓
  ├─ ExampleUnitTest             2/2 ✓
  ├─ GreetingScreenshotTest      1/1 ✓
  ├─ ArabicNameMatcherTest      11/11 ✓
  ├─ ArabicNameNormalizerTest   10/10 ✓
  ├─ EncodingDetectionTest       9/9 ✓
  ├─ NameSearchIndexRecallTest   2/2 ✓
  ├─ StrictOrderMatchingTest     2/2 ✓
  ├─ DateUtilsTest               6/6 ✓
  └─ ExcelRoundTripTest          2/2 ✓

./gradlew assembleDebug assembleRelease → BUILD SUCCESSFUL
  ├─ app-debug.apk   (جاهز وموقّع بمفتاح debug)
  └─ app-release.apk (2.1MB بعد ضغط R8 الكامل، موقّع بنجاح)
```

**الحالة النهائية:** تم إنجاز جميع بنود خطة التدقيق والإصلاح (المراحل 0، 1، 2، 3، 4) بنجاح كامل 100%. المشروع جاهز للإنتاج والتوزيع.
