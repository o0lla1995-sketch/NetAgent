# NetAgent — Design System v3.0 «Aurora Ops»
## وثيقة الهوية البصرية (Design Identity Contract)

> هذه الوثيقة هي **العقد التصميمي** لـ NetAgent. كل شاشة أو مكوّن جديد يجب أن يلتزم بها حرفياً؛ أي تعديل على القيم أدناه يتطلب تحديث هذه الوثيقة أولاً ثم الكود. الهدف: هوية واحدة ثابتة عبر كل التحديثات والمطورين.

---

## 1. الهوية (Brand)

| العنصر | القيمة |
|---|---|
| الاسم | **NetAgent** — وكيل الشبكة الذكي |
| الشعار المفهومي | عُقد شبكة متصلة داخل ميدالية بتدرج العلامة (Brand Medallion) |
| الفكرة | «غرفة عمليات قطبية»: سطح داكن عميق بلمسة أورورا (شفق) تركوازية-زرقاء، تدرج للعلامة، وإشارات لونية حيّة |
| الشخصية | احترافي، هندسي، هادئ، عربي أولاً (RTL) |
| الموديلان | **Midnight Aurora** (داكن، الافتراضي) و **Daylight Aurora** (فاتح) |

## 2. لوحة الألوان (Color Tokens)

تُعرَّف مرة واحدة في `ui/theme/Theme.kt` ولا تُكتب hex في أي مكان آخر. كل token له قيمتان: D (داكن) و L (فاتح).

| Token | D (داكن) | L (فاتح) | الاستخدام |
|---|---|---|---|
| `background` | `#060A14` | `#F2F5FA` | خلفية الشاشات |
| `surface` | `#0D1626` | `#FFFFFF` | البطاقات الأساسية |
| `surfaceVariant` | `#142036` | `#E7EDF6` | البطاقات الداخلية/الخلفيات الناعمة |
| `outline` | `#26385C` | `#A8B6CE` | الحدود الفعّالة (حقول مركّزة) |
| `outlineVariant` | `#1A2740` | `#DCE4F0` | حدود البطاقات (hairline 1dp) |
| `onBackground / onSurface` | `#E7EEF9` | `#101B30` | النص الأساسي |
| `onSurfaceVariant` | `#93A7C7` | `#56688A` | النص الثانوي |
| `primary` | `#2CE0C2` | `#0A8F80` | الإجراء الرئيسي، نجاح الوكيل |
| `onPrimary` | `#00201A` | `#FFFFFF` | نص فوق primary |
| `primaryContainer` | `#0A4A3E` | `#C0F4EA` | خلفيات التأكيد |
| `secondary` | `#4FC6FF` | `#0A6FA8` | المعلومات/قرار RETRY |
| `tertiary` | `#FFC940` | `#A66A00` | تحذير، انتظار |
| `error` | `#FF7B8F` | `#C01E48` | فشل، حذف |

### التوكنات الدلالية (AccentPalette عبر `LocalAccents`)
| Token | D | L | الاستخدام |
|---|---|---|---|
| `success` | `#34E89A` | `#059669` | نجاح مؤكد (chips/fحوص) |
| `warn` | `#FFC940` | `#A66A00` | تحذير |
| `info` | `#4FC6FF` | `#0A6FA8` | معلومات |
| `error` | `#FF7B8F` | `#C01E48` | خطأ |
| `brandBrush` | تدرج أفقي `#2CE0C2 → #4FC6FF` | `#0A8F80 → #0A6FA8` | الزر الرئيسي + الميدالية |
| `brandBrushSoft` | تدرج قطري `#0A2E3D → ##0D1626` | `#E3F6F3 → #F2F5FA` | أسطح الهيرو |
| `codeBg` | `#080E1B` | `#F4F7FC` | خلفية محرر الكود |
| `timelineLine` | `#223759` | `#C9D6E8` | خط مسار التطوير |

**قواعد التباين:** نص فوق `surface` دائماً `onSurface`؛ chips بخلفية 14% من لون النغمة + حد 0.5dp بشفافية 35% + نقطة دائرية 6dp.

## 3. الطباعة (Typography)

خط النظام الافتراضي — لا حزم خطوط خارجية (حجم APK أولاً). Monospace لكل نص تقني (cURL/JSON/JS/headers/logs تقنية).

