# اردو آواز — Urdu Awaz

واٹس ایپ پر صرف **Muse** کے پیغام فون کی اردو آواز میں پڑھ کر سنانے والی ایپ،
تاکہ گھنٹہ وار اردو رپورٹ سنی جا سکے۔

An Android app that speaks **only Muse's** WhatsApp messages aloud in the
phone's on-device Urdu voice (ur-PK), so the hourly Urdu report can be
listened to instead of read.

## دو راستے — Two ways it hears a message

1. **نوٹیفکیشن (Notification):** واٹس ایپ کی نوٹیفکیشن آتے ہی، صرف Muse والی
   چیٹ کی، اردو حروف والا پیغام بول دیا جاتا ہے۔ آپ کے اپنے پیغام کی
   نوٹیفکیشن آتی ہی نہیں، اس لیے یہ راستہ خود صرف Muse کے پیغام پڑھتا ہے۔
2. **چیٹ پڑھنا (Accessibility):** Muse والی چیٹ کھلی ہو تو اسکرین پر آنے والا
   نیا پیغام بھی پڑھا جاتا ہے۔ چیٹ کھلتے ہی پرانی تاریخ نہیں پڑھی جاتی —
   پہلے موجود پیغام بنیاد (baseline) بن جاتے ہیں، صرف اس کے بعد آنے والا
   نیا پیغام بولا جاتا ہے۔ اوپر سکرول کر کے پرانے پیغام دیکھنے سے بھی وہ
   نہیں بولے جاتے۔

## آپ کا پیغام کیسے پہچانا جاتا ہے — رنگ سے نہیں، جگہ اور ٹک سے

Accessibility سروس کو ببل کا **رنگ نہیں ملتا**؛ اسے متن اور ببل کی **جگہ**
(bounds) ملتی ہے۔ اس لیے پہچان جگہ سے ہوتی ہے:

- عام طور پر آپ کا بھیجا ہوا ببل اسکرین کی **دائیں طرف** ہوتا ہے، Muse کا
  آیا ہوا ببل **بائیں طرف** — مگر ایپ سمت فرض نہیں کرتی، نیچے والی
  کیلیبریشن سے اسی فون کی اصل سمت سیکھتی ہے۔
- دوسری نشانی: آپ کے ببل میں وقت کے ساتھ **ٹک (✓)** ہوتا ہے، Muse کے
  ببل میں نہیں۔
- سبز رنگ پر بھروسا نہیں کیا جاتا: تھیم بدلنے سے رنگ بدل جاتا ہے، اور
  اسکرین کی تصویر/پکسل پڑھنا بیٹری بھی کھاتا ہے اور نازک بھی ہے۔ کوئی
  پکسل یا رنگ نہیں پڑھا جاتا۔
- **پکا اصول: آپ کی طرف والا (عام طور پر دائیں) یا ٹک والا ببل کبھی نہیں
  پڑھا جاتا۔ صرف نیا مخالف طرف والا ببل پڑھا جاتا ہے۔ شک ہو تو خاموشی —
  غلط پیغام بولنے سے چپ رہنا بہتر ہے۔** درمیان والے نوٹس (تاریخ، خفیہ
  کاری کا بینر) بھی نہیں پڑھے جاتے۔ یہ اصول یونٹ ٹیسٹوں میں ثابت ہے۔
- اگر فون کی زبان اردو (RTL) ہو اور واٹس ایپ ببل کی سمتیں الٹ دے تو ایپ
  سمت کا اندازہ نہیں لگاتی: ٹک والا ببل یقینی طور پر آپ کا ہوتا ہے، اس
  لیے ایپ اسی سے سیکھتی ہے کہ اس فون پر آپ کی طرف کون سی ہے۔ اگر کوئی
  قابلِ بھروسا نشانی نہ ملے تو ایپ خاموش رہتی ہے۔

