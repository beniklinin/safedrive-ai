# voice/ – השותף

תמלול, הקראה, עצירה באמצע. המימוש של `Voice` נמצא ב-`brain/VoiceController.kt`.

| קובץ | מה יש בו |
| --- | --- |
| `AndroidSpeechInput.kt` | זיהוי דיבור בעברית (`he-IL`) עם צפצוף התחלה. שתיקה = `null`. |
| `AndroidTts.kt` | הקראה בעברית במנוע של המכשיר. |
| `AudioFocusManager.kt` | משתיק מוזיקה וניווט בזמן הקשבה והקראה. |
| `VoiceBrainInstaller.kt` | מחליף את הדמה ב-`SafeDrive` בקול ובמוח האמיתיים. |

## חיבור לאפליקציה

החלקים האמיתיים צריכים `Context`, ולכן מחברים אותם בשורה אחת, למשל ב-`MainActivity.onCreate()`:

```kotlin
VoiceBrainInstaller.install(this)
```

עד שמישהו קורא לזה, `SafeDrive` ממשיך עם `MockBrain` / `MockVoice`. המוח תמיד שולח דרך `SafeDrive.sender` הנוכחי.
דורש הרשאת `RECORD_AUDIO` (באשף ההרשאות). בלעדיה, כל הקשבה נחשבת לשתיקה.

## מסך בדיקה (debug בלבד)

`app/src/debug/.../voice/debug/VoiceDebugActivity.kt`: אייקון נפרד "SafeDrive Voice Debug" בגרסת debug בלבד. הוא מחבר קול ומוח אמיתיים, ושולח 4 הודעות מזויפות (אמא, הודעה ארוכה, קבוצה, ניסיון הזרקה). "שליחה" נרשמת ולא נשלחת. המסך בונה עותק פרטי (`VoiceBrainInstaller.build`) ולא נוגע ב-`SafeDrive`, כך שפאנל התשובות של בני וההתראות האמיתיות לא מושפעים, והכול משוחרר ב-`onDestroy`.
