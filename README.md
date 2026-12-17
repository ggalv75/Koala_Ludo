לודו קואלה – איטרציה 3

גרסת איטרציה 3 של משחק ה-Ludo של קבוצת Koala: משחק מלא ל-2–4 שחקנים ברמה הקלה וברמה הבינונית, כולל קוביית Boost, משבצות שאלה והפתעה, לפי סעיף 5.2.1 ב-SDP.

הרצה

נדרשת Java 17 ומעלה.

ה-JAR לא נשמר בגיט. בונים אותו ב-Eclipse: File → Export → Java → Runnable JAR file, עם Launch configuration של LudoApplication, בוחרים Package required libraries into generated JAR (כדי ש-lib/h2-2.4.240.jar ייכנס ל-JAR), ושומרים בשם LudoKoala.jar.

הרצה ב-Windows: לחיצה כפולה על LudoKoala.jar, או java -jar LudoKoala.jar משורת הפקודה.

המשחק קורא את questions.enc בלבד. הקובץ מוצפן ב־AES-256-GCM ומפוענח בזיכרון. טביעת SHA-256 מחושבת על תוכן ה־JSON לאחר אימות ופענוח, לשמירת התאימות למאגרים קודמים.

איפה נשמרים הנתונים

קובץ

מיקום

תוכן

koala.mv.db

~/.koala-ludo/data/ (ב-Windows: C:\Users\<שם>\.koala-ludo\data\)

בסיס הנתונים המוצפן: השאלות וחשבון המנהל

koala-db.key

~/.koala-ludo/keys/

מפתח ההצפנה של בסיס הנתונים

admin-setup.key

~/.koala-ludo/keys/

קוד חד-פעמי להגדרת המנהל הראשון. נמחק אחרי ההגדרה

game_history.csv

~/.koala-ludo/history/ (ב-Windows: C:\Users\<שם>\.koala-ludo\history\)

היסטוריית המשחקים (FR-50)

Eclipse

File → Import → General → Existing Projects into Workspace, ולבחור את התיקייה.

להריץ את Controller.LudoApplication כ-Java Application.

בדיקות: לחיצה ימנית על התיקייה test ← Run As ← JUnit Test (JUnit 5).

הקובץ .settings/org.eclipse.core.resources.prefs מגדיר קידוד UTF-8. לא למחוק אותו ולא להכניס אותו ל-.gitignore, אחרת הטקסט בעברית ייראה משובש ב-Eclipse על Windows.

מה כלול

סיפור משתמש (SDP 5.2.1)

דרישות SRS

איטרציה 1



1 – הגדרת והתחלת משחק

FR-01 עד FR-06

2 – לוח המשחק (רמה קלה)

FR-07 עד FR-11, FR-14

3 – קובייה ותורות

FR-15 עד FR-20

4 – תנועת כלים

FR-23 עד FR-27, FR-31

5 – אכילה והגנה

FR-28, FR-29

6 – חסימות Double Block

FR-30 עד FR-32

7 – סיום, דירוג ושעון

FR-45 עד FR-49

איטרציה 2



8 – לוח הרמה הבינונית ומשבצות מיוחדות

FR-07 עד FR-14

8, 10 – קוביות Boost/UltraBoost ותורות

FR-15 עד FR-22

9 – מנגנון השאלות

FR-33 עד FR-37

10 – מנגנון ההפתעות

FR-38 עד FR-44

איטרציה 3 – היסטוריית משחקים וכניסת מנהל (גל)

דרישה

איפה בקוד

FR-50, FR-51 – שמירת כל משחק שהסתיים בקובץ CSV לפי סכמת הקורס

GameHistoryRepository.save, GameHistoryEntry

FR-52 – מסך היסטוריה מהחדש לישן, לצפייה בלבד

HistoryView, כפתור "היסטוריית משחקים" במסך הפתיחה

FR-53 – קובץ חסר, פגום או שאי אפשר לכתוב אליו

הודעה למשתמש, שורות פגומות מדולגות, המשחק ממשיך

FR-54, NFR-03 – כניסת מנהל לפני ניהול השאלות

AdminLoginDialog, הממשק AdminAuthenticator