Identification is by **position and tick, never colour**: the accessibility
tree does not expose bubble colour, themes change it, and pixel reading
wastes battery and is fragile. Your outgoing bubble normally hugs the
right side and carries a tick; Muse's incoming bubble hugs the opposite
side with no tick. Hard rule: a bubble on your side, or ticked, is
**never** read; only a new opposite-side bubble is read; if in doubt,
silence. The outgoing side is calibrated from ticked bubbles themselves
rather than assumed (RTL Urdu UI included), the calibration is dropped
if the header layout flips, and with no trustworthy signal the app stays
silent.

## پرائیویسی — Privacy

- **کوئی API نہیں، کوئی سرور نہیں، کوئی ہوسٹنگ نہیں۔**
- Manifest میں **INTERNET کی اجازت بالکل نہیں** — یہی ثبوت ہے کہ پیغام کا
  متن فون سے باہر نہیں جا سکتا۔ CI ہر build میں یہ جانچتی ہے اور بنی ہوئی
  APK کی اجازتیں بھی دیکھتی ہے؛ INTERNET نظر آئے تو build ناکام ہو جاتی ہے۔
- پیغام کا متن **نہ محفوظ ہوتا ہے، نہ لاگ**۔ دوہرا نہ بولنے کے لیے صرف
  hash یادداشت (memory) میں رہتا ہے۔
- صرف Muse والی چیٹ؛ باقی چیٹوں کو ہاتھ نہیں لگایا جاتا۔ چیٹ کا نام ایپ
  کی سیٹنگ سے بدلا جا سکتا ہے (عام طور پر `Muse`)۔
- Accessibility خدمت صرف واٹس ایپ (`com.whatsapp`) تک محدود ہے اور کوڈ میں
  بھی ہر دوسری ایپ اور ہر دوسری چیٹ پر فوراً واپس آ جاتی ہے۔

No API, no server, no hosting. The manifest has **no INTERNET permission
at all** — proof that message text cannot leave the phone; CI checks both
the manifest and the built APK. Message text is never stored or logged;
dedupe keeps only in-memory hashes. Only the Muse chat (name configurable
in settings, default `Muse`) is ever read.

## فون پر لگانا — Setup (phone only, no computer)

1. تازہ APK ڈاؤن لوڈ کر کے انسٹال کریں۔
2. ایپ کھولیں، **آواز ٹیسٹ کرو** دبائیں۔ اردو جملہ سنائی دے تو آواز تیار ہے۔
   نہ سنائی دے تو بٹن **۳** سے اردو (پاکستان) آواز ڈاؤن لوڈ کریں۔
3. بٹن **۱** سے نوٹیفکیشن تک رسائی میں «اردو آواز» کو اجازت دیں۔
4. بٹن **۲** سے Accessibility میں «اردو آواز» آن کریں (چیٹ کھلی ہو تو
   پڑھنے کے لیے)۔
5. چاہیں تو تیرتا ہوا آن/بند بٹن آن کریں؛ اس کے لیے «دوسری ایپس کے اوپر
   دکھانے» کی اجازت ملے گی۔
6. بڑا بٹن آن رکھیں۔ بند کرنے سے آواز فوراً چپ ہو جاتی ہے۔ ایک پیغام
   بولتے ہوئے دوسرا آ جائے تو قطار میں لگ جاتا ہے، کٹتا نہیں۔

## حدیں — Limits (honest)

- واٹس ایپ کا انٹرفیس بدلے تو چیٹ پڑھنے والا فلٹر ایڈجسٹ کرنا پڑ سکتا ہے۔
- بہت لمبے پیغام کی نوٹیفکیشن کٹ سکتی ہے؛ چیٹ کھلی ہو تو پورا پیغام
  اسکرین سے پڑھا جاتا ہے۔
- فون میں اردو آواز (ur-PK) ہونا ضروری ہے؛ نہ ہو تو ایپ صاف بتاتی ہے اور
  سیٹنگ تک لے جاتی ہے۔
