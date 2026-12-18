package com.quackers29.businesscraft.data;

import com.quackers29.businesscraft.data.parsers.AmountExpression;
import com.quackers29.businesscraft.data.parsers.DataParser.ResourceAmount;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AmountExpressionTest {

    private static final class Values implements AmountExpression.Variables {
        float population = 10;

        @Override
        public float population() {
            return population;
        }

        @Override
        public float happiness() {
            return 50;
        }

        @Override
        public float workUnits() {
            return 4;
        }

        @Override
        public float modifier(String name) {
            return name.equals("storage_cap_all") ? 3 : 0;
        }
    }

    @Test
    void productOfConstantsAndLiveVariables() {
        Values values = new Values();
        AmountExpression expression = AmountExpression.parse("food", "0.5 * pop");
        assertEquals(5f, expression.evaluate(values));
        values.population = 20;
        assertEquals(10f, expression.evaluate(values), "variables are read at evaluation time");
        assertEquals(600f, AmountExpression.parse("x", "happiness*wu*storage_cap_all").evaluate(values));
        assertEquals(0f, AmountExpression.parse("x", "2*unknown").evaluate(values));
        assertEquals(0f, AmountExpression.parse("x", "").evaluate(values));
    }

    @Test
    void wholeCostsDoNotRequireAnExtraItemAtTheStockBoundary() {
        Values values = new Values();
        values.population = 100;
        assertEquals(15f, AmountExpression.parse("bricks", "0.15*pop").evaluateRequirement(values));
        assertEquals(15.01f, AmountExpression.parse("bricks", "0.1501*pop").evaluateRequirement(values));
        assertEquals(Math.nextUp(15f), AmountExpression.parse("bricks", "15.000001").evaluateRequirement(values));
    }

    @Test
    void fractionalOutputRetainsPerFactorRounding() {
        Values values = new Values();
        values.population = 100;
        assertEquals(0.15f * values.population, AmountExpression.parse("stock", "0.15*pop").evaluate(values));
    }

    @Test
    void populationMarkerOnTheIdMultipliesByPopulation() {
        for (String id : new String[] { "pop*food", "food*pop" }) {
            ResourceAmount amount = new ResourceAmount(id, "2");
            assertEquals("food", amount.parsed.resourceId());
            assertEquals(20f, amount.parsed.evaluate(new Values()));
        }
    }
}