- הקובץ `game_history.csv` נוצר בתיקייה `~/.koala-ludo/history/` של המשתמש (גם כשמריצים מ-Eclipse), ליד בסיס הנתונים. כך לכל מחשב יש היסטוריה משלו, ו-ZIP של תיקיית ה-JAR לא מעביר משחקים ממחשב אחר. מעבר מגרסה קודמת: בהפעלה הראשונה, אם במחשב עדיין אין היסטוריה ונמצא `game_history.csv` ישן ליד `LudoKoala.jar` (או בתיקיית הפרויקט כשמריצים מ-Eclipse), המשחקים שבו מועברים פעם אחת עם אותם מספרי משחק, והקובץ הישן מקבל את השם `game_history.csv.migrated` כדי שלא יועבר שוב. גיבוי קיים לא נדרס: אם השם תפוס, הקובץ מקבל את השם הפנוי הבא (`game_history.csv.2.migrated` וכן הלאה). כדי להתחיל היסטוריה נקייה מוחקים את `~/.koala-ludo/history/game_history.csv`. לא לצרף `game_history.csv` ל-ZIP של ההגשה. הקובץ נוצר עם שורת הכותרות של קובץ התבנית של הקורס (History-DataBase Template - Game.csv): `gameID,difficulty,timestamp(DD/MM/YYYY; HH:MM:SS),1st_place_name,2nd_place_name,3rd_place_name,4rd_place_name,game_duration(HH:MM:SS)`. קובץ שנוצר בגרסה קודמת, עם הכותרות הקצרות או עם `game_duration - HH:MM:SS`, עדיין נקרא. רשומה פגומה לא מוצגת, ושאר הרשומות מוצגות (FR-53). פגומה היא רשומה עם תאריך שלא קיים (למשל 31/02), מזהה שאינו מספר חיובי, משך שאינו HH:MM:SS, פחות משני שחקנים או מקום ריק באמצע, אותו שם פעמיים, מזהה שכבר הופיע בשורה קודמת, מרכאות שבורות, או בתים שאינם UTF-8 (למשל אחרי שמירה מחדש ב-Excel בקידוד Windows עברית). שורה כזו לא מפילה את הקריאה ולא מונעת שמירת משחקים חדשים. הקובץ נשמר ב-UTF-8 עם BOM, כדי ש-Excel יציג שמות בעברית. כדי ששני עותקים של המשחק שרצים יחד לא יקבלו אותו מזהה, כל שמירה נועלת את הקובץ `game_history.csv.lock` שבאותה תיקייה.

חלון הכניסה מסתיר את הסיסמה, מוחק אותה מהזיכרון אחרי הבדיקה, לא מגלה אם שם המשתמש או הסיסמה שגויים, ונחסם אחרי 3 ניסיונות. הבדיקה עצמה נעשית במחלקה שמממשת AdminAuthenticator (גיבוב סיסמאות באמצעות PBKDF2).

בדיקות: GameHistoryRepositoryTest (35 בדיקות יחידה), HistoryViewTest, AdminLoginDialogTest, GameControllerHistoryTest, StepCalculationWhiteBoxTest (WB-05).

מפתח בסיס הנתונים והגדרת מנהל

קובץ

תפקיד

יצירה ומיקום

koala-db.key

מפתח להצפנת בסיס הנתונים H2

נוצר אוטומטית בהפעלה הראשונה ב-~/.koala-ludo/keys/

admin-setup.key

קוד חד-פעמי להגדרת המנהל הראשון

נוצר אוטומטית באותה תיקייה ונמחק אחרי הגדרת המנהל

יש לגבות את koala-db.key יחד עם koala.mv.db. אם מפתח בסיס הנתונים חסר, המשחק אינו יוצר מפתח חדש במקום הישן כדי למנוע אובדן נתונים.

בהפעלה הראשונה נוצר קוד admin-setup.key. כדי ליצור את חשבון המנהל הראשון יש להזין את הקוד במסך ההגדרה. לאחר יצירת המנהל, הקובץ נמחק. שחקן רגיל אינו יכול לבצע פעולות ניהול בלי אימות והרשאה בשכבת ה-Model.

גבולות ההגנה על המידע (NFR-04)

