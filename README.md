# לודו קואלה – איטרציה 3

גרסת איטרציה 3 של משחק ה-Ludo של קבוצת Koala: משחק מלא ל-2–4 שחקנים ברמה הקלה וברמה הבינונית, כולל קוביית Boost, משבצות שאלה והפתעה, לפי סעיף 5.2.1 ב-SDP.

## הרצה

- נדרשת Java 17 ומעלה.
- ה-JAR לא נשמר בגיט. בונים אותו ב-Eclipse: File → Export → Java → Runnable JAR file, עם Launch configuration של `LudoApplication`, בוחרים **Package required libraries into generated JAR** (כדי ש-`lib/h2-2.4.240.jar` ייכנס ל-JAR), ושומרים בשם `LudoKoala.jar`.
- **בהפעלה הראשונה** צריך את הקובץ `koala-seed.key` באותה תיקייה של `LudoKoala.jar`. בלעדיו המשחק מציג הודעה ולא נפתח. אפשר גם להצביע על קובץ במקום אחר: `java -Dkoala.seedKeyFile=<נתיב> -jar LudoKoala.jar`.
- הרצה ב-Windows: לחיצה כפולה על `LudoKoala.jar`, או `java -jar LudoKoala.jar` משורת הפקודה.
- מאגר השאלות `questions.json` נמצא בתיקייה `src` ונארז בתוך ה-JAR. התשובות הנכונות בו מוצפנות, ולכן הוא נקרא רק עם `koala-seed.key`.

### איפה נשמרים הנתונים

