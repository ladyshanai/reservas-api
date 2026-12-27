package com.reservas.api.core.rate.domain;

import java.time.LocalDate;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

import org.jspecify.annotations.Nullable;

/**
 * Every price of one offering, and the only place that decides which one applies: the price of the route if it has one
 * in force that day, otherwise the general one (without route).
 */
public record PriceList(List<Rate> rates) {

    public Optional<Rate> inForce(String variant, @Nullable Long routeId, LocalDate date) {
        Optional<Rate> own = routeId == null ? Optional.empty() : latest(variant, routeId, date);
        return own.or(() -> latest(variant, null, date));
    }

    /** What a customer can be charged that day, whatever they choose. routeIds: may hold a null (no route). */
    public List<Rate> inForce(Collection<String> variants, Collection<@Nullable Long> routeIds, LocalDate date) {
        return variants.stream()
                .flatMap(variant -> routeIds.stream().map(routeId -> inForce(variant, routeId, date)))
                .flatMap(Optional::stream)
                .distinct()
                .toList();
    }

    public boolean coversAll(Collection<String> variants, Collection<@Nullable Long> routeIds, LocalDate date) {
        return variants.stream().allMatch(variant ->
                routeIds.stream().allMatch(routeId -> inForce(variant, routeId, date).isPresent()));
    }

    /** The one in force that day and the ones that start later, oldest first, exactly for that route (or none). */
    public List<Rate> currentAndUpcoming(String variant, @Nullable Long routeId, LocalDate date) {
        Optional<Rate> current = latest(variant, routeId, date);
        return of(variant, routeId)
                .filter(rate -> rate.getValidFrom().isAfter(date) || current.filter(rate::equals).isPresent())
                .sorted(Comparator.comparing(Rate::getValidFrom))
                .toList();
    }

    private Optional<Rate> latest(String variant, @Nullable Long routeId, LocalDate date) {
        return of(variant, routeId)
                .filter(rate -> !rate.getValidFrom().isAfter(date))
                .max(Comparator.comparing(Rate::getValidFrom));
    }

    private Stream<Rate> of(String variant, @Nullable Long routeId) {
        return rates.stream()
                .filter(rate -> rate.getVariant().equals(variant) && Objects.equals(rate.getRouteId(), routeId));
    }
}