- عام طور پر صرف اردو حروف والے پیغام بولے جاتے ہیں (رومن اردو اردو آواز
  میں عجیب لگتی ہے)؛ یہ سیٹنگ بند کی جا سکتی ہے۔
- صرف سادہ واٹس ایپ (`com.whatsapp`)؛ واٹس ایپ بزنس شامل نہیں۔
- اگر آپ نے ابھی وہی الفاظ بھیجے ہوں اور Muse کا جواب بھی بالکل وہی ہو
  تو وہ جواب خاموش رہ سکتا ہے — آپ کے اپنے ببل کو غلطی سے بولنے کے
  خطرے کے مقابلے میں یہ خاموشی جان بوجھ کر رکھی گئی ہے۔
- اصل فون پر امتحان باقی ہے — یہاں کوئی دعویٰ نہیں کہ فون پر آزمایا گیا۔

## دستخط — Signing

ہر ورژن ایک ہی چابی سے دستخط ہوتا ہے تاکہ نیا APK پرانے پر انسٹال ہو جائے:
`app/debug.keystore` (معیاری Android debug keystore، پاس ورڈ `android`،
alias `androiddebugkey`)، Breach Watch کی طرح repo میں رکھا ہے۔
**اس فائل کو کبھی نہ بدلیں** — چابی بدلی تو اپڈیٹ پرانے پر نہیں لگے گا۔

Every version is signed with the same committed `app/debug.keystore`
(standard Android debug keystore) so updates install over the old APK.
Never replace it.

## ورژن — Version

