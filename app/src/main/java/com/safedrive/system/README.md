# system/ – בני
קריאת התראות (NotificationListenerService), שליחת תשובה (RemoteInput), Bluetooth, שירות Drive Mode.

| קובץ | מה הוא עושה |
| --- | --- |
| `SafeDriveNotificationListener` | מקבל התראות וואטסאפ ו-SMS ומעביר הודעות חדשות ל-`SafeDrive.brain.onMessage` |
| `NotificationParser` | לוגיקה טהורה: איזו התראה היא הודעה חדשה (בלי סיכום, בלי הודעה של המשתמש, בלי כפילויות, בלי התראות סטטוס קבועות של האפליקציה) |
| `ReplyRegistry` | מזהה הודעה ← פעולת התשובה. בזיכרון בלבד, ורשומה פגה אחרי 10 דקות |
| `NotificationReplySender` | מממש את `MessageSender`: שולח תשובה דרך RemoteInput |
| `NotificationAccess` | בדיקת גישה להתראות ופתיחת מסך ההגדרות |
| `DriveModeLogic` | חוקי Drive Mode, לוגיקה טהורה: רכב, ידני, מכשיר אחר, החלפת רכב |
| `DriveModeController` | מקור האמת היחיד: מצב, קריאה ל-`brain.driveMode(on)`, הפעלה ועצירה של השירות |
| `DriveModeService` | שירות רקע (Foreground Service) עם התראה קבועה וכפתור "כבה". מסוג `microphone` כשמותר, כדי להקשיב גם כשהמסך כבוי |
| `CarConnectionReceiver` | חיבור וניתוק Bluetooth (ACL), גם כשהאפליקציה סגורה |
| `CarStore` | הרכב שנבחר והמצב הנוכחי (SharedPreferences, בלי תוכן הודעות) |
| `BluetoothAccess` | הרשאת `BLUETOOTH_CONNECT`, מכשירים מותאמים, ובדיקה אם הרכב מחובר |

פאנל בדיקה ל-debug בלבד: `app/src/debug/java/com/safedrive/system/DebugReplyActivity.kt`.
