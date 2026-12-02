# إرثي — ذكاء القرآن الكريم

تطبيق Android عربي لقراءة القرآن والبحث فيه وحساب إحصاءاته محليًا. يتبع المشروع [Erthi-Org](https://github.com/Erthi-Org/Quran-Intelligence).

يتضمن الإصدار التطويري فهرس السور، القارئ، البحث الحرفي والمطبّع، الإحصاءات، المقارنات، المحفوظات والمظهر وحجم خط القارئ. الجذور والتحليل الصرفي مؤجلان إلى حين اعتماد بيانات صرفية مراجَعة. يعمل التطبيق دون تسجيل دخول أو صلاحية الإنترنت.

## البناء والاختبار

يتطلب JDK 17 وAndroid SDK Platform 36 وBuild Tools 35.0.0. يدعم Android 8.0 فأحدث (API 26)، ويستهدف API 36.

```sh
./gradlew :core:test :app:lintDebug :app:assembleDebug :app:assembleDebugAndroidTest
./gradlew :app:connectedDebugAndroidTest
```

يُشغّل الأمر الثاني على محاكي أو جهاز Android موصول. حزمة الاختبار الداخلية في `app/build/outputs/apk/debug/app-debug.apk`. يحتفظ Room بمخطط الإصدار الأول في `app/schemas/`.

## المصادر والخصوصية

- النص هو Tanzil Uthmani 1.1. يحتفظ التطبيق بالملف المنشور حرفيًا وإشعار الناشر وشروطه. توثيق الترقيم والبصمات وقواعد البحث والعد في [QURAN_DATA.md](docs/QURAN_DATA.md).
- الخط Amiri 1.003 مرخّص وفق SIL OFL 1.1. إشعاره مضمّن في `app/src/main/assets/licenses/`. [إصدار Amiri الأصلي](https://github.com/aliftype/amiri/releases/tag/1.003)
- المحفوظات في Room والتفضيلات في DataStore. التصدير كتابة صريحة إلى جهة يختارها المستخدم عبر أداة النظام، والنسخ الاحتياطي لمنصة Android معطّل.
- ترخيص شيفرة المشروع وإذن توزيعها بانتظار قرار مالك المشروع. تسري تراخيص الموارد المضمنة على كل مورد حسب إشعاره.

[مخطط المنتج](docs/PRODUCT_BLUEPRINT.md) · [مصفوفة القبول](ACCEPTANCE.md) · [سجل التغييرات](CHANGELOG.md)
