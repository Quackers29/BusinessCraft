package com.quackers29.businesscraft.compat.vehicle;

import com.quackers29.businesscraft.config.TouristConfig;
import net.minecraft.world.entity.Entity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Optional Create integration: seats tourists in any contraption entity with seats (train carriages
 * and other assembled contraptions).
 *
 * <p>Create is not a dependency. A contraption is recognised by the methods its entity class
 * exposes, so without Create nothing here ever refers to a Create class. Method handles are
 * resolved once per class.
 */
public final class CreateContraptionAdapter implements VehicleBoardingAdapter {
    private static final Logger LOGGER = LoggerFactory.getLogger(CreateContraptionAdapter.class);

    private record EntityHandles(CreateSeatSignature signature, MethodHandle contraption,
            MethodHandle seatPassenger) {
    }

    private record SeatHandles(MethodHandle seats, MethodHandle seatMapping) {
    }

    private final List<CreateSeatSignature> signatures;

    /** Empty for entity classes that are not seated contraptions. */
    private final ClassValue<Optional<EntityHandles>> entityHandles = new ClassValue<>() {
        @Override
        protected Optional<EntityHandles> computeValue(Class<?> type) {
            return resolveEntity(type);
        }
    };

    private boolean failureLogged;

    public CreateContraptionAdapter() {
        this(CreateSeatSignature.CREATE_1_20_1);
    }

    /** @param signatures tried in order; the first an entity class matches is used */
    public CreateContraptionAdapter(CreateSeatSignature... signatures) {
        this.signatures = List.of(signatures);
    }

    @Override
    public boolean isEnabled() {
        return TouristConfig.get().createSeatsEnabled;
    }

    @Override
    public boolean supports(Entity vehicle) {
        return entityHandles.get(vehicle.getClass()).isPresent();
    }

    /** @return how many were seated; 0 if the installed Create version has a different API */
    @Override
    public int board(Entity vehicle, List<? extends Entity> waiting) {
        Optional<EntityHandles> handles = entityHandles.get(vehicle.getClass());
        if (handles.isEmpty() || waiting.isEmpty()) {
            return 0;
        }
        try {
            return seatInFreeSeats(vehicle, handles.get(), waiting);
        } catch (Throwable e) {
            if (e instanceof Error error && !(e instanceof LinkageError)) {
                throw error;
            }
            if (!failureLogged) {
                failureLogged = true;
                LOGGER.warn("Create seat boarding is unavailable with this Create version", e);
            }
            return 0;
        }
    }

    private static int seatInFreeSeats(Entity vehicle, EntityHandles handles, List<? extends Entity> waiting)
            throws Throwable {
        Object contraption = handles.contraption().invoke(vehicle);
        if (contraption == null) {
            return 0;
        }
        SeatHandles seatHandles = SeatHandlesCache.get(contraption.getClass(), handles.signature());
        List<?> seats = (List<?>) seatHandles.seats().invoke(contraption);
        Map<?, ?> seatMapping = (Map<?, ?>) seatHandles.seatMapping().invoke(contraption);

        List<Integer> freeSeats = new ArrayList<>();
        for (int seat = 0; seat < seats.size(); seat++) {
            if (!seatMapping.containsValue(seat)) {
                freeSeats.add(seat);
            }
        }
        Collections.shuffle(freeSeats);

        int seated = Math.min(freeSeats.size(), waiting.size());
        for (int i = 0; i < seated; i++) {
            handles.seatPassenger().invoke(vehicle, waiting.get(i), (int) freeSeats.get(i));
        }
        return seated;
    }

    /** Seat accessors, resolved once per contraption class and signature. */
    private static final class SeatHandlesCache {
        private static final ClassValue<Map<CreateSeatSignature, SeatHandles>> CACHE = new ClassValue<>() {
            @Override
            protected Map<CreateSeatSignature, SeatHandles> computeValue(Class<?> type) {
                return new java.util.concurrent.ConcurrentHashMap<>();
            }
        };

        static SeatHandles get(Class<?> type, CreateSeatSignature signature) throws ReflectiveOperationException {
            SeatHandles handles = CACHE.get(type).get(signature);
            if (handles == null) {
                handles = new SeatHandles(handle(type, signature.seats()), handle(type, signature.seatMapping()));
                CACHE.get(type).put(signature, handles);
            }
            return handles;
        }
    }

    private Optional<EntityHandles> resolveEntity(Class<?> type) {
        for (CreateSeatSignature signature : signatures) {
            try {
                return Optional.of(new EntityHandles(signature,
                        handle(type, signature.contraption()),
                        handle(type, signature.seatPassenger(), Entity.class, int.class)));
            } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
                // Not this signature. The unchecked cases: an unrelated entity naming a class this side lacks.
            }
        }
        if (type.getName().startsWith("com.simibubi.create.") && type.getSimpleName().endsWith("ContraptionEntity")) {
            LOGGER.warn("Tourists cannot board {}: this Create version has a different seat API", type.getName());
        }
        return Optional.empty();
    }

    private static MethodHandle handle(Class<?> type, String name, Class<?>... parameters)
            throws ReflectiveOperationException {
        Method method = type.getMethod(name, parameters);
        method.trySetAccessible();
        return MethodHandles.lookup().unreflect(method);
    }
}
