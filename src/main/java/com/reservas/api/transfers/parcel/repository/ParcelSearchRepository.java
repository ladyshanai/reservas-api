package com.reservas.api.transfers.parcel.repository;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Repository;

import com.reservas.api.core.booking.domain.Booking;
import com.reservas.api.core.booking.domain.BookingStatus;
import com.reservas.api.transfers.parcel.domain.Parcel;
import com.reservas.api.transfers.parcel.domain.ParcelSearch;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Tuple;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Fetch;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Order;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;

/**
 * Parcels of the current company that match a search. Everything typed travels as a query parameter
 * and is compared with locate, so it can neither change the query nor act as a wildcard.
 */
@Repository
public class ParcelSearchRepository {

    private static final String ACCENTED = "ÁÀÂÄÃÉÈÊËÍÌÎÏÓÒÔÖÕÚÙÛÜÑÇáàâäãéèêëíìîïóòôöõúùûüñç";
    private static final String PLAIN = "aaaaaeeeeiiiiooooouuuuncaaaaaeeeeiiiiooooouuuunc";

    private final EntityManager entityManager;

    public ParcelSearchRepository(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    /** How many matching parcels each status has; statuses without any are left out. */
    public Map<BookingStatus, Long> countByStatus(ParcelSearch search) {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<Tuple> query = cb.createTupleQuery();
        Root<Parcel> parcel = query.from(Parcel.class);
        Join<Parcel, Booking> booking = parcel.join("booking");
        Path<BookingStatus> status = booking.get("status");
        query.select(cb.tuple(status, cb.count(parcel))).where(matches(cb, booking, search)).groupBy(status);

        Map<BookingStatus, Long> counts = new EnumMap<>(BookingStatus.class);
        for (Tuple row : entityManager.createQuery(query).getResultList()) {
            counts.put(row.get(0, BookingStatus.class), row.get(1, Long.class));
        }
        return counts;
    }

    /** One page of the matching parcels by travel date. A null status means any status. */
    public List<Parcel> findPage(ParcelSearch search, @Nullable BookingStatus status, boolean newestFirst,
                                 int page, int size) {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<Parcel> query = cb.createQuery(Parcel.class);
        Root<Parcel> parcel = query.from(Parcel.class);
        Fetch<Parcel, Booking> fetched = parcel.fetch("booking");
        fetched.fetch("offering");
        fetched.fetch("slot");
        Path<Booking> booking = parcel.get("booking");

        List<Predicate> conditions = new ArrayList<>(List.of(matches(cb, booking, search)));
        if (status != null) {
            conditions.add(cb.equal(booking.get("status"), status));
        }
        query.select(parcel).where(conditions.toArray(Predicate[]::new))
                .orderBy(order(cb, booking.get("date"), newestFirst), order(cb, parcel.get("id"), newestFirst));
        return entityManager.createQuery(query).setFirstResult(page * size).setMaxResults(size).getResultList();
    }

    private static Order order(CriteriaBuilder cb, Expression<?> field, boolean newestFirst) {
        return newestFirst ? cb.desc(field) : cb.asc(field);
    }

    private static Predicate matches(CriteriaBuilder cb, Path<Booking> booking, ParcelSearch search) {
        List<Predicate> conditions = new ArrayList<>();
        search.from().ifPresent(from ->
                conditions.add(cb.greaterThanOrEqualTo(booking.<LocalDate>get("date"), from)));
        search.to().ifPresent(to ->
                conditions.add(cb.lessThanOrEqualTo(booking.<LocalDate>get("date"), to)));
        if (!search.matchesAnyText()) {
            conditions.add(matchesText(cb, booking, search));
        }
        return cb.and(conditions.toArray(Predicate[]::new));
    }

    private static Predicate matchesText(CriteriaBuilder cb, Path<Booking> booking, ParcelSearch search) {
        Expression<String> name = cb.lower(cb.function("translate", String.class,
                booking.get("customer").get("name"), cb.literal(ACCENTED), cb.literal(PLAIN)));
        List<Predicate> options = new ArrayList<>();
        options.add(cb.and(search.nameWords().stream()
                .map(word -> contains(cb, name, word)).toArray(Predicate[]::new)));
        search.code().ifPresent(code -> options.add(contains(cb, booking.get("code"), code)));
        search.phoneDigits().ifPresent(digits ->
                options.add(contains(cb, booking.get("customer").get("phone"), digits)));
        return cb.or(options.toArray(Predicate[]::new));
    }

    private static Predicate contains(CriteriaBuilder cb, Expression<String> text, String part) {
        return cb.greaterThan(cb.locate(text, part), 0);
    }
}