| קובץ | מיקום | תוכן |
|---|---|---|
| `koala.mv.db` | `~/.koala-ludo/data/` (ב-Windows: `C:\Users\<שם>\.koala-ludo\data\`) | בסיס הנתונים המוצפן: השאלות וחשבון המנהל |
| `koala-db.key` | `~/.koala-ludo/keys/` | מפתח ההצפנה של בסיס הנתונים |
| `admin-setup.key` | `~/.koala-ludo/keys/` | קוד חד-פעמי להגדרת המנהל הראשון. נמחק אחרי ההגדרה |
| `game_history.csv` | התיקייה של `LudoKoala.jar` | היסטוריית המשחקים (FR-50) |

## Eclipse

1. File → Import → General → Existing Projects into Workspace, ולבחור את התיקייה.
2. לשים את `koala-seed.key` בתיקייה `local-config` שבתיקיית הפרויקט (`local-config/koala-seed.key`). התיקייה לא נכנסת לגיט.
3. להריץ את `Controller.LudoApplication` כ-Java Application.

בדיקות: לחיצה ימנית על התיקייה `test` ← Run As ← JUnit Test (JUnit 5).

הקובץ `.settings/org.eclipse.core.resources.prefs` מגדיר קידוד UTF-8. לא למחוק אותו ולא להכניס אותו ל-`.gitignore`, אחרת הטקסט בעברית ייראה משובש ב-Eclipse על Windows.

## מה כלול

| סיפור משתמש (SDP 5.2.1) | דרישות SRS |
|---|---|
| **איטרציה 1** | |
| 1 – הגדרת והתחלת משחק | FR-01 עד FR-06 |
| 2 – לוח המשחק (רמה קלה) | FR-07 עד FR-11, FR-14 |
| 3 – קובייה ותורות | FR-15 עד FR-20 |
| 4 – תנועת כלים | FR-23 עד FR-27, FR-31 |
| 5 – אכילה והגנה | FR-28, FR-29 |
| 6 – חסימות Double Block | FR-30 עד FR-32 |
| 7 – סיום, דירוג ושעון | FR-45 עד FR-49 |
| **איטרציה 2** | |
| 8 – לוח הרמה הבינונית ומשבצות מיוחדות | FR-07 עד FR-14 |
| 8, 10 – קוביות Boost/UltraBoost ותורות | FR-15 עד FR-22 |
| 9 – מנגנון השאלות | FR-33 עד FR-37 |
| 10 – מנגנון ההפתעות | FR-38 עד FR-44 |

## איטרציה 3 – היסטוריית משחקים וכניסת מנהל (גל)

| דרישה | איפה בקוד |
|---|---|
| FR-50, FR-51 – שמירת כל משחק שהסתיים בקובץ CSV לפי סכמת הקורס | `GameHistoryRepository.save`, `GameHistoryEntry` |
| FR-52 – מסך היסטוריה מהחדש לישן, לצפייה בלבד | `HistoryView`, כפתור "היסטוריית משחקים" במסך הפתיחה |
| FR-53 – קובץ חסר, פגום או שאי אפשר לכתוב אליו | הודעה למשתמש, שורות פגומות מדולגות, המשחק ממשיך |
| FR-54, NFR-03 – כניסת מנהל לפני ניהול השאלות | `AdminLoginDialog`, הממשק `AdminAuthenticator` |

- הקובץ `game_history.csv` נוצר בתיקייה של `LudoKoala.jar` (או בתיקיית הפרויקט כשמריצים מ-Eclipse), עם שורת הכותרות `gameID,difficulty,timestamp,1st_place_name,2nd_place_name,3rd_place_name,4rd_place_name,game_duration`. הקובץ נשמר ב-UTF-8 עם BOM, כדי ש-Excel יציג שמות בעברית.
- חלון הכניסה מסתיר את הסיסמה, מוחק אותה מהזיכרון אחרי הבדיקה, לא מגלה אם שם המשתמש או הסיסמה שגויים, ונחסם אחרי 3 ניסיונות. הבדיקה עצמה נעשית במחלקה שמממשת `AdminAuthenticator` (שמירת הפרטים המוצפנים, NFR-04).
- בדיקות: `GameHistoryRepositoryTest` (14 בדיקות יחידה), `HistoryViewTest`, `AdminLoginDialogTest`, `GameControllerHistoryTest`, `StepCalculationWhiteBoxTest` (WB-05).

## מפתחות והגדרת מנהל

| מפתח | מי יוצר | איפה נשמר | מה קורה אם הוא אבד |
|---|---|---|---|
| `koala-seed.key` (מפתח המאגר) | הצוות, פעם אחת, עם `QuestionSeedTool` | אצל חברי הצוות בלבד, ב-`local-config`, ומועבר עם ה-JAR למי שמתקין. לא נכנס לגיט (`*.key` ו-`/local-config/` ב-`.gitignore`) | אי אפשר לאתחל בסיס נתונים חדש או להוסיף שאלות חדשות מהמאגר. בסיס נתונים קיים ממשיך לעבוד |
| `koala-db.key` (מפתח בסיס הנתונים) | המשחק, בהפעלה הראשונה, עם הרשאות קריאה לבעל החשבון בלבד | `~/.koala-ludo/keys/` | אי אפשר לפתוח את בסיס הנתונים. המשחק לא יוצר מפתח חדש במקומו, כדי לא לדרוס נתונים |

- מגבים את `koala-db.key` יחד עם `koala.mv.db`. גיבוי של אחד בלי השני לא שימושי.
- אם המשחק מודיע שבסיס הנתונים קיים אבל המפתח חסר, לא מוחקים את `koala.mv.db`: מחזירים את המפתח מהגיבוי.
- **המנהל הראשון:** בהפעלה הראשונה המשחק יוצר את `~/.koala-ludo/keys/admin-setup.key`, עם הרשאות לבעל החשבון בלבד. בפעם הראשונה שנכנסים ל"ניהול שאלות" נפתח חלון הגדרת מנהל, ובו מדביקים את השורה השנייה מהקובץ. בלי הקוד אי אפשר ליצור מנהל, כך שרק מי שיש לו גישה לקבצים של המשתמש שהתקין את המשחק יכול להגדיר אותו. אחרי שהמנהל נוצר הקובץ נמחק, והחלון לא מופיע שוב.

## עדכון מאגר השאלות

מוסיפים שאלות (למשל כדי להגיע ל-40) כך:

1. מפענחים את המאגר לקובץ עבודה, מתיקיית הפרויקט (אחרי Build ב-Eclipse):
   ```
   java -cp bin;lib/h2-2.4.240.jar Model.QuestionSeedTool decrypt src/questions.json local-config/questions-plain.json local-config/koala-seed.key
   ```
   (ב-macOS וב-Linux מפרידים ב-`:` במקום `;`.) הכלי שומר קבצים מפוענחים רק בתוך `local-config`.
2. מוסיפים את השאלות ל-`local-config/questions-plain.json`. לכל שאלה חדשה נותנים `id` חדש, גבוה מכל ה-`id` הקיימים. **לא משנים ולא ממחזרים `id` של שאלה קיימת**, כי לפיו המשחק יודע אילו שאלות כבר הוכנסו לכל בסיס נתונים.
3. מצפינים בחזרה, **עם אותו `koala-seed.key`** (מפתח אחר ייצור מאגר שהעותקים הקיימים של המפתח לא פותחים):
   ```
   java -cp bin;lib/h2-2.4.240.jar Model.QuestionSeedTool encrypt local-config/questions-plain.json src/questions.json local-config/koala-seed.key
   ```
4. מריצים את הבדיקות, ומכניסים לגיט רק את `src/questions.json`.

מה קורה בבסיסי נתונים שכבר אותחלו:

- בהפעלה הבאה המשחק משווה את `questions.json` שב-JAR לזה שהוכנס בפעם הקודמת (לפי SHA-256, בלי לפענח). אם הקובץ השתנה, נוספות רק השאלות שה-`id` שלהן עוד לא הוכנס לבסיס הנתונים הזה. הכול קורה בטרנזקציה אחת.
- שאלות קיימות לא משתנות ולא נמחקות. מה שהמנהל ערך נשאר, ושאלה שהמנהל מחק לא חוזרת.
- השאלות החדשות מקבלות מספר חדש מבסיס הנתונים, כך שהן לא מתנגשות בשאלות שהמנהל הוסיף.
- תיקון של שאלה קיימת ב-`questions.json` מגיע רק להתקנות חדשות. בהתקנה קיימת מתקנים אותה ממסך ניהול השאלות.
- כדי להוסיף את השאלות החדשות צריך את `koala-seed.key` בהפעלה הזו. אם הוא חסר, המשחק עולה עם השאלות הקיימות ומנסה שוב בהפעלה הבאה.
- הטבלה `seed_questions` שומרת אילו שאלות מהמאגר כבר הוכנסו. בבסיסי נתונים שנוצרו לפני שהיא נוספה, המשחק ממלא אותה פעם אחת לפי הסימון `questions-seed-v1`.

## ארכיטקטורה

- **Model** – כל חוקי המשחק והנתונים. לא תלוי ב-Swing או ב-AWT.
- **View** – המסכים, הלוח והחלונות הקופצים. אין בו לוגיקת משחק.
- **Controller** – מקבל את פעולות המשתמש, מפעיל את המודל ומחליף מסכים.

תבניות עיצוב:
ארבע התבניות של איטרציה 2 (מטלה 5 סעיף 2, תבנית אחת לכל סטודנט) מפורטות בקובץ תבניות העיצוב של הקבוצה:
- **Factory Method** (עומר) – `BoardFactory` היא ה-Creator עם המתודה המופשטת `createLayout()`, ו-`EasyBoardFactory` ו-`MediumBoardFactory` מחזירות את `EasyBoardLayout` או `MediumBoardLayout`. תהליך הבנייה המשותף (`build`) כתוב פעם אחת, כולל פיזור משבצות ההגנה וההפתעה (FR-07 עד FR-14).
- **Observer** (דיאנה) – `GameListener`: מסך המשחק והבקר נרשמים ל-`GameEngine` ומתעדכנים אחרי כל שינוי, כך שהמודל לא מכיר את התצוגה. באיטרציה 2 נוספו האירועים `onQuestionRequested` ו-`onQuestionAnswered` (הבקר פותח את `QuestionDialog`) ו-`onSurpriseDrawn`.
- **Strategy** (דור) – `SurpriseStrategy`: לכל אחת משש ההפתעות (`SurpriseType`) יש מחלקה משלה ב-`SurpriseStrategies`, והמנוע בוחר אותה לפי ההגרלה של `SurpriseSelector` (FR-38 עד FR-44), בלי `switch` על סוג ההפתעה.
- **Template Method** (גל) – `DiceThrow`, מפורט בהמשך.

תבניות נוספות בקוד:
- **Facade** – `GameEngine`: נקודת כניסה אחת לחוקים (`rollDice`, `movePiece`), והבקר לא צריך להכיר את מחלקות החוקים.
- **Facade** – `SoundManager`: המסכים קוראים רק ל-`play(...)` ולמתגי המוזיקה והצלילים, ולא מכירים את Java Sound.
- **Null Object** – `GameSounds.silent()`: מימוש שקט של אותו ממשק. משמש בבדיקות ובכל מקום שאין בו צורך בסאונד, כך שהקוד לא בודק `null`.
- **Template Method** (גל) – `DiceThrow`: כל הטלה עוברת אותו רצף, שמוגדר פעם אחת במתודה `final perform()`: קובייה רגילה, קוביית מכפיל, חישוב צעדים (FR-16, FR-17) וחוק ה-6 (FR-19, FR-20). תתי-המחלקות משנות רק את השלבים שמשתנים:
  - `StepDieThrow` – רמה קלה, בלי קוביית מכפיל.
  - `MultiplierDieThrow` – Boost ברמה הבינונית, UltraBoost ברמה הקשה.
  - `SurpriseUltraBoostThrow` – ההטלה המיוחדת מההפתעה (FR-21). דורסת את ה-hook `countsTowardSixStreak()`, כך שההטלה לא נספרת ברצף ה-6 ולא מתבטלת.

## מוזיקה וצלילים

- מוזיקת רקע בלופ, וצלילים להטלת קובייה, לכל משבצת שהכלי עובר ולסיום המשחק.
- כפתור "מוזיקה" במסך הפתיחה ובמסך המשחק, וכפתור "צלילים" במסך המשחק. ההגדרה משותפת לכל המסכים בזמן ההרצה.
- כל הצלילים נוצרים בקוד (`SoundSynthesizer`), בלי קבצי שמע: אין נתיבים חיצוניים (NFR-07) ואין זכויות יוצרים על הקלטות.
- ההשמעה רצה ב-thread נפרד ולא מקפיאה את הממשק. במחשב בלי התקן שמע המשחק פשוט רץ בשקט (NFR-01).
- הסאונד שייך לשכבת ה-View: המודל לא יודע עליו. הבקר מעביר את `GameSounds` למסכים, והבדיקות משתמשות במימוש השקט כדי לא להשמיע מוזיקה בזמן הרצת JUnit.

כל הפרמטרים שמשתנים בין רמות נמצאים ב-`Difficulty`, והחוקים המשותפים לכל הרמות נמצאים ב-`GameRules` (NFR-05). גם קוביית המכפיל של כל רמה מוגדרת שם (`multiplierDie`): בקלה `NONE`, בבינונית `BOOST`, בקשה `ULTRA_BOOST`.

## איטרציה 2 – פירוט לפי חלקים

### קוביות ותורות (גל)

| דרישה | איפה בקוד |
|---|---|
| FR-15 – קוביות Boost ו-UltraBoost | `MultiplierDie`, `Dice.rollMultiplier` |
| FR-16, FR-17 – חישוב צעדים: מכפלה במסלול, קובייה רגילה בלבד במסלול הבית | `DiceRoll.trackSteps/homePathSteps`, `MoveValidator.stepsFor` |
| FR-19, FR-20 – חוק ה-6 לפי הקובייה הרגילה בלבד | `DiceRoll.isSix`, `TurnManager.afterRoll` |
| FR-21, FR-44 – הטלת UltraBoost מיוחדת | `TurnManager.grantSpecialRoll`, `SurpriseUltraBoostThrow` |
| FR-25 – הפתעה בשרשרת שייכת לבעל הכלי | `TurnState.deferSpecialRoll`, דחייה ב-`TurnManager.passTurn` |
| FR-22, FR-43 – הפסד התור הבא | `TurnManager.loseNextTurn`, דילוג ב-`TurnManager.passTurn` |

**ממשק למנגנון ההפתעות:** ההפתעות משנות תורות רק דרך שתי מתודות: `TurnManager.grantSpecialRoll(state, player)` ו-`TurnManager.loseNextTurn(state, player)`. בשתיהן `player` הוא בעל הכלי שנחת על ההפתעה, גם כשהכלי הגיע אליה בשרשרת (למשל כלי יריב שהוזז לאחור ב-FR-40). קוראים להן בזמן הנחיתה על המשבצת, לפני שהמהלך מסתיים. את שאר ההחלטות (מתי ההטלה המיוחדת מגיעה, ביטול ההטלה הנוספת, דילוג על התור) `GameEngine` ו-`TurnManager` כבר מבצעים.

**החלטות שלנו שלא כתובות בקבצי הקורס:**
- אם כלי של יריב מקבל בשרשרת הטלת UltraBoost, אי אפשר לתת לו אותה "מיד" באמצע תור של שחקן אחר. לכן היא הופכת להטלה הראשונה בתור הבא שלו, והפסד תור מבטל אותה (FR-22).
- אם המהלך שהגיע למשבצת ההפתעה בוצע עם 6, ההטלה הנוספת מה-6 נשמרת ומגיעה אחרי ההטלה המיוחדת (לפי FR-19, הזכאות להטלה נוספת נשמרת).

### לוח הרמה הבינונית (עומר)

| דרישה | איפה בקוד |
|---|---|
| FR-07 – לוח 17×17 עם המסלול הנוסף | `MediumBoardLayout`, `MediumBoardFactory` |
| FR-10, FR-11 – 8 חצים ו-8 משבצות הגנה | `Difficulty.MEDIUM`, `BoardFactory.build` |
| FR-13, FR-14 – 2 משבצות הפתעה מוגנות במיקום אקראי, בלי חפיפות | `BoardFactory.build` |

### מנגנון השאלות (דיאנה)

| דרישה | איפה בקוד |
|---|---|
| FR-12, FR-14 – 6 משבצות שאלה, 2 מכל רמה, במיקום אקראי | `QuestionSquarePlacer` |
| FR-33, FR-34 – זיהוי רמה לפי צבע והגרלת שאלה מתאימה | `QuestionLevel`, `QuestionRepository.findRandom` |
| FR-35, FR-36 – הצגת השאלה ובדיקת התשובה | `QuestionDialog`, `QuestionService` |
| FR-37 – 1/2/3 צעדים קדימה או אחורה לפי הרמה | `QuestionMovementRules` |

מאגר השאלות (`src/questions.json`) כולל 36 שאלות: 12 בכל רמה.

### מנגנון ההפתעות (דור)

| דרישה | איפה בקוד |
|---|---|
| FR-38 – הגרלה 10/10/10/30/30/10 | `SurpriseSelector` |
| FR-39 עד FR-44 – שש ההפתעות | `SurpriseStrategies`, `SurpriseMovement` |
| FR-25 – תגובות שרשרת בין שאלות והפתעות | `GameEngine` |

## חלוקת הקבצים לפי משימות ה-SDP

החלוקה מאפשרת לכל אחד להכניס ל-GitHub את החלק שלו ב-Pull Request נפרד (SDP 5.3.4, תנאי 2).

| חבר צוות | קבצים | דרישות |
|---|---|---|
| דור | `Controller/*`, `View/*`, קבצי Eclipse. איטרציה 2: `SurpriseStrategy`, `SurpriseStrategies`, `SurpriseSelector`, `SurpriseType`, `SurpriseMovement`, `SurpriseResolution`, `SurpriseEvent` | 3.4.1–3.4.2, FR-01–05, FR-15, FR-23, FR-48–49 (צד התצוגה), FR-38–44 |
| עומר | `Difficulty`, `GameRules`, `SetupValidator`, `Player`, `PlayerColor`, `Piece`, `Position`, `Cell`, `CellType`, `Board`, `BoardFactory`, `InteractionRules`. איטרציה 2: `BoardLayout`, `EasyBoardFactory`, `EasyBoardLayout`, `MediumBoardFactory`, `MediumBoardLayout` | FR-01–14, FR-28–30, FR-32 |
| גל | `Dice`, `DiceRoll`, `TurnManager`, `RankingManager`, `GameClock`, `GameResult`, `GameListener`, `GameEngine` (זרימת התור). איטרציה 2: `MultiplierDie`, `DiceThrow` ותתי-המחלקות שלה, `ThrowResult`, `TurnState` | FR-15–22, FR-45–48 |
| דיאנה | `MoveValidator`, `Move`, `GameState`, `GameEngine` (ביצוע מהלך ואכילה). איטרציה 2: `Question`, `QuestionLevel`, `QuestionRepository`, `QuestionService`, `QuestionMovementRules`, `QuestionSquarePlacer`, `View/QuestionDialog`, `questions.json` | FR-23–27, FR-31, FR-33–37 |
