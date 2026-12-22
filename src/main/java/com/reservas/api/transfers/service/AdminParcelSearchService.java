package com.reservas.api.transfers.service;

import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.reservas.api.core.booking.domain.BookingStatus;
import com.reservas.api.transfers.domain.Parcel;
import com.reservas.api.transfers.domain.ParcelSearch;
import com.reservas.api.transfers.repository.ParcelSearchRepository;

/** Finds parcels by customer, phone or code, one page at a time, with how many each status has. */
@Service
public class AdminParcelSearchService {

    private final ParcelSearchRepository parcels;

    public AdminParcelSearchService(ParcelSearchRepository parcels) {
        this.parcels = parcels;
    }

    /** A page past the end answers the last one: parcels leave a status while Carlos works on it. */
    @Transactional(readOnly = true)
    public ParcelPage search(@Nullable String text, @Nullable BookingStatus status, int page, int size) {
        ParcelSearch search = ParcelSearch.of(text);
        Map<BookingStatus, Long> counts = parcels.countByStatus(search);
        long total = status == null
                ? counts.values().stream().mapToLong(Long::longValue).sum()
                : counts.getOrDefault(status, 0L);
        int lastPage = (int) Math.max(0, (total - 1) / size);
        int shownPage = Math.min(page, lastPage);
        // Work to do goes by nearest date; what is already closed, newest first.
        boolean newestFirst = status == null || !BookingStatus.active().contains(status);
        List<Parcel> found = total == 0 ? List.of()
                : parcels.findPage(search, status, newestFirst, shownPage, size);
        found.forEach(parcel -> parcel.getPhotos().size());
        return new ParcelPage(found, shownPage, size, total, counts);
    }
}
