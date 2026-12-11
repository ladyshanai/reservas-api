package com.reservas.api.core.blockedperiod.web.dto;

import java.time.LocalDate;

import com.reservas.api.core.blockedperiod.domain.BlockedPeriod;

/** offeringId and offeringName are null when the whole company is blocked. */
public record BlockedPeriodResponse(Long id, LocalDate startDate, LocalDate endDate, String reason,
                                    Long offeringId, String offeringName) {

    public static BlockedPeriodResponse from(BlockedPeriod period) {
        var offering = period.getOffering();
        return new BlockedPeriodResponse(period.getId(), period.getStartDate(), period.getEndDate(),
                period.getReason(), offering == null ? null : offering.getId(),
                offering == null ? null : offering.getName());
    }
}
