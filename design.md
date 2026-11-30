# NetAgent — Design System v2.0
## وثيقة الهوية البصرية (Design Identity Contract)

> هذه الوثيقة هي **العقد التصميمي** لـ NetAgent. كل شاشة أو مكوّن جديد يجب أن يلتزم بها حرفياً؛ أي تعديل على القيم أدناه يتطلب تحديث هذه الوثيقة أولاً ثم الكود. الهدف: هوية واحدة ثابتة عبر كل التحديثات والمطورين.

---

## 1. الهوية (Brand)

| العنصر | القيمة |
|---|---|
| الاسم | **NetAgent** — وكيل الشبكة الذكي |
| الشعار المفهومي | عُقد شبكة متصلة + شرارة ذكاء (launcher الحالي) |
| الفكرة | «غرفة عمليات ليلية»: سطح داكن عميق، إشارة تركوازية حيّة، تحذيرات كهرمانية |
| الشخصية | احترافي، هادئ، تقني، عربي أولاً (RTL) |
| الموديلان | **Midnight Signal** (داكن، الافتراضي) و **Daylight Ops** (فاتح) |

## 2. لوحة الألوان (Color Tokens)

كل token له قيمتان: D (Midnight/داكن) و L (Daylight/فاتح). تُعرَّف مرة واحدة في `ui/theme/Theme.kt` ولا تُكتب hex في أي مكان آخر.

| Token | D (داكن) | L (فاتح) | الاستخدام |
|---|---|---|---|
| `background` | `#0B1220` | `#F2F5FA` | خلفية الشاشات |
| `surface` | `#111A2C` | `#FFFFFF` | البطاقات الأساسية |
| `surfaceVariant` | `#18243A` | `#E7ECF4` | البطاقات الداخلية/الأقسام |
| `surfaceHigh` | `#1F2E4A` | `#DCE4F0` | حقول الكود، البلوكات |
| `outline` | `#33415C` | `#9AA8BF` | الحدود |
| `onBackground / onSurface` | `#E8EEF8` | `#101B30` | النص الأساسي |
| `onSurfaceVariant` | `#8CA3C3` | `#5B6B85` | النص الثانوي |
| `primary` | `#2DD4BF` | `#0D9488` | الإجراء الرئيسي، نجاح الوكيل |
| `onPrimary` | `#03231F` | `#FFFFFF` | نص فوق primary |
| `primaryContainer` | `#0E4A43` | `#B7F1E9` | خلفيات التأكيد |
| `secondary` | `#38BDF8` | `#0369A1` | المعلومات/قرار RETRY |
| `secondaryContainer` | `#123A55` | `#D6ECFA` | خلفيات معلوماتية |
| `tertiary` | `#FBBF24` | `#B45309` | تحذير، محاولة قيد الانتظار |
| `error` | `#FB7185` | `#BE123C` | فشل، حذف |
| `success` | `#34D399` | `#059669` | نجاح مؤكد (chip/badge) |

**قواعد التباين:** نص فوق `surface` دائماً `onSurface`؛ لا نص أبيض فوق أسطح فاتحة؛ chips تُبنى بلون النغمة بشفافية 14% للخلفية واللون كامل التشبع للنص.

## 3. الطباعة (Typography)

خط النظام الافتراضي (Roboto/Cairo حسب الجهاز) — لا حزم خطوط خارجية (حجم APK أولاً). Monospace (`FontFamily.Monospace`) لكل نص تقني: cURL، JSON، JS، الترويسات، الكود.

| الدور | Scale | وزن |
|---|---|---|
| شاشة/TopBar | `titleLarge` | Bold |
| عنوان قسم/بطاقة | `titleMedium` | Bold |
| نص أساسي | `bodyMedium` | Regular |
| نص ثانوي/تلميح | `bodySmall` / `labelSmall` | Regular |
| Chip/Badge | `labelSmall` | SemiBold |
| كود | `bodySmall` mono | Regular |

## 4. الشبكة والمسافات (4dp Grid)

`2, 4, 8, 12, 16, 20, 24, 32` فقط. حشوة الشاشة الأفقية `16dp`. تباعد البطاقات `12dp`. تباعد العناصر داخل القسم `10dp`. حشوة البطاقة `16dp`.

## 5. الأنصاف والارتفاعات (Shape & Elevation)

| العنصر | Radius |
|---|---|
| بطاقة خارجية | `18dp` |
| بطاقة قسم/داخلية | `14dp` |
| CodeBlock / حقول تقنية | `10dp` |
| Chip / Badge | `50%` (pill) |
| زر عائم FAB | `16dp` |

الارتفاع: بطاقات خارجية `elevation 2dp` فقط؛ لا ظلال على الأسطح الداخلية — التمايز باللون (`surfaceVariant`). ممنوع `elevation > 4dp`.

## 6. مكوّنات الواجهة (Component Specs)

كلها معرّفة في `ui/components/Components.kt` — يُستعمل ولا يُعاد اختراعه:

