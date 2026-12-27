package com.reservas.api.platform;

import java.util.Set;
import java.util.regex.Pattern;

import com.reservas.api.common.exception.BusinessRuleException;

/** Name of a company in its address. It never changes: it is in the links and the QR codes already handed over. */
record CompanySlug(String value) {

    private static final Pattern VALID = Pattern.compile("^(?=.{3,60}$)[a-z0-9]+(-[a-z0-9]+)*$");
    /** Addresses the platform may need, or that would pass for it. */
    private static final Set<String> RESERVED = Set.of("admin", "administracion", "api", "app", "ayuda", "blog",
            "cdn", "correo", "demo", "ftp", "localhost", "mail", "mercadopago", "pagos", "panel", "plataforma",
            "prueba", "reservas", "seguridad", "smtp", "soporte", "static", "status", "test", "web", "www");

    CompanySlug {
        if (value == null || !VALID.matcher(value).matches()) {
            throw new BusinessRuleException("La dirección lleva entre 3 y 60 letras minúsculas sin acento, números y"
                    + " guiones, por ejemplo viajes-del-sur.");
        }
        if (RESERVED.contains(value)) {
            throw new BusinessRuleException("La dirección «%s» está reservada. Elegí otra.".formatted(value));
        }
    }
}