| الدور | Scale | وزن |
|---|---|---|
| عنوان شاشة/هيرو | `headlineSmall` | ExtraBold |
| عنوان قسم/بطاقة | `titleMedium` | Bold |
| سطر عنوان صغير (خطوة) | `titleSmall` | Bold |
| رقم إحصائي كبير | `titleLarge` | ExtraBold |
| نص أساسي | `bodyMedium` | Regular |
| نص ثانوي/تلميح | `bodySmall` | Regular |
| Chip/Badge | `labelSmall` | SemiBold/Bold |

## 4. الشبكة والمسافات (4dp Grid)

`2, 4, 6, 8, 10, 12, 14, 16, 20, 24, 32` فقط. حشوة الشاشة الأفقية `16dp`. تباعد البطاقات `14dp` (قوائم) / `12dp` (داخل البطاقة). حشوة البطاقة `14-16dp`.

## 5. الأنصاف والارتفاعات (Shape & Elevation)

| العنصر | Radius |
|---|---|
| بطاقة خارجية | `20dp` |
| بطاقة قسم/داخلية | `16dp` |
| حقل إدخال / CodeBlock | `10-12dp` |
| زر رئيسي (PrimaryButton) | `16dp` |
| Chip / Badge | `50%` (pill) |
| ميدالية العلامة | `18dp` (مربعة مستديرة) |

**لا ظلال إطلاقاً** — التمايز بالحدود: كل بطاقة خارجية تحمل `border 1dp outlineVariant` + خلفية `surface`. ممنوع `elevation`.

## 6. مكوّنات الواجهة (Component Specs)

كلها معرّفة في `ui/components/Components.kt` — يُستعمل ولا يُعاد اختراعه:

1. **SectionCard(title, subtitle?, icon?)** — حاوية قسم: `surface` + حد 1dp، أيقونة داخل مربع 38dp بتظليل primary 12%، عنوان + شرح.
2. **StatusChip(text, tone)** — pill مع نقطة دائرة 6dp قائدة؛ 5 نغمات (§7). لا يتجاوز 4 chips في سطر.
3. **PrimaryButton(text, icon?, loading)** — الزر الأساسي الوحيد في الشاشة: تدرج `brandBrush`، نص `onBrand` عريض، radius 16.
4. **TonalButton(text)** — ثانوي: خلفية primary 12%، نص primary.
5. **StatTile(value, label, tone)** — رقم كبير ExtraBold + تسمية صغيرة؛ للوحات الإحصاء.
6. **TimelineStep(index, title, detail, state, icon?, isLast)** — خطوة مسار التطوير: عقدة 32dp (قائمة: رقم/دائرة IDLE، مؤشر دوران RUNNING، علامة ✓ أخضر DONE، ✘ أحمر FAILED) + خط رابط 2dp أسفلها + أيقونة مرحلة + عنوان + تفاصيل.
7. **CodeBlock(text, maxLines)** — محرر كود: خلفية `codeBg` + حد `codeBorder`، mono، **LTR قسرياً**، اختيار نص مفعّل.
8. **TechField / MonoAreaField** — حقل تقني: تسمية عربية فوق حقل LTR mono بحواف 12dp وخلفية ناعمة.
9. **NumberStepper(label, value, range)** — أزرار − / + دائرية 34dp حول قيمة ExtraBold ثابتة العرض.
10. **ToggleRow(label, checked)** — صف كامل: النص يمين، المفتاح أقصى اليسار.
11. **CheckLine(label, passed)** — علامة ✓/✘ داخل دائرة ملونة + النص.
12. **EmptyState(icon?, title, message)** — ميدالية بتدرج ناعم 84dp + عنوان + شرح مركزي.
13. **KeyValueRow** — محرر key/value mono LTR + زر حذف.
14. **DevBadge** — شارة «الوكيل»: خلفية تدرج 16% + حد primary 50% + نص primary.

## 7. خريطة النغمات (Tone Mapping) — ثابتة عبر التطبيق

| الحالة | Tone |
|---|---|
| SUCCESS (نجاح مؤكد) | `SUCCESS` |
| FAILED / CANCELLED / حذف | `ERROR` |
| PARTIAL / انتظار / تحذير | `WARN` |
| RUNNING / RETRY / معلومات / محلي | `INFO` |
| محايد (أعداد، عناوين) | `NEUTRAL` |
| HTTP 2xx / 3xx / 4xx / 5xx | SUCCESS / INFO / WARN / ERROR |

## 8. RTL وقواعد الاتجاه

- التطبيق عربي أولاً: `LocalLayoutDirection = Rtl` على جذر الثيم.
- **كل** نص تقني (URL، JSON، JS، cURL، headers) يُعرض داخل `CompositionLocalProvider(LocalLayoutDirection provides Ltr)`.
- الأرقام والوحدات داخل نصوص عربية تُكتب عادية.

