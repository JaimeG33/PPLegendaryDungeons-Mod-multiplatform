package porker.pp_legendarydungeons.entities;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PirateTacticsTest {
    private static void window(PirateTactics.History h, double distance, int visible) {
        for (int i = 0; i < 10; i++) h.sample(distance, i < visible);
    }

    @Test void upgradePacing() {
        assertEquals(50, PirateUpgrades.odds(new PirateUpgrades().pace));
        assertEquals(0, PirateUpgrades.odds(0));
        assertEquals(25, PirateUpgrades.odds(1));
        assertEquals(50, PirateUpgrades.odds(2));
        assertEquals(50, PirateUpgrades.odds(3));
    }

    @Test void onlyARealSpellCanFundAnUpgrade() {
        var spells = new PirateSpells();
        spells.fighting = 59;
        assertEquals(PirateSpells.Opportunity.NONE,spells.available(15*15));
        spells.fighting++;
        assertEquals(PirateSpells.Opportunity.FANGS,spells.available(20*20));
        assertEquals(PirateSpells.Opportunity.NONE,spells.available(22*22));
        spells.fighting = 160;
        assertEquals(PirateSpells.Opportunity.VEXES,spells.available(15*15));
        assertEquals(PirateSpells.Opportunity.NONE,spells.available(25*25));
        spells.summon = 600;
        assertEquals(PirateSpells.Opportunity.FANGS,spells.available(15*15));
        spells.fangs = 240;
        assertEquals(PirateSpells.Opportunity.NONE,spells.available(15*15));
    }

    @Test void distantBystanderNeedsActualPressure() {
        var h = new PirateTactics.History();
        for (int i = 0; i < 5; i++) window(h,18,7);
        assertEquals(5,h.very);
        assertFalse(h.assault());
        h.shots.addAll(java.util.List.of(1L,2L,3L));
        assertTrue(h.assault());
        h.resetRange();
        assertFalse(h.assault());
    }

    @Test void separatedWindowsCountButCoverBreaksStreaks() {
        var h = new PirateTactics.History();
        h.shots.addAll(java.util.List.of(1L,2L,3L));
        for (int i = 0; i < 9; i++) {
            window(h,12,7);
            window(h,20,6);
            assertEquals(0,h.far);
            assertFalse(h.assault());
        }
        window(h,12,7);
        assertTrue(h.assault());
    }

    @Test void closePatternNeedsMeleeEvidenceFromSameOpponent() {
        var first = new PirateTactics.History();
        var second = new PirateTactics.History();
        window(first,5,7);
        second.blows.addAll(java.util.List.of(1L,2L,3L));
        assertFalse(first.melee());
        assertFalse(second.melee());
        window(second,5,7);
        assertTrue(second.melee());
    }
}