1. **SectionCard(title, subtitle?, content)** — حاوية قسم: `surfaceVariant`، radius 14، عنوان `titleMedium` + شرح `bodySmall` بلون `onSurfaceVariant`.
2. **StatusChip(text, tone)** — pill بلغة 5 نغمات: `SUCCESS / ERROR / WARN / INFO / NEUTRAL` (جدول التخصيص في §7). لا يتجاوز 3 chips في سطر واحد.
3. **CodeBlock(text, maxLines)** — monospace، **LTR قسرياً** داخل RTL، خلفية `surface`، اختيار نص مفعّل (SelectionContainer).
4. **TechField(label, value…)** — حقل تقني: تسمية عربية فوق حقل LTR mono.
5. **NumberStepper(label, value, range)** −/+ بخط Bold حول قيمة بعرض ثابت؛ للأرقام الصغيرة فقط (ميزانيات، مهلات).
6. **ToggleRow(label, checked)** — صف كامل: النص يمين، المفتاح أقصى اليسار (RTL).
7. **CheckLine(label, passed)** — ✔/✘ بلون النتيجة + النص؛ سطر مطابقة معيار.
8. **EmptyState(icon, title, message)** — دائرة `surfaceVariant` 72dp + عنوان + شرح مركزي.
9. **KeyValueRow(key, value, onRemove)** — محرر ترويسات (key/value mono LTR + زر حذف).
10. **MissionCard** — بطاقة مهمة: سطر الاسم `titleMedium` + StatusChip حالة؛ صف chips إحصائية (أهداف/نتائج/محاولات)؛ سطر آخر تشغيل `bodySmall`؛ صف أزرار: تشغيل FilledTonal ممتد + أيقونات (تعديل/سجلات/حذف).
11. **LabStepCard** — خطوة في مختبر البرمجة: رقم/أيقونة حالة (دائرة 28dp) + عنوان + تفاصيل `bodySmall` + ختم زمني؛ حالة قيد التنفيذ = دائرة دوارّة 16dp.
12. **DevBadge** — شارة «وكيل» صغيرة للمحتوى الذي أنتجه الوكيل (الفهم/الكود): حد `primary` 1dp + نص `primary`.

## 7. خريطة النغمات (Tone Mapping) — ثابتة عبر التطبيق

| الحالة | Tone |
|---|---|
| SUCCESS (نجاح، نتيجة ناجحة) | `SUCCESS` |
| FAILED / CANCELLED / حذف | `ERROR` |
| PARTIAL / انتظار / LOCAL_FALLBACK | `WARN` |
| RUNNING / RETRY / معلومات | `INFO` |
| محايد (أعداد، عناوين عادية) | `NEUTRAL` |
| HTTP 2xx / 3xx / 4xx / 5xx | SUCCESS / INFO / WARN / ERROR |
| قرار الوكيل SUCCESS/RETRY/FAIL | SUCCESS / INFO / ERROR |

## 8. RTL وقواعد الاتجاه

- التطبيق عربي أولاً: `LocalLayoutDirection = Rtl` على جذر الثيم.
- **كل** نص تقني (URL، JSON، JS، cURL، headers، logs أصلية) يُعرض داخل `CompositionLocalProvider(LocalLayoutDirection provides Ltr)`.
- الأرقام والوحدات (HTTP 200، 1.8x، 2000ms) داخل نصوص عربية تُكتب عادية بدون تضمين رموز تحكم اتجاه.

## 9. الحركة (Motion)

- توسّع/انكماش البطاقات (تفاصيل السجل): `animateContentSize()` الافتراضي.
- لا أنيميشن مخصصة مكلفة؛ لا Lottie. الانتقالات عبر Navigation الافتراضية.
- مؤشر تقدم: `CircularProgressIndicator(16dp, stroke 2dp)` مضمّن داخل chips الحالة فقط.

## 10. المخططات المرجعية للشاشات (Blueprints)

1. **الرئيسية (Dashboard)** — شريط علوي: الاسم + الشعار النصي، صف إحصاءات عام (مهام/تشغيلات/نجاح)؛ قائمة MissionCard؛ FAB «مهمة جديدة» يفتح المختبر.
2. **المختبر (Agent Lab)** — قلب التطبيق: قسم «المصدر» (cURL + الأرقام + وصف النجاح الاختياري)؛ زر «برمجة عبر الوكيل» رئيسي؛ ثم مسار تطوير رأسي LabStepCard (تحليل → كتابة الكود → فحص → اختبار حي → إصلاحات)؛ ثم بطاقة الناتج: DevBadge «فهم الوكيل» + CodeBlock الكود + chips المعايير المكتشفة + أزرار (حفظ المهمة / حفظ وتشغيل).
3. **تفاصيل المهمة** — فهم الوكيل، الكود (عرض/تعديل/إعادة برمجة)، الأهداف، المعايير، الميزانية والتحكم، أزرار تشغيل/إيقاف.
4. **السجلات** — قائمة تشغيلات ← تفاصيل محاولات قابلة للتوسّع (قرار الوكيل، التعديلات، الطلب/الاستجابة mono، أخطاء الكود، ترقيعات حية).
5. **الإعدادات** — أقسام: النموذج والمفتاح، البروكسيات، قائمة User-Agent، المظهر (الوضع الداكن/الفاتح/النظام)، التشغيل، السجلات، عن التطبيق.

## 11. قواعد «افعل / لا تفعل»

- ✔ استعمل توكنات §2 فقط — لا hex جديد في الشاشات أبداً.
- ✔ كود تقني دائماً mono + LTR.
- ✔ زر واحد أساسي (primary) لكل شاشة؛ البقية FilledTonal/Outlined/Text.
- ✔ رسائل الحالة مختصرة (≤ 3 كلمات في chips؛ الجمل الكاملة في النص الثانوي).
- ✘ لا إطارات/حواف ثقيلة، لا تدرجات لونية غير محددة، لا ظلال > 4dp.
- ✘ لا BottomSheet معقّد — الحوارات `AlertDialog` فقط.
- ✘ لا نص عربي داخل mono blocks والعكس.

## 12. سجل التغييرات على الهوية

- **v2.0.0 (2026-11-30):** تأسيس الوثيقة؛ إضافة token `surfaceHigh`؛ إضافة LabStepCard وDevBadge؛ تثبيت وضعي Midnight/Daylight مع اختيار المستخدم (داكن/فاتح/النظام)؛ إلزام توحيد chips النغمات.
