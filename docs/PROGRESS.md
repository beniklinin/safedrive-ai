# יומן התקדמות

החדש למעלה. התוכנית המלאה: שלבים ‎-1, 0, ב'–ו' וסיום.

## 2026-11-20 – השותף: תיקוני issue #14 (`feature/voice-e2e-fixes`)

**הסתיים**
- Railway חי (`safedrive-ai-production.up.railway.app`):
  - eval: ‏100% (30/30), ‏p50 בערך 1.4 שנ'.
  - מצב שינה: ההתעוררות מוסיפה בערך 1.1 שנ' לבקשה הראשונה.
  - ‏`none` מול `low`: אין הבדל, נשארים על `low` (PR #12).
- תיקון 1, אישור לשליחה: רק "שלח" או "כן" מדויקים. "תקריא", "יאללה" ו"בסדר" כבר לא שולחים.
- תיקון 2, כשאין שאלה פתוחה: רק ביטויים מדויקים. "תקריא הודעות" מגיע למודל הכוונה.
- תיקון 3, זמן ההקשבה: 6 או 8 שנ' **להתחלת** הדיבור, ואחר כך עד 15 שנ' (פקודה) או עד 3 דק' (הכתבה).
- ‏78 בדיקות unit עוברות (כולל 5 חדשות ב-`ListenWindowTest`). שלושת התיקונים נבדקו במוטציה.

**פתוח**
- בדיקה חוזרת בטלפון של בני, עם המסך דלוק.
- סוג `microphone` ל-foreground service (בני), כדי להקשיב כשהמסך כבוי.

## 2026-11-19 – השותף: חיבור הקול והמוח לאפליקציה (`feature/voice-wiring`)

**הסתיים**
- PR #8 (Drive Mode) עבר ביקורת ואישור ומוזג ל-`dev`, לפי כלל המיזוג החדש: אחרי אישור של המפתח השני ו-CI ירוק, מי שאישר ממזג.
- `SafeDrive.init` מתקין עכשיו את הקול והמוח האמיתיים, ואז מסנכרן את המוח עם מצב הנהיגה השמור (`CarStore`).
- המוח מתחיל במצב "לא נוהג". זה מתקן מצב שבו דיווח `driveMode` הגיע לדמה (כשה-receiver של הרכב העיר את התהליך ראשון), והמוח האמיתי היה מקריא הודעות ברכב חונה.
- הרשאת מיקרופון ב-`MainActivity`: דיאלוג הסבר ואז בקשה, כשמצב הנהיגה דלוק או בלחיצה הראשונה על העיגול. לכל היותר פעם אחת בכל כניסה למסך. בלי ההרשאה, כל הקשבה נחשבת לשתיקה.
- בדיקות: `VoiceControllerTest` (3 בדיקות) על השער של Drive Mode. נבדק במוטציה: עם `driving = true` הבדיקה נכשלת. סה"כ 71 בדיקות unit עוברות, ו-lint, ‏debug ו-release נבנים.
- Railway:
  - Root Directory = `backend`.
  - Branch = `dev`, ופריסה רק אחרי CI ירוק.
  - `SAFEDRIVE_SHARED_SECRET` הוגדר.
  - דומיין: `safedrive-ai-production.up.railway.app`.

**פתוח**
- **`OPENAI_API_KEY` עדיין לא מוגדר ב-Railway.** אחרי שיוגדר: פריסה, `/health` ובקשת `intent` אחת אמיתית.
- בדיקה על הטלפון: הודעת וואטסאפ אמיתית ← הקראה ← תשובה ← "שלח".
- סוג `microphone` ל-foreground service, כדי להקשיב גם כשהמסך כבוי (שלב הקול).

## 2026-11-18 – סיכום היום ומה פתוח למחר

**מוזג ל-`dev` היום**
- PR #3: הקמה רזה (docs כ-vault, בדיקות, CI ו-scripts לרגרסיה).
- PR #4: אב טיפוס התראות. קריאת וואטסאפ ו-SMS ותשובה דרך RemoteInput. **נבדק על הטלפון**, ובכך הושג יעד ה-20.11.
- PR #6: חריג זמני לסוד המשותף בין האפליקציה לשרת, עד אימות משתמשים.
- PR #5 (השותף): שרת Node + TS ל-Railway.
- PR #7 (השותף): בחירת ספק AI, ‏OpenAI או Claude. בני אישר את המעבר ל-OpenAI.
- PR #2 (השותף): קול ומוח (`voice/`, `brain/`). אחרי המיזוג, בדיקת החוזה בין השרת לאפליקציה רצה ועוברת.
- לפני המיזוג, ההערות מה-review על #2 ו-#5 תוקנו: דליפות לוג, מסך הדיבאג, אישור "כן" חלקי, ו-escape לשם השולח.

**פתוח למחר**
- **PR #8 (Drive Mode) מחכה לאישור השותף.** ה-CI ירוק, והוא כולל את כל `dev` הנוכחי.
- **תשלום ל-Railway לפני שתקופת הניסיון נגמרת.** צריך לבדוק את התאריך בחשבון.
- **פריסה ל-Railway מ-`dev`:** Root Directory = `backend`, להכניס את `OPENAI_API_KEY` ואת `SAFEDRIVE_SHARED_SECRET`, ודומיין. אחר כך לעדכן את `safedrive.proxyUrl` ב-`local.properties`.
- **צעד 7 של Drive Mode:** לבדוק שמכשיר Bluetooth אחר לא מפעיל כלום. צריך מכשיר נוסף.
- **המשימות הבאות של בני (SPEC סעיף 9):**
  - כפתור מדיה בהגה (ולחיצה על המסך) ← `startListening`.
  - אשף הרשאות והתקנה ראשונה. ייתכן שיכלול את בקשת המיקרופון ש-`VoiceBrainInstaller` צריך.
  - מסך הגדרות בסיסי: רכב, אפליקציות פעילות, קול.
- **של השותף:**
  - PR המשך לניסוח על `store: false` (ראו בהמשך).
  - חיבור הקול האמיתי דרך `VoiceBrainInstaller.install(this)` ב-`MainActivity`. נוגע ב-`ui/` של בני, אז מתאמים.

## 2026-11-18 – Drive Mode (ענף `feature/drive-mode`)

**הסתיים**
- ‏`system/`:
  - `DriveModeLogic`: חוקי המצב, טהורים.
  - `DriveModeController`: מקור האמת היחיד. קורא ל-`SafeDrive.brain.driveMode(on)`.
  - `DriveModeService`: שירות רקע עם התראה קבועה וכפתור "כבה".
  - `CarConnectionReceiver`: חיבור וניתוק Bluetooth, גם כשהאפליקציה סגורה.
  - `CarStore`: שמירה מקומית.
  - `BluetoothAccess`: הרשאה, מכשירים מותאמים, ובדיקה אם הרכב מחובר.
- ‏`ui/`:
  - `DriveModeCard`: מתג גדול ושורת "הרכב".
  - בחירת רכב מרשימת המכשירים המותאמים, עם הסבר לפני כל בקשת הרשאה.
- ‏`AndroidManifest.xml`: הרשאות, השירות וה-receiver.
- בדיקות:
  - ‏25 בדיקות unit עוברות, מתוכן 11 חדשות לחוקי המצב.
  - ‏3 בדיקות UI עוברות על הטלפון, מתוכן 2 חדשות ל-`DriveModeCard`.
  - ‏lint: אפס שגיאות.

- **בדיקה ידנית על הטלפון של בני** (S25 Ultra, ‏Android 16, עם אוזנייה במקום רכב) **עברה:**
  - בחירת רכב: הוצג הסבר לפני כל הרשאה, ושתי ההרשאות אושרו. אחרי הבחירה Drive Mode עלה מיד (`via=CarConnected`, שירות מסוג `connectedDevice`).
  - ניתוק מכבה וחיבור מדליק, בכמה סבבים, גם כשהאפליקציה סגורה. השירות עולה ברקע בזכות הפטור של שידורי Bluetooth (`reasonCode:BLUETOOTH_BROADCAST`).
  - אחרי הריגת התהליך (`kill -9`), המצב שוחזר: המוח קיבל שוב `driveMode: true` והשירות חזר. ניתוק וחיבור עבדו בתהליך החדש.
  - כיבוי ידני כשהאוזנייה מחוברת נשאר כבוי, ונדלק שוב רק בחיבור הבא.
  - מתג ידני בלי Bluetooth מפעיל, ו"כבה" בהתראה מכבה גם את המתג.
- נוסף לוג אבחון: לכל אירוע Bluetooth נרשם רק `matchesCar=true/false`, ולכל שינוי נרשם רק סוג האירוע (`via=`). בלי כתובות ובלי שמות.

**פתוח**
- **צעד 7 לא נבדק:** שמכשיר Bluetooth אחר לא מפעיל כלום. אין מכשיר נוסף לבדיקה. הלוגיקה מכוסה בבדיקת unit (`otherDeviceChangesNothing`).
- **לבדוק שוב:** בסוף הבדיקה היו `ManualOff` ואחריו `ManualOn` חצי שנייה אחר כך (21:33:36). כנראה לחיצה כפולה על המתג. הלוג לא מבדיל עדיין בין המתג לכפתור "כבה" בהתראה.
- לפני הפצה ב-Play: הצהרה על `specialUse` (ראו [[DECISIONS]]).

## 2026-11-18 – השותף: ספק AI לבחירה (`feature/ai-provider-choice`)

**הסתיים**
- ה-backend עובד עם OpenAI ‏(`OPENAI_API_KEY`) או עם Claude. ראו [[DECISIONS]].
- בדיקות חדשות ב-`backend/test/openai.test.ts`:
  - unit: מה נשלח ל-OpenAI, וטיפול בסירוב ובתשובה קטועה.
  - e2e: תהליך שרת אמיתי מול API מדומה של OpenAI.
  - security: המפתח ותוכן ההודעות לא מגיעים לתשובות ולא ללוג.
  - בחירת ספק: השרת לא עולה בלי מפתח.
- סה"כ 55 בדיקות עוברות, ו-2 מדולגות (live, ובדיקת החוזה מול Kotlin).

**פתוח**
- Railway:
  - להגדיר Root Directory = `backend` ו-Branch.
  - להכניס את `OPENAI_API_KEY` ואת `SAFEDRIVE_SHARED_SECRET`.
  - דומיין.
- **PR המשך של השותף:** לתקן ב-[[DECISIONS]] את הניסוח על `store: false`. ההגדרה הזו רק מונעת שמירה של התשובות לשליפה מאוחרת. היא לא מבטלת שמירה לזמן מוגבל לצורך ניטור שימוש לרעה (abuse monitoring), אלא אם בחשבון יש zero data retention. השאלה הזו רלוונטית גם ל-Anthropic. צריך לבדוק את תנאי שמירת המידע של OpenAI לפני משתמשים אמיתיים. כלל 1 עוסק בשמירה אצלנו.
- PR #7 מוזג ל-`dev` אחרי שבני אישר את המעבר ל-OpenAI.

## 2026-11-18 – השותף: שלד ה-Backend (`feature/server-setup`)

**הסתיים**
- `backend/`: שרת מתווך ב-Node.js + TypeScript ל-Railway: ‏`POST /ai` ‏(intent / draft / summarize) ו-`GET /health`. ראו [[DECISIONS]].
- בדיקות: unit, ‏e2e (תהליך שרת אמיתי מול API מדומה של Anthropic), ‏security (אימות, תקרות גודל, הגבלת קצב, אין תוכן בלוגים, אין מפתחות בריפו) ו-regression.
- ‏CI: נוסף job ‏`backend`. גם `scripts/test-all.*` מריצים עכשיו את בדיקות ה-backend.

**פתוח**
- פריסה ל-Railway, ואחריה חיבור כתובת השרת והסוד לאפליקציה דרך `local.properties`.

## 2026-11-18 – אב טיפוס התראות (ענף `feature/notifications`)

**הסתיים**
- ‏`system/`:
  - `SafeDriveNotificationListener` קורא התראות וואטסאפ ו-SMS ומעביר אותן ל-`brain.onMessage`.
  - `NotificationParser` מסנן התראות סיכום, הודעות של המשתמש וכפילויות.
  - `ReplyRegistry` שומר בזיכרון בלבד, ורשומות פגות אחרי 10 דקות.
  - `NotificationReplySender` שולח תשובה דרך RemoteInput.
  - `NotificationAccess` בודק את הגישה ופותח את ההגדרות.
- ‏`SafeDrive.init(context)` מחבר את השולח האמיתי במקום `MockMessageSender`.
- במסך הראשי מוצג באנר הסבר עם כפתור לאישור גישה להתראות, רק כשאין גישה.
- פאנל בדיקה ב-debug בלבד (`SafeDrive Debug`) לשליחת תשובת בדיקה. ראו [[DECISIONS]].
- ‏14 בדיקות unit עוברות. ‏lint: אפס שגיאות.
- **בדיקה ידנית על הטלפון של בני (S25 Ultra, ‏Android 16) עברה:**
  - הודעה פרטית וגם הודעה בקבוצה בוואטסאפ נקראות ומגיעות ל-`onMessage`.
  - תשובת הבדיקה נשלחה בפרטי והגיעה לאיש הקשר.
  - בהודעה מקבוצה כפתור השליחה מושבת.
  - ‏logcat מכיל רק מזהים ומטא-דאטה, בלי תוכן.
- ‏`connectedAndroidTest` רץ על הטלפון: ‏`DriveScreenTest.tapStartsListening` עבר (1/1). הדגל `-Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true` משאיר את האפליקציה מותקנת, כך שהגישה להתראות לא אובדת.
- ההתקנה נעשתה ב-Wireless debugging (`adb pair` ואז `adb connect`). בחיבור USB, ‏Windows שייך את ממשק ה-ADB של סמסונג לדרייבר WinUSB הכללי, ו-adb לא ראה את הטלפון.

**פתוח**
- **אישור השותף לשינוי ב-`contract/SafeDrive.kt`** (נוספה הפונקציה `init`). ממזגים את PR #4 רק אחרי האישור.
- עוד לא נבדק על הטלפון: SMS, ושהודעה ששלחת בעצמך לא מופיעה.
- **ממצא:** בלוג יש שתי שליחות מוקדמות שנכשלו עם "unknown or expired". הסיבה הסבירה: פאנל הבדיקה לא מתרענן לבד. אם בינתיים הגיעה הודעה חדשה באותה שיחה, או שההתראה נפתחה או נמחקה, הכפתור מצביע על רשומה שכבר נמחקה. בפאנל צריך ללחוץ "רענן" לפני השליחה. זה לא משפיע על הזרימה האמיתית.

## 2026-11-18 – הקמה

**הסתיים (הקמה רזה, ראו [[DECISIONS]])**
- שלב ב': ‏`docs/` הוא vault, ‏`spec.md` עבר ל-[[SPEC]] (Backend ב-Railway, ו-Supabase כמסד נתונים בלבד), נוספו [[DECISIONS]] ו-[[README|דף בית]], ו-`server/` שונה ל-`backend/`.
- Build מקומי: ‏JDK 17 (Temurin דרך scoop, כי ה-JBR של Android Studio הוא Java 25 ו-Gradle 8.9 לא רץ עליו). ‏AGP הוריד לבד את platform 35. ‏`local.properties` עם נתיב ה-SDK (בלי git).
- בדיקות: ‏`MockBrainTest` (בדיקות unit), ‏`DriveScreenTest` (Compose UI, מתקמפל). ‏lint: אפס שגיאות, 23 אזהרות.
- ‏CI: ‏`.github/workflows/ci.yml` עם Android (lint, ‏unit ו-build) ו-gitleaks.
- רגרסיה: ‏`scripts/test-all.ps1` ו-`scripts/test-all.sh`.
- כללי אבטחה נוספו ל-`CLAUDE.md`. תיקנו את ה-mocks לפיהם: הם רושמים ללוג רק מזהים, ו-`MockBrain` לא שולח תשובה בלי אישור. ‏`MockBrainTest` מכיל עכשיו 3 בדיקות, וכולן עוברות (אחת מהן בודקת prompt injection).

**פתוח**
- ~~להריץ את `DriveScreenTest` על הטלפון של בני~~: עבר ב-18.11 (ראו הרשומה למעלה).
- צעד ידני: לפתוח את `docs/` כ-vault ב-Obsidian ולבדוק את הקישורים.
- נדחה לאחרי 20.11: hook תיעוד, ‏pre-commit ושער אבטחה, שלד Backend ו-Skills ל-UI.

**השלב הבא:** אב טיפוס התראות (`system/`) עד 20.11.

## 2026-11-13

**הסתיים**
- שלב א': שלד Android ב-Kotlin וריפו פרטי ב-GitHub (`beniklinin/safedrive-ai`).
- שלב ‎-1: הפרויקט הועבר מ-OneDrive ל-`C:\dev\safedrive-ai`.
- שלב 0:
  - נוצר הענף `dev` מ-`main` ונדחף ל-GitHub. עבודת ההקמה נעשית ב-`feature/setup`.
  - נוסף `CLAUDE.md` עם שבעת כללי העבודה (אחרי שבני אישר את הנוסח), שלוש השכבות, מודל הענפים, הבעלות על התיקיות, פקודות הבדיקה ומפת המסמכים.

**השלב הבא: שלב ב' (docs/ כ-vault ב-Obsidian)**
- להעביר את `spec.md` ל-`docs/SPEC.md` ולעדכן את סעיפים 6 ו-9: Backend ב-Railway (Node + TS), ו-Supabase כמסד נתונים בלבד.
- להוסיף את `docs/DECISIONS.md` ואת `docs/README.md` (דף בית עם קישורי `[[...]]`).
- להוסיף ל-`.gitignore` את `docs/.obsidian/workspace*.json`.
- לשנות את שם התיקייה `server/` ל-`backend/` ולעדכן את README הראשי.
- צעד ידני של בני: לפתוח את `docs/` כ-vault ב-Obsidian.

**פתוח**
- Android Studio עוד לא מותקן (בני מתקין). עד אז אין בדיקות אמולטור.
