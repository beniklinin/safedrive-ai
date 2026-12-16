# backend/ – השותף

> **השרת המתארח לא פעיל** (נמחק בכוונה אחרי ההגשה, יחד עם מפתח ה-OpenAI). הקוד נשמר ונבדק ב-CI. האפליקציה רצה כברירת מחדל במצב הדגמה, בלי שרת. כדי להתחבר לשרת חדש: `safedrive.mock=false` ב-`local.properties`.

שרת מתווך ב-**Node.js + TypeScript**, רץ ב-**Railway**. מסתיר את מפתח ה-API, מגביל קצב בקשות, ומספק לאפליקציה:

- `POST /ai` עם `{task, input, context}` והכותרת `x-safedrive-secret`
  - `intent`: זיהוי כוונה (מודל מהיר, JSON מובנה)
  - `draft`: ניסוח תשובה (מודל כותב)
  - `summarize`: סיכום הודעה ארוכה (מודל כותב)
  - `answer`: תשובה חופשית של הנהג ל"להקריא?" / "לענות?" ← `yes | no | later | unclear` (מודל מהיר). מקבל רק את מה שהנהג אמר ואת `context.question`, אף פעם לא את ההודעה. לא מכריע שליחה: "לשלוח?" הוא כלל מקומי באפליקציה.
- `GET /health`: בדיקת חיים ל-Railway

השרת לא שומר נתונים ולא רושם תוכן הודעות ללוג. מפתחות לעולם לא נכנסים לריפו (`.env` נמצא ב-`.gitignore`).

## ספק AI: ‏OpenAI או Claude

| ספק | מפתח | כוונה (`intent`) | ניסוח וסיכום |
| --- | --- | --- | --- |
| OpenAI | `OPENAI_API_KEY` | `gpt-6-luna` | `gpt-6.1-terra` |
| Anthropic | `ANTHROPIC_API_KEY` | `claude-haiku-5-5` | `claude-sonnet-5-5` |

- אם מוגדר רק מפתח אחד, משתמשים בו. אם מוגדרים שניהם, נבחר Anthropic, אלא אם `AI_PROVIDER=openai`.
- בלי אף מפתח השרת לא עולה, ומודיע מה חסר.
- אפשר להחליף את המודלים של OpenAI בלי לשנות קוד: `OPENAI_INTENT_MODEL` ו-`OPENAI_WRITER_MODEL`.
- הפרומפטים, עטיפת הנתונים (הגנה מ-prompt injection) ובדיקת הפלט משותפים לשני הספקים (`src/ai.ts`). כל ספק נמצא בקובץ משלו ב-`src/providers/`.
- ב-OpenAI נשלח `store: false`: התשובות לא נשמרות כ-application state. לוגים לניטור שימוש לרעה נשמרים אצל OpenAI עד 30 יום בכל זאת (חוץ מבחשבון ZDR). ראו [[DECISIONS]].

## הרצה

```bash
cp .env.example .env   # למלא OPENAI_API_KEY (או ANTHROPIC_API_KEY) ו-SAFEDRIVE_SHARED_SECRET
npm install
npm run dev            # http://localhost:8787
```

Node 22.18 ומעלה מריץ קבצי `.ts` ישירות, בלי שלב build. `tsc` משמש רק לבדיקת טיפוסים.

## בדיקות

```bash
npm run lint && npm test
```

`npm test` מריץ בדיקת טיפוסים, unit, ‏e2e (תהליך שרת אמיתי מול APIs מדומים של OpenAI ושל Anthropic), ‏security ו-regression. לא צריך רשת או מפתח.
`E2E_LIVE=1 npm run test:live` ו-`npm run eval` פונים ל-API האמיתי (לפי המפתח ב-`.env`) ועולים כסף.

## השוואת תמלול (#27)

```bash
# 1. ההקלטות (01A.m4a … 15B.m4a, N1–N3) בתיקייה eval/stt/recordings/ (לא ב-git)
# 2. Google: בטלפון, ‏adb push לתיקייה ‎/sdcard/Android/data/com.safedrive/files/stt/‎, ואז "SafeDrive STT Bench" ← הרצה
adb pull /sdcard/Android/data/com.safedrive/files/stt/google.json eval/stt/results/
# 3. OpenAI (gpt-transcribe ו-whisper-1, כמה סנטים). המפתח מגיע מ-Railway ולא מודפס:
railway run --service safedrive-ai -- node eval/stt/openai.ts eval/stt/recordings
# 4. הטבלה
node eval/stt/report.ts > ../docs/STT-COMPARISON.md
```

## Railway

- Root directory: `backend`.
- `railway.json` מגדיר `npm start` ו-healthcheck על `/health`.
- משתני סביבה: `OPENAI_API_KEY` (או `ANTHROPIC_API_KEY`) ו-`SAFEDRIVE_SHARED_SECRET`.
