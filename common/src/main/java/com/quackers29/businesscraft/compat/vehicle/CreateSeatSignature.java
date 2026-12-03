package com.quackers29.businesscraft.compat.vehicle;

/**
 * Method names of a seated Create contraption. A loader or Create version that names them
 * differently supplies its own signature to {@link CreateContraptionAdapter}.
 *
 * @param contraption   on the entity, no arguments: the contraption
 * @param seats         on the contraption, no arguments: a {@code List} of seats
 * @param seatMapping   on the contraption, no arguments: a {@code Map} of passenger to seat index
 * @param seatPassenger on the entity: {@code (Entity, int seatIndex)}
 */
public record CreateSeatSignature(String contraption, String seats, String seatMapping, String seatPassenger) {

    /** Create for Minecraft 1.20.1. Assumed identical on Forge and Fabric until checked in game. */
    public static final CreateSeatSignature CREATE_1_20_1 =
            new CreateSeatSignature("getContraption", "getSeats", "getSeatMapping", "addSittingPassenger");
}