- v2.1, versionCode 12, package `pk.offer.urduawaz`, minSdk 26, targetSdk 34.
  v1.1 mazbooti: quoted reply mein sirf jawab parha jata hai (naqal shuda
  purana پیغام nahi), "Muse fans" jaisi group chat kabhi match nahi hoti,
  notification mein bhejne wala Muse na ho to khamoshi, photo/voice/call/
  deleted placeholder nahi bolay jate (photo caption bola jata hai), tick
  calibration sirf pakki tick description se, ek hi پیغام 10 minute baad
  dobara aaye to dobara bola jata hai.
  v1.1 robustness: quoted replies speak only the reply (never the quoted
  text, which may be your own words); a group like "Muse fans" never
  matches; a notification whose sender is not Muse is dropped; photo /
  voice / call / deleted placeholders stay silent (a photo caption is
  spoken); tick calibration trusts only exact tick descriptions; the
  same words sent again after 10 minutes are spoken again.
  v1.2: خاموشی کے اوقات (quiet hours, default بند/off — آپ خود آن کریں،
  شروع/ختم کا وقت سیٹنگ سے) اور فون کے Do Not Disturb کا احترام
  (default آن)۔ خاموشی میں آیا پیغام بعد میں اکٹھا نہیں بولا جاتا؛
  «آواز ٹیسٹ کرو» پھر بھی بولتا ہے کیونکہ وہ آپ نے خود دبایا ہے۔
  v1.2 quiet hours (opt-in, off by default) + Do Not Disturb respect
  (on by default); messages in the window are dropped, not batch-spoken
  later; the explicit voice test still speaks.
  v1.3: آواز کا اتار چڑھاؤ، اردو آواز کا انتخاب، آخری پیغام دوبارہ سناؤ
  (آخری پیغام صرف یادداشت میں رہتا ہے، محفوظ نہیں ہوتا) اور لمبی رپورٹ
  کے حصوں کے درمیان چھوٹا وقفہ۔
  v1.3 voice polish: pitch, Urdu voice choice, repeat-last-message
  (last message kept in memory only, never stored), short pause
  between parts of a long report.
  v1.4: بیٹری پابندی کی رہنمائی اور تیاری کی حالت (اگلا قدم) تاکہ فون
  پیچھے چلتی ایپ بند نہ کرے۔ کوئی نئی اجازت نہیں مانگی گئی۔
  v1.4 battery/background guidance + setup progress (next step);
  no new permission declared.
  v1.5: بڑے بٹن اور سوئچ، رات والا انداز (dark mode، فون کی سیٹنگ کے
  ساتھ)، اور تیاری کی فہرست جس میں ہر قدم پر ✓/✗ اور اگلا قدم نظر آتا ہے۔
  v1.5 Urdu UI polish: larger touch targets, dark mode following the
  phone, live setup checklist with a tick/cross per step.
  v1.6: مرکزی سکرین پر نظر آتا ہے کہ ایپ ابھی بول رہی ہے یا خاموش ہے،
  اور کتنے حصے باقی ہیں۔
  v1.6 speaking indicator: the main screen shows whether the app is
  speaking now and how many parts remain.
  v1.7: دوبارہ سنانے والا بٹن تب ہی روشن ہوتا ہے جب کوئی پیغام سنایا جا
  چکا ہو؛ تیاری فیصد میں بھی نظر آتی ہے؛ ورژن نیچے لکھا نظر آتا ہے۔
  v1.7 repeat button lights up only after a message was spoken, setup
  progress also as a percentage, version shown at the bottom.
  v1.8: چیٹ کی فہرست میں لگی Muse والی قطار یا کسی اور چیٹ کے اوپر والا
  «Muse» ببل اب کھلی چیٹ نہیں سمجھا جاتا (واپس والا بٹن یا اصل اوپر والی
  پٹی ضروری ہے)؛ مستقبل کے وقت والی نوٹیفکیشن بعد کے پیغام خاموش نہیں
  کر سکتی؛ چھوٹا اردو جواب («جی») بھی بولا جاتا ہے؛ لمبی رپورٹ کے حصے
  بھرے ہوئے کٹتے ہیں تاکہ وقفے کم ہوں۔
  v1.8 audit hardening: a pinned Muse row on the chat list (or a "Muse"
  bubble atop another chat) is no longer mistaken for the open chat —
  a header back button or a true toolbar title is required; a
  future-timestamped notification cannot silence later messages; short
  Urdu replies ("جی") are spoken; long-report chunks cut at the latest
  sentence boundary so pauses are fewer.
  v1.9: لمبی رپورٹ روک کر پھر وہیں سے سنائی جا سکتی ہے، اور موجودہ حصہ
  چھوڑ کر اگلا حصہ بھی سنایا جا سکتا ہے۔ قطار صرف یادداشت میں رہتی ہے۔
  v1.9 pause/resume/skip for long reports (queue in memory only).
  v2.0: فون یا واٹس ایپ کال کے دوران رپورٹ نہیں بولتی؛ قطار رک جاتی ہے
  اور کال ختم ہوتے ہی خود پھر سنائی دینے لگتی ہے۔
  v2.0 call-state silence: speech holds during a phone/WhatsApp call
  and resumes automatically when the call ends.
  v2.1: گہری جانچ کی اصلاحات — ردِعمل (reaction) والا ایموجی اصل پیغام
  کی جگہ نہیں بولا جائے گا؛ چیٹ کھلتے ہی آیا نیا پیغام اب نوٹیفکیشن
  راستے سے بھی نہیں رکے گا؛ آواز انجن ناکام ہو تو پیغام خاموشی سے ضائع
  اور بند نہیں ہوگا؛ کال کے دوران خود روکنے سے پس منظر جانچ ہمیشہ نہیں
  چلتی رہے گی؛ فون کی زبان بدلنے پر پرانی سمت کیلیبریشن ختم ہو جائے گی۔
  v2.1 deep-audit fixes: a reaction emoji can no longer be spoken
  instead of the message; a message arriving as the chat opens is no
  longer blocked on both paths; a failed voice engine no longer loses
  and blocks a held message; pausing during a call no longer leaves a
  background poll running forever; side calibration is dropped if the
  phone UI layout flips.
- Kotlin, framework Views only — no AndroidX, no Compose, no network library.
