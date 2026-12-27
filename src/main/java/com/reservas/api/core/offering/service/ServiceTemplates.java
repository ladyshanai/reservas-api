package com.reservas.api.core.offering.service;

import java.util.List;

import com.reservas.api.core.offering.domain.Offering;

/** Services a new company starts with. Implemented by the module that runs them. */
public interface ServiceTemplates {

    /** Not saved, and enabled as any new one: whoever creates the company turns them off. */
    List<Offering> newServices();
}
