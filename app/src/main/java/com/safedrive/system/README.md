# system/ – בני
קריאת התראות (NotificationListenerService), שליחת תשובה (RemoteInput), Bluetooth, שירות Drive Mode.

| קובץ | מה הוא עושה |
| --- | --- |
| `SafeDriveNotificationListener` | מקבל התראות וואטסאפ ו-SMS ומעביר הודעות חדשות ל-`SafeDrive.brain.onMessage` |
| `NotificationParser` | לוגיקה טהורה: איזו התראה היא הודעה חדשה (בלי סיכום, בלי הודעה של המשתמש, בלי כפילויות) |
| `ReplyRegistry` | מזהה הודעה ← פעולת התשובה. בזיכרון בלבד, ורשומה פגה אחרי 10 דקות |
| `NotificationReplySender` | מממש את `MessageSender`: שולח תשובה דרך RemoteInput |
| `NotificationAccess` | בדיקת גישה להתראות ופתיחת מסך ההגדרות |

פאנל בדיקה ל-debug בלבד: `app/src/debug/java/com/safedrive/system/DebugReplyActivity.kt`.
