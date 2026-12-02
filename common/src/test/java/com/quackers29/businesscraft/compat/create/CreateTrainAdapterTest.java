package com.quackers29.businesscraft.compat.create;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** Seat selection against stand-ins that expose the same method names as Create's carriage. */
class CreateTrainAdapterTest {

    public static final class Contraption {
        final Map<UUID, Integer> mapping = new HashMap<>();

        public List<String> getSeats() {
            return List.of("a", "b", "c");
        }

        public Map<UUID, Integer> getSeatMapping() {
            return mapping;
        }
    }

    public static final class Carriage {
        final Contraption contraption = new Contraption();
        final List<Integer> filled = new ArrayList<>();

        public Contraption getContraption() {
            return contraption;
        }

        public void addSittingPassenger(String passenger, int seat) {
            filled.add(seat);
        }
    }

    @Test
    void seatsOnlyFreeSeats() throws Exception {
        Carriage carriage = new Carriage();
        carriage.contraption.mapping.put(UUID.randomUUID(), 1);

        int seated = CreateTrainAdapter.seatInFreeSeats(carriage, String.class, List.of("x", "y", "z"));

        assertEquals(2, seated);
        assertEquals(List.of(0, 2), carriage.filled.stream().sorted().toList());
    }

    @Test
    void seatsNoMoreThanAreWaiting() throws Exception {
        Carriage carriage = new Carriage();
        assertEquals(1, CreateTrainAdapter.seatInFreeSeats(carriage, String.class, List.of("x")));
        assertEquals(1, carriage.filled.size());
    }

    @Test
    void unknownCarriageApi_isReported() {
        assertThrows(ReflectiveOperationException.class,
                () -> CreateTrainAdapter.seatInFreeSeats(new Object(), String.class, List.of("x")));
    }
}
