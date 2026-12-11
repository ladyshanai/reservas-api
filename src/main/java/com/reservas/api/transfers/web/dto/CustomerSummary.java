package com.reservas.api.transfers.web.dto;

import com.reservas.api.core.user.domain.User;

/** Who made a request, so the company can contact the customer. */
public record CustomerSummary(Long id, String name, String phone) {

    public static CustomerSummary from(User user) {
        return new CustomerSummary(user.getId(), user.getName(), user.getPhone());
    }
}
