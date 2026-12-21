package com.etrace.domain.port;

import java.time.LocalDate;

public interface SlotCapacityPort {
    void reserveSlot(String zoneId, LocalDate date, String code);
    void releaseSlot(String zoneId, LocalDate date, String code);
}
