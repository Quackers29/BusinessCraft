package com.quackers29.businesscraft.testutil;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

class StatefulWalkTest {
    private static class Counter implements StatefulWalk.Machine {
        int count;
        public String choose(Random random) {
            return random.nextBoolean() ? "inc" : "idle";
        }
        public void apply(String action) {
            switch (action) {
                case "inc" -> count++;
                case "check" -> StatefulWalk.expect("other.rule", true, count > 0);
                case "crash" -> throw new IllegalStateException("boom");
            }
        }
        public void check() {
            StatefulWalk.expect("limit", true, count < 3);
        }
    }

    @Test
    void seedProducesConcreteReplayAndSmallerWitness() {
        var failure = StatefulWalk.generate(Counter::new, 29, 100, 50);
        assertTrue(failure.repeatable());
        assertEquals(failure.original(), StatefulWalk.generate(Counter::new, 29, 100, 50).original());
        assertEquals(List.of("inc", "inc", "inc"), failure.reduced());
        assertEquals(failure.rule(), StatefulWalk.replay(Counter::new, failure.reduced(), 0).rule());
        assertNull(StatefulWalk.replay(Counter::new, List.of("inc", "inc"), 50));
    }

    @Test
    void shrinkRejectsDifferentFailuresAndRespectsBudget() {
        var trace = List.of("inc", "check", "idle", "crash", "unreached");
        var f = StatefulWalk.replay(Counter::new, trace, 1);
        assertTrue(f.rule().contains("IllegalStateException"));
        assertEquals(4, f.original().size());
        assertEquals(1, f.attempts());
        assertEquals(List.of("crash"), StatefulWalk.replay(Counter::new, trace, 20).reduced());
        var alternate = StatefulWalk.replay(Counter::new, List.of("inc", "check", "crash"), 1);
        assertEquals(alternate.original(), alternate.reduced());
    }

    @Test
    void nonrepeatableFailurePreservesOriginal() {
        AtomicInteger attempts = new AtomicInteger();
        Supplier<Counter> flaky = () -> new Counter() {
            public void apply(String action) {
                if (action.equals("crash") && attempts.incrementAndGet() == 1) super.apply(action);
            }
        };
        var f = StatefulWalk.replay(flaky, List.of("idle", "crash"), 20);
        assertFalse(f.repeatable());
        assertEquals(0, f.attempts());
        assertEquals(f.original(), f.reduced());
    }
}
