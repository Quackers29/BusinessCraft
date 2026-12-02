package com.quackers29.businesscraft.ui.modal.factories;

import com.quackers29.businesscraft.util.BCTimeUtils;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class VisitTimeFormatTest {

    @Test
    void visitTimesUseTheConfiguredTimezone() {
        String previous = BCTimeUtils.getTimezone();
        try {
            BCTimeUtils.setTimezone("Asia/Tokyo");
            assertEquals("01/01 09:00", BCModalGridFactory.formatTime(0L));
            BCTimeUtils.setTimezone("UTC");
            assertEquals("01/01 00:00", BCModalGridFactory.formatTime(0L));
        } finally {
            BCTimeUtils.setTimezone(previous);
        }
    }
}
