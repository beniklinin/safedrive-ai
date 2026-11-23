# system/ – בני
קריאת התראות (NotificationListenerService), שליחת תשובה (RemoteInput), Bluetooth, שירות Drive Mode.

| קובץ | מה הוא עושה |
| --- | --- |
| `SafeDriveNotificationListener` | מקבל התראות וואטסאפ ו-SMS ומעביר הודעות חדשות ל-`SafeDrive.brain.onMessage` |
| `NotificationParser` | לוגיקה טהורה: איזו התראה היא הודעה חדשה (בלי סיכום, בלי הודעה של המשתמש, בלי כפילויות, בלי התראות סטטוס קבועות של האפליקציה) |
| `ReplyRegistry` | מזהה הודעה ← פעולת התשובה. בזיכרון בלבד, ורשומה פגה אחרי 10 דקות. רשומה אחת לכל שיחה: מזהה של הודעה ישנה באותה שיחה מוביל לפעולת התשובה העדכנית |
| `NotificationReplySender` | מממש את `MessageSender`: שולח תשובה דרך RemoteInput |
| `RecentReplies` | זוכר לדקה (hash בלבד, בלי טקסט) אילו תשובות נשלחו, כדי שההתראה ש-WhatsApp מפרסמת מחדש עם התשובה שלנו לא תיחשב להודעה חדשה. כל תשובה מתאימה לפרסום אחד (לפי הזמן שלו), כך שאם איש הקשר כותב אחר כך את אותן מילים, ההודעה שלו כן עוברת |
| `NotificationAccess` | בדיקת גישה להתראות ופתיחת מסך ההגדרות |
| `DriveModeLogic` | חוקי Drive Mode, לוגיקה טהורה: רכב, ידני, מכשיר אחר, החלפת רכב |
| `DriveModeController` | מקור האמת היחיד: מצב, קריאה ל-`brain.driveMode(on)`, הפעלה ועצירה של השירות |
| `DriveModeService` | שירות רקע (Foreground Service) עם התראה קבועה וכפתור "כבה". מסוג `microphone` כשמותר, כדי להקשיב גם כשהמסך כבוי |
| `CarConnectionReceiver` | חיבור וניתוק Bluetooth (ACL), גם כשהאפליקציה סגורה |
| `ManualTimer` | לוגיקה טהורה: מתי מצב נהיגה ידני נכבה לבד (60 דקות, לחיצה על העיגול מאפסת) |
| `DriveModeTimeoutReceiver` | ה-alarm שמכבה מצב נהיגה ידני כשהזמן נגמר (לא exported) |
| `Features` | איזו פונקציה כבויה בגלל הרשאה חסרה (`PermissionState`, ‏`Features.missing`). לוגיקה טהורה |
| `SettingsStore` | הגדרות האפליקציה (SharedPreferences ‏"settings", מתגים בלבד, בלי תוכן ובלי שמות): האשף הסתיים, אפליקציות פעילות, השתקת קבוצות |
| `MessageFilter` | לוגיקה טהורה: האם הודעה עוברת למוח לפי ההגדרות (אפליקציה כבויה, קבוצה מושתקת) |
| `CarStore` | הרכב שנבחר, המצב הנוכחי ומועד הכיבוי של מצב ידני (SharedPreferences, בלי תוכן הודעות) |
| `BluetoothAccess` | הרשאת `BLUETOOTH_CONNECT`, מכשירים מותאמים, ובדיקה אם הרכב מחובר |

פאנל בדיקה ל-debug בלבד: `app/src/debug/java/com/safedrive/system/DebugReplyActivity.kt`.
