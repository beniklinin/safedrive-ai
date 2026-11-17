# backend/ – השותף
שרת מתווך ב-Node.js + TypeScript, נפרס ב-Railway. מסתיר את מפתחות ה-API, מגביל שימוש לכל משתמש, והוא היחיד שניגש ל-Supabase (מסד נתונים בלבד) ולספקי ה-AI.
מפתחות לעולם לא נכנסים לריפו (`.env` נמצא ב-`.gitignore`).

עדיין אין כאן קוד. השלד (Fastify, ‏`GET /health`, ‏Vitest, ‏`railway.json`) ייבנה כשהעבודה על השרת תתחיל. ראו [[DECISIONS]] ב-`docs/`.
