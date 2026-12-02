# voice/ – השותף

תמלול, הקראה, עצירה באמצע. המימוש של `Voice` נמצא ב-`brain/VoiceController.kt`.

| קובץ | מה יש בו |
| --- | --- |
| `AndroidSpeechInput.kt` | זיהוי דיבור בעברית (`he-IL`) עם צפצוף התחלה. שתיקה = `null`. |
| `ListenWindow.kt` | כלל התזמון (`awaitSpeech`): ‏6 שנ' (פקודה) או 8 שנ' (אישור, הכתבה) **להתחלת** הדיבור. אחרי `onBeginningOfSpeech` אפשר לסיים, עד 15 שנ' לפקודה ועד 3 דק' להכתבה. בנוסף `listenUntilSpeech`: תוצאה ריקה בתוך חלון ההתחלה (המזהה "שמע" את הצפצוף או את סוף ההקראה) מפעילה את המזהה מחדש, עד שחלון ההתחלה נגמר באמת (issue #18). נבדק ב-unit עם זמן וירטואלי. |
| `AndroidTts.kt` | הקראה בעברית במנוע של המכשיר. |
| `AudioFocusManager.kt` | משתיק מוזיקה וניווט בזמן הקשבה והקראה. |
| `VoiceBrainInstaller.kt` | מחליף את הדמה ב-`SafeDrive` בקול ובמוח האמיתיים. |

## חיבור לאפליקציה

`SafeDrive.init(context)` מחבר אותם (מ-`MainActivity` או מה-notification listener, מה שעולה קודם):

1. `VoiceBrainInstaller.install(app)`: הקול והמוח האמיתיים נכנסים ל-`SafeDrive.brain` ול-`SafeDrive.voice`.
2. `brain.driveMode(CarStore(app).state().on)`: מסנכרן את המוח עם מצב הנהיגה השמור.

המוח מתחיל במצב "לא נוהג" ומקריא הודעות רק אחרי ש-Drive Mode מדווח שנוהגים. כך הוא לא ידבר ברכב חונה גם אם דיווח הלך בטעות לדמה. המוח תמיד שולח דרך `SafeDrive.sender` הנוכחי.

הרשאת `RECORD_AUDIO`: ‏`MainActivity` מבקש אותה עם הסבר קצר, בפעם הראשונה שצריך (כשמצב הנהיגה דלוק, או בלחיצה הראשונה על העיגול). בלי ההרשאה, כל הקשבה נחשבת לשתיקה ושום דבר לא נשלח. הבקשה תעבור לאשף ההרשאות של בני.

## מסך בדיקה (debug בלבד)

`app/src/debug/.../voice/debug/VoiceDebugActivity.kt`: אייקון נפרד "SafeDrive Voice Debug" בגרסת debug בלבד. הוא מחבר קול ומוח אמיתיים, ושולח 4 הודעות מזויפות (אמא, הודעה ארוכה, קבוצה, ניסיון הזרקה). "שליחה" נרשמת ולא נשלחת. המסך בונה עותק פרטי (`VoiceBrainInstaller.build`) ולא נוגע ב-`SafeDrive`, כך שפאנל התשובות של בני וההתראות האמיתיות לא מושפעים, והכול משוחרר ב-`onDestroy`.