ממשק המשחק מקבל שאלה ואפשרויות ללא סימון התשובה הנכונה. ה-Model בודק את הבחירה ואוכף הרשאות לניהול. הצפנת H2 מגינה על הקובץ המקומי בלבד. ההצפנה מונעת קריאה ישירה של התשובות ב־JAR. המפתח כלול ביישום וניתן לחילוץ. קובץ המקור גלוי למי שמחזיק בקוד. אין להשתמש במפתח זה להגנה על מידע פרטי. קוד ההגדרה הראשוני זמין למי שיש לו גישה לקובצי חשבון מערכת ההפעלה, ולכן על הגורם המורשה להשלים את ההגדרה לפני מסירת המשחק לשחקנים.

עדכון מאגר השאלות

עורכים את authoring/questions.json מחוץ לנתיב המשאבים. שומרים על מזהים יציבים ועל correctOptionIndex בטווח 0–3. מריצים את Model.QuestionSeedTool מתוך test כ־Java Application משורש הפרויקט ומרעננים ב־F5. מעדכנים יחד את המקור ואת src/questions.enc. אין לערוך את הקובץ המוצפן ידנית. בהפעלה רגילה אין צורך בכלי או בקובץ מפתח חיצוני למאגר. לפני הפצה יש לוודא שרק questions.enc נכלל ב־JAR, ללא קובץ המקור או מחלקות הבדיקות.

לשאלה חדשה מקצים מזהה חדש שלא נעשה בו שימוש. אין למחזר מזהים.

כדי להוסיף שאלה, מוסיפים אותה למערך questions ושומרים את הקובץ.

לעדכון שאלה קיימת משאירים את מזהה המקור שלה ללא שינוי. בהפעלה הבאה המערכת מוסיפה שאלות חדשות ומעדכנת שאלות מקוריות שלא נערכו. מזהה השאלה המקומי נשמר. מחיקות, תוספות ועריכות של המנהל נשמרות בחשבון מערכת ההפעלה המקומי ואינן משנות את קובץ ההפצה.

הטבלה seed_questions מקשרת בין מזהה המקור למזהה המקומי ושומרת טביעת SHA-256 של תוכן השאלה וסימון עריכת מנהל. עדכון השאלות וסימון גרסת הקובץ נעשים בטרנזקציה אחת. העדכון הראשון רץ גם אם הגרסה הקודמת כבר קראה את קובץ השאלות החדש.

במעבר מהגרסה הישנה המערכת משווה את התוכן המקומי לגרסאות המקור לפני ואחרי PR 38 לפי מזהה המקור. תוכן לא מזוהה נשמר כעריכה מקומית. ללא היסטוריית עריכות אין דרך להבחין בין עותק מקורי לבין עריכה ישנה שזהה בדיוק לאחת מגרסאות המקור. אין לעדכן את LegacySeed כשעורכים את המאגר בעתיד.

ארכיטקטורה

Model – כל חוקי המשחק והנתונים. לא תלוי ב-Swing או ב-AWT.

View – המסכים, הלוח והחלונות הקופצים. אין בו לוגיקת משחק.

Controller – מקבל את פעולות המשתמש, מפעיל את המודל ומחליף מסכים.

תבניות עיצוב:
ארבע התבניות של איטרציה 2 (מטלה 5 סעיף 2, תבנית אחת לכל סטודנט) מפורטות בקובץ תבניות העיצוב של הקבוצה:

Factory Method (עומר) – BoardFactory היא ה-Creator עם המתודה המופשטת createLayout(), ו-EasyBoardFactory ו-MediumBoardFactory מחזירות את EasyBoardLayout או MediumBoardLayout. תהליך הבנייה המשותף (build) כתוב פעם אחת, כולל פיזור משבצות ההגנה וההפתעה (FR-07 עד FR-14).

Observer (דיאנה) – GameListener: מסך המשחק והבקר נרשמים ל-GameEngine ומתעדכנים אחרי כל שינוי, כך שהמודל לא מכיר את התצוגה. באיטרציה 2 נוספו האירועים onQuestionRequested ו-onQuestionAnswered (הבקר פותח את QuestionDialog) ו-onSurpriseDrawn.