## 9. الحركة (Motion)

- توسّع/انكماش بطاقات السجلات: `animateContentSize()` فقط.
- تغيّر ألوان/شفافية الأزرار وأيقونات التبويبات: `animateColorAsState` / `animateFloatAsState`.
- لا Lottie، لا أنيميشن مكلفة.

## 10. المخططات المرجعية للشاشات (Blueprints)

1. **الرئيسية (Dashboard)** — هيرو العلامة (ميدالية تدرج 54dp + الاسم + الشعار النصي + chip وضع المحرك «محلي/محلي + ذكاء AI»)؛ صف 3 StatTiles (المهام/قيد التشغيل/ناجحة)؛ قائمة بطاقات المهام: **شريط حالة ملون 6dp على الحافة** + الاسم + chip حالة + chips (أهداف/مبرمجة/نتائج) + آخر تشغيل + أزرار (تشغيل Tonal ممتد + أيقونات سجلات/تعديل/حذف). حالة فارغة: EmptyState + PrimaryButton «برمجة مهمة جديدة» + TonalButton مهمة نموذجية.
2. **المختبر (Lab)** — قلب التطبيق: TopBar مع chip وضع المحرك؛ قسم «المصدر» (اسم، cURL mono، الأرقام mono، وصف النجاح) + زر أساسي «برمجة المهمة عبر الوكيل»؛ قسم «مسار التطوير الحي» = TimelineStep لكل قرار (تحليل → كتابة → فحص → اختبار حي → استنتاج معايير → تحسين → AI → نجاح)؛ قسم «ناتج الوكيل»: DevBadge فهم + chips الحالة + الكود CodeBlock + تعديل يدوي + المعايير + سياسة الإعادة + فحوص + حفظ (مع خيار تشغيل مباشر).
3. **تفاصيل المهمة** — فهم الوكيل (DevBadge)، الكود + اختبار سريع، الأهداف mono، المعايير (رموز/نصوص/JSON rules)، الميزانية والتحكم (steppers/toggles)، صف إجراءات: تشغيل PrimaryButton + إيقاف/حفظ Tonal.
4. **السجلات** — قائمة تشغيلات (شريط حالة ملون) ← محاولات قابلة للتوسّع: صف علوي (رقم المحاولة/الهدف/HTTP/القرار) + تفاصيل موسّعة (معايير، قرار، طلب، استجابة) كلها بـ CodeBlock.
5. **الإعدادات** — أقسام بأيقونات: طبقة الذكاء (مفتاح Gemini اختياري + شرح المحرك المحلي)، البروكسيات (multi-format + تدوير + عزل)، قائمة User-Agent، سلوك الوكيل-المبرمج، المظهر (داكن/فاتح/نظام)، السجلات والخلفية (استثناء البطارية)، عن التطبيق.

## 11. قواعد «افعل / لا تفعل»

- ✔ توكنات §2/§2.1 فقط — لا hex جديد في الشاشات أبداً.
- ✔ كود تقني دائماً mono + LTR فوق `codeBg`.
- ✔ زر أساسي واحد (PrimaryButton بتدرج العلامة) لكل شاشة؛ البقية Tonal.
- ✔ كل بطاقة خارجية بحد 1dp — لا ظلال.
- ✔ رسائل الحالة مختصرة (≤ 3 كلمات في chips؛ الجمل الكاملة في النص الثانوي).
- ✘ لا elevation/ظلال، لا تدرجات غير معرّفة، لا حزم أيقونات خارجية (material-icons-core فقط).
- ✘ لا BottomSheet معقّد — الحوارات `AlertDialog` فقط.
- ✘ لا نص عربي داخل mono blocks والعكس.

## 12. سجل التغييرات على الهوية

- **v3.0.0 (2026-12-01):** إعادة تصميم كاملة «Aurora Ops»: هوية داكنة أعمق (#060A14)، تدرج علامة (brandBrush) للأزرار والميدالية، حدود hairline بدل الظلال، AccentPalette عبر `LocalAccents`، StatTiles، Timeline بخط رابط، شريط حالة ملون على بطاقات المهام، BottomBar جديد 4 تبويبات بأيقونات core فقط، chips بنقاط قائدة، إظهار وضع المحرك (محلي / +AI) في كل الشاشات الرئيسية.
- **v2.0.0 (2026-11-30):** تأسيس الوثيقة (Midnight Signal/Daylight Ops).
