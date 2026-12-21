package com.quackers29.businesscraft.testutil;

import com.quackers29.businesscraft.testutil.WalkCorpus.Sample;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class WalkCorpusTest {
    private static Sample sample(String... events) {
        var edges = List.of(events);
        return new Sample(edges.stream().map(edge -> "do-" + edge).toList(), edges);
    }

    @Test void aRarePrefixMustFitAndReplayingItChangesTheNextChoice() {
        var corpus = new WalkCorpus();
        corpus.observe(sample("a", "a", "a", "b", "c"));
        assertEquals(List.of("do-a"), corpus.rarePrefix(3));
        assertEquals(sample("a", "a", "a", "b").actions(), corpus.rarePrefix(5));
        corpus.observe(sample("a", "b"));
        assertEquals(sample("a", "a", "a", "b", "c").actions(), corpus.rarePrefix(5));
        assertEquals(sample("a", "b").actions(), corpus.rarePrefix(2));
        assertEquals(List.of(), corpus.rarePrefix(0));
    }

    @Test void compactReplaysPreserveEveryObservedEdgeAndNoCaseCanBeRemoved() {
        var corpus = new WalkCorpus();
        corpus.observe(sample("x", "x", "x", "y", "z"));
        corpus.observe(sample("x", "y"));
        corpus.observe(sample("x", "w", "w", "z"));
        var compact = corpus.compact();
        assertEquals(compact, corpus.compact());
        assertEquals(Set.of("w", "x", "y", "z"), edges(compact));
        assertTrue(compact.stream().mapToInt(Sample::size).sum() < 11);
        for (var removed : compact) {
            assertNotEquals(corpus.edges(), edges(compact.stream().filter(s -> s != removed).toList()));
        }
    }

    private static Set<String> edges(List<Sample> samples) {
        return samples.stream().flatMap(s -> s.transitions().stream()).collect(Collectors.toSet());
    }

    @Test void missingAndExtraWitnessesCannotCancelEachOtherOut() {
        var campaign = new WalkCampaign("counter", recorder -> new StatefulWalk.Machine() {
            public String choose(Random random) { return "none"; }
            public void apply(String action) {
                if (action.equals("twice")) {
                    recorder.accept("a.go.b");
                    recorder.accept("b.go.c");
                }
            }
            public void check() {}
        });
        for (String trace : List.of("twice none", "none twice")) {
            var failure = campaign.replay(trace);
            assertNotNull(failure);
            assertEquals("coverage.oneTransition", failure.rule());
            assertEquals(1, failure.original().size());
        }
    }
}
