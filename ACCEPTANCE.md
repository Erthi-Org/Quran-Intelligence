# مصفوفة قبول إرثي 0.1.0-dev.3

المرجع الأول للدفعة هو `ad17121a53276ae05ec10bbe37a97ffa2a14d303`، مع تقرير سابق بحالة ٧/١٠. ارتفعت نتيجة مرشح 0.1.0-dev.3 من ٨/١٠ إلى ٩/١٠ بعد نجاح وظائف GitHub Actions الثلاث على SHA المرشح. بقي `MVP-08` بحالة PARTIAL. [أدلة المرشح](docs/RELEASE_READINESS.md)

يعرّف `VERIFIED` نجاح تعريف القبول بالكامل. تُستخدم كذلك حالات NOT STARTED وPARTIAL وFAILED وBLOCKED.

تعرض الصفوف تعريف القبول والبيئة وSHA الأدلة. يوضح فهرس الأدلة موضع الحزم وتقارير الاختبارات. [فهرس الأدلة](docs/evidence/README.md)

| ID ومتطلب | التنفيذ وتعريف القبول | أمر الاختبار والبيئة | الدليل وSHA | الحالة والمتبقي |
|---|---|---|---|---|
| MVP-01 Build and Launch | تثبيت Debug وفتح الرئيسية، وبناء Release غير الموقّع | Gradle :app:assembleDebug :app:assembleRelease وAndroid API 29 | [بصمات الحزم](docs/evidence/dev2/apks.sha256) · c18aae4 | VERIFIED · ثُبتت الحزمة النهائية على التابلت واجتاز تشغيلها إعادة اختبار القارئ والفهرس |
| MVP-02 Verified Quran Corpus | مطابقة الأصل وملفَي APK وترتيب السجلات والأسماء والمحتوى بعد Room | :core:test وaudit_corpus.py وQuranDatabaseTest | [تدقيق البايتات والعد](docs/evidence/dev2/corpus-results.json) و[مقارنة نص Room وفهرسه](docs/evidence/dev2/tablet-instrumentation.txt) · d00cde6 | VERIFIED |
| MVP-03 Surah Index | التصفية بالاسم والرقم وفتح المرجع | ReaderFlowTest · Android API 29 | [الهاتف](docs/evidence/dev2/phone-instrumentation-initial.txt) و[المرشح النهائي على التابلت](docs/evidence/dev2/tablet-final-instrumentation.txt) · d00cde6 وc18aae4 | VERIFIED |
| MVP-04 Ayah Reader | فتح المرجع، الانتقال، النسخ بالمرجع والإسناد، وسياسة البسملة | ReaderFlowTest و:core:test · API 29 وJVM | [الهاتف](docs/evidence/dev2/phone-instrumentation-initial.txt) و[المرشح النهائي على التابلت](docs/evidence/dev2/tablet-final-instrumentation.txt) · d00cde6 وc18aae4 | VERIFIED |
| MVP-05 Quran Search | مطابقة حرفية ومطبّعة وعبارات وإزاحات وانتقال إلى الآية | :core:test وReaderFlowTest · JVM وAPI 29 | [اختبارات المحرك](core/src/test/kotlin/org/erthi/quran/core/CorpusTest.kt) و[البحث والانتقال على الهاتف](docs/evidence/dev2/phone-instrumentation-initial.txt) · d00cde6 | VERIFIED |
| MVP-06 Statistics and Counting | إعادة إنتاج الأعداد لحالات الكتابة العربية والآيات القصيرة والطويلة والافتتاحيات | :core:test وaudit_corpus.py · JVM وPython | [العدّ المستقل](docs/evidence/dev2/corpus-results.json) · d00cde6 | VERIFIED |
| MVP-07 Bookmarks and Settings | استعادة المحفوظات بعد إعادة فتح Room وتحديث الحزمة، وحفظ التفضيلات واستعادتها بعد إعادة إنشاء النشاط وعملية التطبيق | QuranDatabaseTest وPrivacyFlowTest وpm install -r · API 29 | [الخصوصية والتفضيلات](docs/evidence/dev2/phone-privacy-instrumentation.txt) و[بعد التحديث](docs/evidence/dev2/phone-after-upgrade.txt) · d00cde6 | VERIFIED · ملف Room بقي مطابقًا؛ التثبيت v1 لم يتضمن ملف تفضيلات محفوظًا لاختبار نقله. [دوام الإعدادات بعد إعادة تشغيل العملية](docs/evidence/dev2/phone-preferences-cold-reopen.txt) · [استعادة تفضيلات فاسدة](docs/evidence/dev2/preferences-corruption.txt) |
| MVP-08 Accessibility and RTL | لوحة المفاتيح وعناوين القراءة والتباين وRTL وحجما الشاشة وTalkBack وSwitch Access عند توفره | ReaderAccessibilityTest وفحص مرئي فعلي · API 29 | [Tab وEnter على المرشح النهائي](docs/evidence/dev2/tablet-final-instrumentation.txt) و[التباين](docs/evidence/dev2/contrast.tsv) و[التابلت عموديًا](docs/evidence/dev2/tablet-portrait-detail.png) و[أفقيًا مع خط ١٤٠٪](docs/evidence/dev2/tablet-landscape-large.png) · c18aae4 وd00cde6 | PARTIAL · جُرّبت أحداث فأرة افتراضية لفتح الفهرس والآية واسترجاعها من المحفوظات عند ٢٠٠٪. يتضمن سجل التأهيل حالة الرحلات على خدمات الوصول والأجهزة الفعلية. [نتائج MVP-08](docs/evidence/mvp08-dev3.md) |
| MVP-09 Privacy and Local Storage | أذونات ضيقة وتحقق سلوكي للتخزين والتصدير والفشل وحذف التفضيلات والمحفوظات | check_apk_permissions.sh وPrivacyFlowTest · APK وAPI 29 | [الأذونات](docs/evidence/dev2/permissions.txt) و[سلوك الحفظ والتصدير والحذف](docs/evidence/dev2/phone-privacy-instrumentation.txt) · d00cde6 | VERIFIED · استجابة منتقي الملفات التجريبية كتبت إلى MediaStore الحقيقي؛ اختبر مسار النجاح والكتابة الفاشلة، وبقيت عدادات UID صفرًا [قبل الاختبار وبعده](docs/evidence/dev2/phone-privacy-traffic.txt)، وحفظ [منتقي Android الفعلي](docs/evidence/dev2/phone-saf-chooser.png) [تقرير UTF-8](docs/evidence/dev2/saf-comparison-output.txt) |
| MVP-10 CI, Security and Provenance | بصمات وتبعيات وتراخيص وأسرار وسير عمل ناجح على SHA النهائي | GitHub Actions مع JDK 17 وGradle strict وLint وGitleaks وOSV وAndroid | `c8572a5507109866c26923b7c4e64fd9e86856e3` · [التشغيل](https://github.com/Erthi-Org/Quran-Intelligence/actions/runs/47215557934) · [الحزم](https://github.com/Erthi-Org/Quran-Intelligence/actions/runs/47215557934/artifacts/15780246182) | VERIFIED · نجحت وظيفة البناء والأمن وسلامة النص، وستة اختبارات Android على كل من هاتف API 29 وتابلت API 36. |

## قرارات الإصدار

تتوفر حزمتا الفحص المحلي. يتطلب قرار MVP ENGINEERING GO إتمام القبول وتشغيل GitHub Actions للـSHA النهائي. **PUBLIC RELEASE — NO-GO** إلى حين اعتماد التصميم والخصوصية والتراخيص وتوقيع التوزيع وبيانات المتجر وموافقة المالك على النشر.

## قبول التلاوة في 0.1.0-dev.4

يخص رقم ٩/١٠ أساس 0.1.0-dev.3. تبقى التلاوة في مصفوفة مستقلة وتُراجع آثارها على الخصوصية والوصول في المرشح الجديد.

| المتطلب | الدليل المطلوب |
|---|---|
| REC-01 حقوق المصدر وصحة المرجع | مادة ذات إذن صريح وتغطية مرتبطة بترقيم النص، وتصنيف مستقل للمرتل والمجود. [سجل الملفات الفعلي](docs/RECITATION_SOURCES.md) |
| REC-02 تشغيل Android | اختبار آية واحدة، والتسلسل إلى نهاية السورة، والسورة الكاملة وتبديل الاختيار والخطأ وإعادة المحاولة. يبدأ الاختبار الداخلي بملف الفاتحة المجودة المضمّن. [خطة التشغيل](docs/TESTING.md) |
| REC-03 الخصوصية والتنزيل | إثبات استقلال المصحف والبحث، وقياس حركة بيانات التطبيق عند فتح الكتالوج، وتشغيل ملف كامل متحقق منه دون اتصال. [سياسة الخصوصية](docs/PRIVACY.md) |
| REC-04 الوصول الميداني | اختيار قارئ وأوامر التلاوة باستخدام TalkBack وصوت عربي وSwitch Access. **بانتظار تحقق ميداني**. |


## تعديلات المالك · 0.1.0-dev.5

| المعيار | اختبار القبول |
|---|---|
| OWNER-01 الكلمات والجذور | يعيد `MorphologyTest` التحقق من البصمة والمواضع وحالات التشكيل وتعدد الجذور وغيابها، ويتحقق `StudyFlowTest` من فتح المرجع نفسه من الفهرس. |
| OWNER-02 التلاوة الموسعة | تحقق الفهرس من ١١٤ سورة لكل قارئ، وتثبت اختبارات Android الاختيار والموافقة، ويسجل فحص HTTPS المباشر نتائج التشغيل خارج اختبارات الواجهة. يبقى التنزيل عبر المؤسسة معلقًا. [سجل الحقوق والتغطية](docs/RECITATION_SOURCES.md) |
| OWNER-03 الإحصاءات | تظهر الإجماليات وأوضاع السور وتكرار كلمة في بداية الشاشة. يستمر إسناد النص وشرح العد في صفحة المصدر. يفحص `OwnerUiFlowTest` ترتيب الشاشة، وتعيد اختبارات Kotlin وتدقيق Tanzil إنتاج الأرقام. |
| OWNER-04 عنّا والتواصل | تعرض صفحة «عنّا» النسخة المثبّتة والموقع الرسمي والمستودع وبريد المنظمة المنشور. يختبر `OwnerUiFlowTest` النوع وكتابة الرسالة ومراجعتها والعودة إلى التحرير. تُفتح مسودة البريد بطلب صريح ويكتمل الإرسال في تطبيق البريد. |
| OWNER-05 كثافة الرئيسية | تظهر اختصارات البحث والإحصاءات والكلمات والجذور والمقارنات دون تمرير على هاتف 540×1080 px بكثافة 220 dpi وخط 100٪. يحفظ التخطيط قابلية التمرير عند الحاجة. |
| OWNER-06 زاد المسلم | فهرس تفسير عربي كامل، وثلاث روايات قدسية كاملة وأربعة أذكار. يفحص `StudyFlowTest` التنقل إلى التفسير والعودة وبحث الحديث وإعادة ضبط العدّاد. [بيان المصادر](docs/STUDY_SOURCES.md) |

## دفعة dev.6

| المحور | معيار القبول ودليله |
|---|---|
| البطاقات والمشغّل | بطاقات الأقسام في الوضعين وتبويب LTR اختياري، وشريط صغير يُوسّع مع استثناء حيّز لوحة المفاتيح. يقيس `OwnerUiFlowTest` ظهور إرسال في نموذج التحرير. |
| الأذكار | ٧ صباحًا و٧ مساءً و٧ للنوم و٥ بعد الصلاة. يعمل العدّاد وحفظ الموضع محليًا. يختبر `StudyFlowTest` العودة إلى الموضع وإعادة الضبط. [المصادر](docs/STUDY_SOURCES.md) |
| مكتبة التلاوة | تحقق صلاحية ملفات Wikimedia المثبتة، وتحقق العدد والحجم وحالات Wi-Fi والإلغاء والاستكمال. يقيس `FoundationFlowTest` منع تنزيل تسجيلات المؤسسة ويفحص `RecitationNetworkTest` مكتبة مصرحًا بها على اتصال فعلي. |
| تواصل معنا | الحقول المطلوبة وخلو الطلب من سجلات أو مرفقات واحتفاظه بالمسودة. يفحص اختبار الخادم القبول عبر HTTPS والتسليم إلى صندوق SMTP محلي. تفعيل الإرسال الحي ينتظر وجهة إرثي المعتمدة. [الخدمة](support/README.md) |