Strategy (דור) – SurpriseStrategy: לכל אחת משש ההפתעות (SurpriseType) יש מחלקה משלה ב-SurpriseStrategies, והמנוע בוחר אותה לפי ההגרלה של SurpriseSelector (FR-38 עד FR-44), בלי switch על סוג ההפתעה.

Template Method (גל) – DiceThrow, מפורט בהמשך.

תבניות נוספות בקוד:

Facade – GameEngine: נקודת כניסה אחת לחוקים (rollDice, movePiece), והבקר לא צריך להכיר את מחלקות החוקים.

Facade – SoundManager: המסכים קוראים רק ל-play(...) ולמתגי המוזיקה והצלילים, ולא מכירים את Java Sound.

Null Object – GameSounds.silent(): מימוש שקט של אותו ממשק. משמש בבדיקות ובכל מקום שאין בו צורך בסאונד, כך שהקוד לא בודק null.

Template Method (גל) – DiceThrow: כל הטלה עוברת אותו רצף, שמוגדר פעם אחת במתודה final perform(): קובייה רגילה, קוביית מכפיל, חישוב צעדים (FR-16, FR-17) וחוק ה-6 (FR-19, FR-20). תתי-המחלקות משנות רק את השלבים שמשתנים:

StepDieThrow – רמה קלה, בלי קוביית מכפיל.

MultiplierDieThrow – Boost ברמה הבינונית, UltraBoost ברמה הקשה.

SurpriseUltraBoostThrow – ההטלה המיוחדת מההפתעה (FR-21). דורסת את ה-hook countsTowardSixStreak(), כך שההטלה לא נספרת ברצף ה-6 ולא מתבטלת.

מוזיקה וצלילים

מוזיקת רקע בלופ, וצלילים להטלת קובייה, לכל משבצת שהכלי עובר ולסיום המשחק.

כפתור "מוזיקה" במסך הפתיחה ובמסך המשחק, וכפתור "צלילים" במסך המשחק. ההגדרה משותפת לכל המסכים בזמן ההרצה.

כל הצלילים נוצרים בקוד (SoundSynthesizer), בלי קבצי שמע: אין נתיבים חיצוניים (NFR-07) ואין זכויות יוצרים על הקלטות.

ההשמעה רצה ב-thread נפרד ולא מקפיאה את הממשק. במחשב בלי התקן שמע המשחק פשוט רץ בשקט (NFR-01).

הסאונד שייך לשכבת ה-View: המודל לא יודע עליו. הבקר מעביר את GameSounds למסכים, והבדיקות משתמשות במימוש השקט כדי לא להשמיע מוזיקה בזמן הרצת JUnit.

כל הפרמטרים שמשתנים בין רמות נמצאים ב-Difficulty, והחוקים המשותפים לכל הרמות נמצאים ב-GameRules (NFR-05). גם קוביית המכפיל של כל רמה מוגדרת שם (multiplierDie): בקלה NONE, בבינונית BOOST, בקשה ULTRA_BOOST.

איטרציה 2 – פירוט לפי חלקים

קוביות ותורות (גל)

דרישה

איפה בקוד

FR-15 – קוביות Boost ו-UltraBoost

MultiplierDie, Dice.rollMultiplier

FR-16, FR-17 – חישוב צעדים: מכפלה במסלול, קובייה רגילה בלבד במסלול הבית

DiceRoll.trackSteps/homePathSteps, MoveValidator.stepsFor

FR-19, FR-20 – חוק ה-6 לפי הקובייה הרגילה בלבד

DiceRoll.isSix, TurnManager.afterRoll

FR-21, FR-44 – הטלת UltraBoost מיוחדת

TurnManager.grantSpecialRoll, SurpriseUltraBoostThrow

FR-25 – הפתעה בשרשרת שייכת לבעל הכלי

TurnState.deferSpecialRoll, דחייה ב-TurnManager.passTurn

FR-22, FR-43 – הפסד התור הבא

TurnManager.loseNextTurn, דילוג ב-TurnManager.passTurn

