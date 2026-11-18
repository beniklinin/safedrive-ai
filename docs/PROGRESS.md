# יומן התקדמות

החדש למעלה. התוכנית המלאה: שלבים ‎-1, 0, ב'–ו' וסיום.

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

**פתוח**
- **בדיקה ידנית על הטלפון של בני** (ההוכחה ל-20.11), לפי הסדר:
  1. `./gradlew installDebug`
  2. אישור גישה דרך הבאנר.
  3. וואטסאפ פרטי מטלפון אחר ← ההודעה מופיעה בפאנל ← "שלח תשובת בדיקה" ← התשובה מגיעה לטלפון השני.
  4. אותו דבר עם SMS.
  5. הודעה בקבוצה מופיעה, וכפתור השליחה מושבת.
  6. הודעה ששלחת בעצמך לא מופיעה.
- לתאם עם השותף את השינוי ב-`contract/SafeDrive.kt` (נוספה הפונקציה `init`).

## 2026-11-18 – הקמה

**הסתיים (הקמה רזה, ראו [[DECISIONS]])**
- שלב ב': ‏`docs/` הוא vault, ‏`spec.md` עבר ל-[[SPEC]] (Backend ב-Railway, ו-Supabase כמסד נתונים בלבד), נוספו [[DECISIONS]] ו-[[README|דף בית]], ו-`server/` שונה ל-`backend/`.
- Build מקומי: ‏JDK 17 (Temurin דרך scoop, כי ה-JBR של Android Studio הוא Java 25 ו-Gradle 8.9 לא רץ עליו). ‏AGP הוריד לבד את platform 35. ‏`local.properties` עם נתיב ה-SDK (בלי git).
- בדיקות: ‏`MockBrainTest` (בדיקות unit), ‏`DriveScreenTest` (Compose UI, מתקמפל). ‏lint: אפס שגיאות, 23 אזהרות.
- ‏CI: ‏`.github/workflows/ci.yml` עם Android (lint, ‏unit ו-build) ו-gitleaks.
- רגרסיה: ‏`scripts/test-all.ps1` ו-`scripts/test-all.sh`.
- כללי אבטחה נוספו ל-`CLAUDE.md`. תיקנו את ה-mocks לפיהם: הם רושמים ללוג רק מזהים, ו-`MockBrain` לא שולח תשובה בלי אישור. ‏`MockBrainTest` מכיל עכשיו 3 בדיקות, וכולן עוברות (אחת מהן בודקת prompt injection).

**פתוח**
- **להריץ את `DriveScreenTest` (‏`./gradlew connectedAndroidTest`) על הטלפון של בני.** דילגנו על האמולטור כי אין במחשב מספיק זיכרון. חובה לפני מיזוג `dev` ← `main`.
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
