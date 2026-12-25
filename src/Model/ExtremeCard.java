package Model;

/** Centralizes the names and prices of the eight Extreme shop cards. */
public enum ExtremeCard {

    EXACT_MOVE("תנועה מדויקת", 45),
    SHIELD("אפוד הגנה", 60),
    DICE_LOCK("נעילת קוביות", 50),
    DOUBLE_REWARD("כפל תגמול", 15),
    MANDATORY_QUESTION("שאלת חובה", 40),
    BASE_EXIT("יציאה מהבסיס", 100),
    CONDITIONAL_REROLL("גלגול חוזר מותנה", 30),
    SNAKE_IMMUNITY("חסינות נחש", 20);

    private final String displayName;
    private final int price;

    ExtremeCard(String displayName, int price) {
        this.displayName = displayName;
        this.price = price;
    }

    /** Return the card display name. */
    public String displayName() {
        return displayName;
    }

    /** Return the card purchase price in coins. */
    public int price() {
        return price;
    }
}
