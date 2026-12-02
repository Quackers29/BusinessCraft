package com.quackers29.businesscraft.compat.create;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Optional Create integration: seats tourists in train carriages.
 *
 * <p>Create is not a dependency. Carriages are recognised by entity type id and
 * Create's public contraption methods are called reflectively on those entities,
 * so without Create nothing here ever refers to a Create class.
 */
public final class CreateTrainAdapter {
    private static final Logger LOGGER = LoggerFactory.getLogger(CreateTrainAdapter.class);
    private static final String CARRIAGE_TYPE_ID = "create:carriage_contraption";

    private boolean failureLogged;

    public boolean isCarriage(Entity entity) {
        return CARRIAGE_TYPE_ID.equals(EntityType.getKey(entity.getType()).toString());
    }

    /**
     * Seats waiting passengers in free seats of one carriage.
     *
     * @return how many were seated; 0 if the installed Create version has a different API
     */
    public int board(Entity carriage, List<? extends Entity> waiting) {
        try {
            return seatInFreeSeats(carriage, Entity.class, waiting);
        } catch (ReflectiveOperationException | ClassCastException e) {
            if (!failureLogged) {
                failureLogged = true;
                LOGGER.warn("Create train boarding is unavailable with this Create version", e);
            }
            return 0;
        }
    }

    static <P> int seatInFreeSeats(Object carriage, Class<P> passengerType, List<? extends P> waiting)
            throws ReflectiveOperationException {
        Object contraption = carriage.getClass().getMethod("getContraption").invoke(carriage);
        if (contraption == null) {
            return 0;
        }
        List<?> seats = (List<?>) contraption.getClass().getMethod("getSeats").invoke(contraption);
        Map<?, ?> seatMapping = (Map<?, ?>) contraption.getClass().getMethod("getSeatMapping").invoke(contraption);

        List<Integer> freeSeats = new ArrayList<>();
        for (int seat = 0; seat < seats.size(); seat++) {
            if (!seatMapping.containsValue(seat)) {
                freeSeats.add(seat);
            }
        }
        Collections.shuffle(freeSeats);

        Method addPassenger = carriage.getClass().getMethod("addSittingPassenger", passengerType, int.class);
        int seated = Math.min(freeSeats.size(), waiting.size());
        for (int i = 0; i < seated; i++) {
            addPassenger.invoke(carriage, waiting.get(i), freeSeats.get(i));
        }
        return seated;
    }
}
