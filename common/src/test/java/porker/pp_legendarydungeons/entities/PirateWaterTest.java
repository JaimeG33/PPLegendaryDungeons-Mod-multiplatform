package porker.pp_legendarydungeons.entities;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static porker.pp_legendarydungeons.entities.PirateSpells.Opportunity.*;

class PirateWaterTest {
    @Test void onlyEligibleFangsRollOnceInThree() {
        assertFalse(PirateSpells.replaceFangs(VEXES,true,() -> fail("Summon roll")));
        assertFalse(PirateSpells.replaceFangs(NONE,true,() -> fail("No source")));
        assertFalse(PirateSpells.replaceFangs(FANGS,false,() -> fail("No recipients")));
        assertTrue(PirateSpells.replaceFangs(FANGS,true,() -> 0));
        assertFalse(PirateSpells.replaceFangs(FANGS,true,() -> 1));
        assertFalse(PirateSpells.replaceFangs(FANGS,true,() -> 2));
    }

    @Test void strengthAdvancesByOneAndNeverReplacesHigherLevels() {
        assertEquals(0,PirateSpells.nextStrength(-1));
        assertEquals(1,PirateSpells.nextStrength(0));
        assertEquals(-1,PirateSpells.nextStrength(1));
        assertEquals(-1,PirateSpells.nextStrength(4));
        assertTrue(PirateTuning.BUFF>PirateTuning.FANG_CD);
    }

    @Test void diveRequiresAnUnspentCompletedDrink() {
        assertFalse(PirateWater.eligibleEntry(true,false,32,0));
        assertFalse(PirateWater.eligibleEntry(false,false,32,9632));
        assertTrue(PirateWater.eligibleEntry(true,false,32,9632));
        assertFalse(PirateWater.eligibleEntry(true,true,33,9632));
        assertFalse(PirateWater.eligibleEntry(true,false,9632,9632));
    }

    @Test void deadlinesAreExclusive() {
        assertFalse(PirateWater.huntExpired(1299,1000+PirateTuning.HUNT,23.99));
        assertTrue(PirateWater.huntExpired(1300,1000+PirateTuning.HUNT,0));
        assertTrue(PirateWater.huntExpired(1080,1300,24));
        assertFalse(PirateWater.rescueDue(1279,1080+PirateTuning.RETURN,2));
        assertTrue(PirateWater.rescueDue(1280,1080+PirateTuning.RETURN,0));
        assertTrue(PirateWater.rescueDue(1100,1280,3));
    }
}
