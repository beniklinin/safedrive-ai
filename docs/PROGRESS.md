# יומן התקדמות

החדש למעלה. התוכנית המלאה: שלבים ‎-1, 0, ב'–ו' וסיום.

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