ממשק למנגנון ההפתעות: ההפתעות משנות תורות רק דרך שתי מתודות: TurnManager.grantSpecialRoll(state, player) ו-TurnManager.loseNextTurn(state, player). בשתיהן player הוא בעל הכלי שנחת על ההפתעה, גם כשהכלי הגיע אליה בשרשרת (למשל כלי יריב שהוזז לאחור ב-FR-40). קוראים להן בזמן הנחיתה על המשבצת, לפני שהמהלך מסתיים. את שאר ההחלטות (מתי ההטלה המיוחדת מגיעה, ביטול ההטלה הנוספת, דילוג על התור) GameEngine ו-TurnManager כבר מבצעים.

החלטות שלנו שלא כתובות בקבצי הקורס:

אם כלי של יריב מקבל בשרשרת הטלת UltraBoost, אי אפשר לתת לו אותה "מיד" באמצע תור של שחקן אחר. לכן היא הופכת להטלה הראשונה בתור הבא שלו, והפסד תור מבטל אותה (FR-22).

אם המהלך שהגיע למשבצת ההפתעה בוצע עם 6, ההטלה הנוספת מה-6 נשמרת ומגיעה אחרי ההטלה המיוחדת (לפי FR-19, הזכאות להטלה נוספת נשמרת).

לוח הרמה הבינונית (עומר)

דרישה

איפה בקוד

FR-07 – לוח 17×17 עם המסלול הנוסף

MediumBoardLayout, MediumBoardFactory

FR-10, FR-11 – 8 חצים ו-8 משבצות הגנה

Difficulty.MEDIUM, BoardFactory.build

FR-13, FR-14 – 2 משבצות הפתעה מוגנות במיקום אקראי, בלי חפיפות

BoardFactory.build

מנגנון השאלות (דיאנה)

דרישה

איפה בקוד

FR-12, FR-14 – 6 משבצות שאלה, 2 מכל רמה, במיקום אקראי

QuestionSquarePlacer

FR-33, FR-34 – זיהוי רמה לפי צבע והגרלת שאלה מתאימה

QuestionLevel, QuestionRepository.findRandom

FR-35, FR-36 – הצגת השאלה ובדיקת התשובה

QuestionDialog, QuestionService

FR-37 – 1/2/3 צעדים קדימה או אחורה לפי הרמה

QuestionMovementRules

מאגר השאלות (authoring/questions.json) כולל שלוש רמות קושי. יעד ההגשה הוא 40 שאלות.

מנגנון ההפתעות (דור)

דרישה

איפה בקוד

FR-38 – הגרלה 10/10/10/30/30/10

SurpriseSelector

FR-39 עד FR-44 – שש ההפתעות

SurpriseStrategies, SurpriseMovement

FR-25 – תגובות שרשרת בין שאלות והפתעות

GameEngine

חלוקת הקבצים לפי משימות ה-SDP

החלוקה מאפשרת לכל אחד להכניס ל-GitHub את החלק שלו ב-Pull Request נפרד (SDP 5.3.4, תנאי 2).

חבר צוות

קבצים

דרישות

דור

Controller/*, View/*, קבצי Eclipse. איטרציה 2: SurpriseStrategy, SurpriseStrategies, SurpriseSelector, SurpriseType, SurpriseMovement, SurpriseResolution, SurpriseEvent

3.4.1–3.4.2, FR-01–05, FR-15, FR-23, FR-48–49 (צד התצוגה), FR-38–44

עומר

Difficulty, GameRules, SetupValidator, Player, PlayerColor, Piece, Position, Cell, CellType, Board, BoardFactory, InteractionRules. איטרציה 2: BoardLayout, EasyBoardFactory, EasyBoardLayout, MediumBoardFactory, MediumBoardLayout

FR-01–14, FR-28–30, FR-32

גל

Dice, DiceRoll, TurnManager, RankingManager, GameClock, GameResult, GameListener, GameEngine (זרימת התור). איטרציה 2: MultiplierDie, DiceThrow ותתי-המחלקות שלה, ThrowResult, TurnState

FR-15–22, FR-45–48

דיאנה

MoveValidator, Move, GameState, GameEngine (ביצוע מהלך ואכילה). איטרציה 2: Question, QuestionLevel, QuestionRepository, QuestionService, QuestionMovementRules, QuestionSquarePlacer, View/QuestionDialog, questions.enc

FR-23–27, FR-31, FR-33–37
