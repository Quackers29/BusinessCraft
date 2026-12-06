package com.quackers29.businesscraft.data.parsers;

import com.quackers29.businesscraft.data.parsers.DataParser.ResourceAmount;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * T-021: Config Data Parsing (Test + Docs Loop).
 *
 * Covers the typed cell parsers in DataParser: effect verbs, conditions and resource amounts.
 * Each has one grammar and throws on the first bad token (M2.1).
 *
 * Documentation: vault/Config/Config Overview.md
 */
class DataParserTest {

    // --- parseEffects ---

    @Test
    void parseEffects_everyVerb() {
        List<Effect> effects = DataParser.parseEffects(
                " stat:pop_cap:100 ; unlock:farming;grant:farming_basic;speed:farming:0.5;");

        assertEquals(4, effects.size());
        assertEffect(effects.get(0), Effect.Verb.STAT, "pop_cap", 100f);
        assertEffect(effects.get(1), Effect.Verb.UNLOCK, "farming", 1f);
        assertEffect(effects.get(2), Effect.Verb.GRANT, "farming_basic", 1f);
        assertEffect(effects.get(3), Effect.Verb.SPEED, "farming", 0.5f);
        assertFalse(effects.get(0).isUnlock());
        assertTrue(effects.get(1).isUnlock());
        assertTrue(effects.get(2).isUnlock());
        assertFalse(effects.get(3).isUnlock());
    }

