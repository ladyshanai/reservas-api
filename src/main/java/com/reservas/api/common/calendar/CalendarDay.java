package com.reservas.api.common.calendar;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.function.Predicate;

/** One day of a public booking calendar: only the date and whether there is room. */
public record CalendarDay(LocalDate date, DayAvailability status) {

    /**
     * One day per date found in {@code items}, in date order: AVAILABLE if at least one item of that
     * day is still bookable, FULL otherwise.
     */
    public static <T> List<CalendarDay> summarize(List<T> items, Function<T, LocalDate> dateOf,
                                                  Predicate<T> bookable) {
        Map<LocalDate, Boolean> anyBookable = new TreeMap<>();
        for (T item : items) {
            anyBookable.merge(dateOf.apply(item), bookable.test(item), Boolean::logicalOr);
        }
        return anyBookable.entrySet().stream()
                .map(day -> new CalendarDay(day.getKey(), day.getValue() ? DayAvailability.AVAILABLE : DayAvailability.FULL))
                .toList();
    }

    /** Adds the closed days, in date order. A day that still has service keeps its own status. */
    public static List<CalendarDay> withClosed(List<CalendarDay> days, Collection<LocalDate> closed) {
        Map<LocalDate, CalendarDay> byDate = new TreeMap<>();
        closed.forEach(date -> byDate.put(date, new CalendarDay(date, DayAvailability.CLOSED)));
        days.forEach(day -> byDate.put(day.date(), day));
        return List.copyOf(byDate.values());
    }
}
