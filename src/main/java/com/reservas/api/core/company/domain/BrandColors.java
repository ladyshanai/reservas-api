package com.reservas.api.core.company.domain;

import com.reservas.api.common.exception.BusinessRuleException;

/**
 * Colors of a company, "#RRGGBB". The primary one is also used for links and as the background of white text, so it
 * must be readable on the light background of the website. On the secondary one the text adapts, so any will do.
 */
public record BrandColors(String primary, String secondary) {

    /** Background of the website (color "canvas" of its design system). */
    private static final String BACKGROUND = "#F8FAFC";
    /** WCAG 2.2 AA for text. */
    private static final double MIN_CONTRAST = 4.5;

    public BrandColors {
        if (contrast(primary, BACKGROUND) < MIN_CONTRAST) {
            throw new BusinessRuleException(
                    "El color principal es muy claro para leerse en la web. Elegí uno más oscuro.");
        }
    }

    private static double contrast(String color, String background) {
        double[] luminances = {luminance(color), luminance(background)};
        double lighter = Math.max(luminances[0], luminances[1]);
        double darker = Math.min(luminances[0], luminances[1]);
        return (lighter + 0.05) / (darker + 0.05);
    }

    /** Relative luminance, as WCAG defines it. */
    private static double luminance(String color) {
        return 0.2126 * channel(color, 1) + 0.7152 * channel(color, 3) + 0.0722 * channel(color, 5);
    }

    private static double channel(String color, int start) {
        double value = Integer.parseInt(color.substring(start, start + 2), 16) / 255.0;
        return value <= 0.03928 ? value / 12.92 : Math.pow((value + 0.055) / 1.055, 2.4);
    }
}