    @Test
    void parseEffects_oldAndMistypedFormsAreRejectedByName() {
        for (String bad : List.of("farming", "farming*0.5", "pop_cap:100", "stat:pop_cap", "stat:pop_cap:1OO",
                "stat:pop_cap:NaN", "unlock:farming:1", "unlok:farming", "speed:farming", "stat::5",
                "stat:a:b:c")) {
            IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                    () -> DataParser.parseEffects("unlock:ok;" + bad), bad);
            assertTrue(e.getMessage().contains("'" + bad + "'"), e.getMessage());
        }
    }

    @Test
    void parseEffects_percentValuesAreRejected() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> DataParser.parseEffects("stat:research:25%"));
        assertTrue(e.getMessage().contains("percent"), e.getMessage());
    }

    @Test
    void parse_nullOrEmptyOrOnlySemicolons_returnsEmptyList() {
        assertTrue(DataParser.parseEffects(null).isEmpty());
        assertTrue(DataParser.parseEffects(" ; ;  ").isEmpty());
        assertTrue(DataParser.parseConditions("").isEmpty());
        assertTrue(DataParser.parseResources(null).isEmpty());
    }

    // --- parseConditions ---

    @Test
    void parseConditions_operatorsAndValues() {
        List<Condition> c = DataParser.parseConditions(
                "happiness>50; pop >= 100;wood<=10%;wu=42;wood>min;pop<pop_cap;pop>80%pop_cap;surplus:food");

        assertEquals(8, c.size());
        assertCondition(c.get(0), "happiness", ">", "50");
        assertCondition(c.get(1), "pop", ">=", "100");
        assertCondition(c.get(2), "wood", "<=", "10%");
        assertTrue(c.get(2).isPercentage());
        assertCondition(c.get(3), "wu", "=", "42");
        assertCondition(c.get(4), "wood", ">", "min");
        assertCondition(c.get(5), "pop", "<", "pop_cap");
        assertCondition(c.get(6), "pop", ">", "80%pop_cap");
        assertCondition(c.get(7), "surplus", "=", "food");
    }

    @Test
    void parseConditions_alternativesPassWhenAnyDoes() {
        List<Condition> c = DataParser.parseConditions("happiness>60;surplus:food | food>40%;pop<pop_cap");

        assertEquals(3, c.size());
        Condition either = c.get(1);
        assertTrue(either.isAnyOf());
        assertEquals(2, either.getAlternatives().size());
        assertCondition(either.getAlternatives().get(0), "surplus", "=", "food");
        assertCondition(either.getAlternatives().get(1), "food", ">", "40%");
        assertTrue(either.getAlternatives().get(1).isPercentage());
        assertEquals("surplus:food|food>40%", either.toString());
        assertFalse(c.get(0).isAnyOf());
    }

    @Test
    void parseConditions_reserveInHours() {
        List<Condition> c = DataParser.parseConditions("reserve:wood>24h;surplus:food|reserve:food >= 1.5h");

        assertTrue(c.get(0).isReserve());
        assertEquals("wood", c.get(0).reserveResource());
        assertEquals(">", c.get(0).getOperator());
        assertEquals(24.0, Condition.reserveHours(c.get(0).getValue()));
        assertEquals("reserve:wood>24h", c.get(0).toString());
        Condition food = c.get(1).getAlternatives().get(1);
        assertEquals(">=", food.getOperator());
        assertEquals(1.5, Condition.reserveHours(food.getValue()));
        assertFalse(c.get(0).isPercentage());
    }

    @Test
    void parseConditions_brokenReservesAreRejected() {
        for (String bad : List.of("reserve:wood>24", "reserve:wood>h", "reserve:>24h", "reserve:wood>24%",
                "reserve:wood>-2h")) {
            assertThrows(IllegalArgumentException.class, () -> DataParser.parseConditions(bad), bad);
        }
    }

    @Test
    void parseConditions_brokenAlternativesAreRejected() {
        for (String bad : List.of("food>1|", "|food>1", "food>1||wood>2", "food>1|mood", "food:1|wood>2")) {
            assertThrows(IllegalArgumentException.class, () -> DataParser.parseConditions(bad), bad);
        }
    }

    @Test
    void parseConditions_oldAndMistypedFormsAreRejected() {
        for (String bad : List.of("happiness:>60", "happiness>60:x", "pop:=5", "pop=:5", "min", "10%",
                "happiness>abc", "pop>", ">5", "surplus:", "surplus>food", "surplus=food", "pop>=<5")) {
            IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                    () -> DataParser.parseConditions(bad), bad);
            assertTrue(e.getMessage().contains("'" + bad + "'"), e.getMessage());
        }
    }

    // --- parseResources ---

    @Test
    void parseResources_defaultCostExample_normalizesAndParses() {
        // From default: wood:10
        List<ResourceAmount> res = DataParser.parseResources("wood:10;iron:5");
        assertEquals(2, res.size());
        assertResource(res.get(0), "wood", 10f, "10");
        assertResource(res.get(1), "iron", 5f, "5");
    }

    @Test
    void parseResources_populationAliases_areRewritten() {
        List<ResourceAmount> res = DataParser.parseResources("population:100;population_cap:200;tourist_count:5");
        assertEquals(3, res.size());
        assertResource(res.get(0), "pop", 100f, "100");
        assertResource(res.get(1), "pop_cap", 200f, "200");
        assertResource(res.get(2), "tourist", 5f, "5");
    }

    @Test
    void parseResources_nonNumericExpr_setsAmountZeroButPreservesExpression() {
        List<ResourceAmount> res = DataParser.parseResources("surplus:excess;level:current*2");
        assertEquals(2, res.size());
        assertResource(res.get(0), "surplus", 0f, "excess");
        assertResource(res.get(1), "level", 0f, "current*2");
    }

    @Test
    void parseResources_badPairIsRejected_notDropped() {
        for (String bad : List.of("badpair", "also:bad:extra", "wood:", ":5", "wood:>min", "happiness>60")) {
            assertThrows(IllegalArgumentException.class, () -> DataParser.parseResources("wood:10;" + bad), bad);
        }
    }

    @Test
    void parseFixedResources_needsNumbers() {
        assertEquals(5f, DataParser.parseFixedResources("wood:5").get(0).amount);
        assertThrows(IllegalArgumentException.class, () -> DataParser.parseFixedResources("wood:1OO"));
    }

    // --- helpers ---

    private void assertEffect(Effect e, Effect.Verb verb, String target, float value) {
        assertEquals(verb, e.getVerb());
        assertEquals(target, e.getTarget());
        assertEquals(value, e.getValue(), 0.0001f);
    }

    private void assertCondition(Condition c, String target, String op, String value) {
        assertEquals(target, c.getTarget());
        assertEquals(op, c.getOperator());
        assertEquals(value, c.getValue());
    }

    private void assertResource(ResourceAmount ra, String id, float amount, String expr) {
        assertEquals(id, ra.resourceId);
        assertEquals(amount, ra.amount, 0.0001f);
        assertEquals(expr, ra.amountExpression);
    }
}
