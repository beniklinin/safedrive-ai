# backend/ – השותף

שרת מתווך ב-**Node.js + TypeScript**, רץ ב-**Railway**. מסתיר את מפתח ה-API, מגביל קצב בקשות, ומספק לאפליקציה:

- `POST /ai` עם `{task, input, context}` והכותרת `x-safedrive-secret`
  - `intent`: זיהוי כוונה (Claude Haiku 5.5, JSON מובנה)
  - `draft`: ניסוח תשובה (Claude Sonnet 5.5)
  - `summarize`: סיכום הודעה ארוכה (Claude Sonnet 5.5)
- `GET /health`: בדיקת חיים ל-Railway

השרת לא שומר נתונים ולא רושם תוכן הודעות ללוג. מפתחות לעולם לא נכנסים לריפו (`.env` נמצא ב-`.gitignore`).

## הרצה

```bash
cp .env.example .env   # למלא ANTHROPIC_API_KEY ו-SAFEDRIVE_SHARED_SECRET
npm install
npm run dev            # http://localhost:8787
```

Node 22.18 ומעלה מריץ קבצי `.ts` ישירות, בלי שלב build. `tsc` משמש רק לבדיקת טיפוסים.

## בדיקות

```bash
npm run lint && npm run typecheck && npm test
```

`npm test` מריץ unit, ‏e2e (תהליך שרת אמיתי מול API מדומה של Anthropic), security ו-regression. לא צריך רשת או מפתח.
`E2E_LIVE=1 npm run test:live` ו-`npm run eval` פונים ל-API האמיתי ועולים כסף.

## Railway

Root directory: `backend/`. ‏`railway.json` מגדיר `npm start` ו-healthcheck על `/health`.
משתני סביבה: `ANTHROPIC_API_KEY`, `SAFEDRIVE_SHARED_SECRET`.
