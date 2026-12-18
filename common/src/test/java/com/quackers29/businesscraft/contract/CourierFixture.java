package com.quackers29.businesscraft.contract;

/** Expose the package-private timing rule to the lab without expanding the shipping API. */
public final class CourierFixture {
    private CourierFixture() {}

    public static long duration(double distance, long quantity) {
        return ContractBoard.courierDeliveryDurationMillis(distance, quantity);
    }
}
