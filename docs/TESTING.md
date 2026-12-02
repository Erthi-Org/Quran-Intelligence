# الاختبارات وإعادة إنتاج الأدلة

شغّل البناء باستخدام JDK 17 وSDK 36 وBuild Tools 35.0.0.

```shell
./gradlew --dependency-verification strict -I tools/runtime-inventory.init.gradle \
  :core:test :app:lintDebug :app:assembleDebug :app:assembleRelease \
  :app:assembleDebugAndroidTest :app:runtimeInventory
./gradlew --dependency-verification strict :app:connectedDebugAndroidTest
```

| الفحص | التنفيذ |
|---|---|
| النص والأعداد | `CorpusTest` و`tools/audit_corpus.py`. حمّل نسخة الناشر إلى ملف خارج المصدر ثم قارنها بحزم Android. |
| قاعدة البيانات | `QuranDatabaseTest` يفحص الإنشاء، مقارنة السجلات والفهرس، التكرار الآمن، ارتداد معاملة مُلغاة ثم إعادة الفتح والمحافظة على المحفوظات. |
| التفاعل | `ReaderFlowTest` يفحص الفهرس والبحث واختيار المرجع والنسخ والحفظ. |
| الخصوصية | `PrivacyFlowTest` يفحص تبديل المظهر ووضع البحث وإعادة إنشاء النشاط، وحذف البيانات، وتصدير UTF-8 بطلبَي CreateDocument واستجابة تجريبية إلى MediaStore الفعلي، وفشل URI غير متاح. يُسجل نطاق تسليم الاستجابة في الأدلة. |
| الوصول | `ReaderAccessibilityTest` يفحص عناوين السورة والآية والتركيز ولوحة المفاتيح ورسالة الخطأ. راجع TalkBack وSwitch Access فعليًا بالإضافة إلى الاختبارات الآلية. |
| الخصائص المرئية | الهاتف والتابلت مستقلان. سجّل الاتجاه والحجم والكثافة وحجم الخط مع الصور. |
| سلسلة التوريد | افحص SHA للملفات، أذونات الحزم، ملف Gradle Wrapper، تاريخ Git بقواعد Gitleaks، وإعلانات تراخيص POM. |

أعد فتح إصدار مرجعي في محاكي اختبار ثم حدّث بتوقيع Debug نفسه عبر `pm install -r` وافحص بقاء حالة المستخدم. احتفظ برقم مخطط Room عبر التحديث. لا تُستبدل اختبارات الوصول البشري بأوصاف Compose. تُفصّل البيئة والنتائج المحلية والقيود في [مصفوفة القبول](../ACCEPTANCE.md).
