package com.reservas.api.common.web;

/** Patterns for texts a company writes and others read. Pages show them as they are, never as HTML. */
public final class PlainText {

    public static final String ONE_LINE = "[^\\p{Cntrl}]*";
    public static final String WITH_LINES = "[\\P{Cntrl}\\n]*";
    public static final String INVALID = "Tiene caracteres que no se pueden usar";

    private PlainText() {
    }
}
