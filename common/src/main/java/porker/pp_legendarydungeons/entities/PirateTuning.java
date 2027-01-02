package porker.pp_legendarydungeons.entities;

public final class PirateTuning {
    private PirateTuning() {}

    public static final float PROJECTILE_BONUS = 2.0f;
    static final float SPREAD_MULTIPLIER = 0.5f;
    static final int RANGE = 24, PURSUIT = 32, STANDOFF = 12;
    static final int REMEMBER = 300, RETALIATE = 100, DRINK = 32, REUSE = 600;
    static final int FIRST_FANGS = 60, FIRST_VEX = 160, FANG_CD = 240, VEX_CD = 600;
    static final int MAX_VEX = 3, AIM = 20, MELEE = 20;

    static final int SWAP = 6, TRIDENT_AIM = 10, FOLLOW_AIM = 8, ASSAULT_LIMIT = 300;
    static final int COUNTER_WAIT = 500, THROW_WAIT = 600, FORTIFY_RESET = 600;
    static final float DROP_CHANCE = .02f, THROW_CHANCE = .03f, AFTER_DRINK = .20f;
    static final float DIRECT = 8, STORM = 6;

    static final int HUNT = 300, RETURN = 200, SHORE = 300, HOME_RADIUS = 24;
    static final int HOOK_WAIT = 160, FOLLOW = 100, BUFF = 600, BUFF_RADIUS = 24;
    static final float DASH_CHANCE = .65f;

    static int threshold(int enemies) {
        return switch (enemies) {
            case 0, 1 -> 30;
            case 2 -> 27;
            case 3 -> 22;
            default -> Math.max(10, 20 - 2 * (enemies - 4));
        };
    }
}
