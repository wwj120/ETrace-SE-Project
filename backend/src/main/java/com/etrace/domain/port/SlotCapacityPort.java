package com.etrace.domain.port;

import java.time.LocalDate;

/**
 * 时段容量占槽释放端口（用于 Exception->Cancelled 或 Scheduled->Cancelled 时释放容量）。
 */
public interface SlotCapacityPort {

    void releaseSlot(String zoneId, LocalDate slotDate, String slotCode);
}
