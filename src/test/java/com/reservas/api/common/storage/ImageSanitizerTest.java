package com.reservas.api.common.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;

import com.reservas.api.common.exception.BusinessRuleException;
import com.reservas.api.common.storage.ImageSanitizer.SanitizedImage;
import com.reservas.api.support.TestImages;

class ImageSanitizerTest {

    private final ImageSanitizer sanitizer = new ImageSanitizer();

    @Test
    void removesLocationMetadataAndHiddenTrailingData() throws IOException {
        byte[] original = TestImages.jpegWithMetadata();
        assertThat(new String(original, StandardCharsets.ISO_8859_1)).contains(TestImages.GPS_MARKER);

        SanitizedImage clean = sanitizer.sanitize(original);

        String stored = new String(clean.content(), StandardCharsets.ISO_8859_1);
        assertThat(stored).doesNotContain(TestImages.GPS_MARKER).doesNotContain("<?php");
        assertThat(clean.contentType()).isEqualTo("image/jpeg");
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(clean.content()));
        assertThat(image.getWidth()).isEqualTo(32);
    }

    @Test
    void keepsPngAsPng() {
        assertThat(sanitizer.sanitize(TestImages.png()).contentType()).isEqualTo("image/png");
    }

    @Test
    void rejectsAProgramRenamedAsAPhoto() {
        byte[] executable = "MZ\u0090\0\u0003 this program cannot be run in DOS mode".getBytes(StandardCharsets.ISO_8859_1);

        assertThatThrownBy(() -> sanitizer.sanitize(executable))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Solo se aceptan fotos JPG o PNG.");
    }

    @Test
    void rejectsAFileThatOnlyPretendsToBeAJpeg() {
        byte[] fake = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 'n', 'o', 't', ' ', 'a', 'n', ' ', 'i', 'm', 'a', 'g', 'e'};

        assertThatThrownBy(() -> sanitizer.sanitize(fake)).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void rejectsSvgAndOtherFormats() {
        byte[] svg = "<svg xmlns='http://www.w3.org/2000/svg'><script>alert(1)</script></svg>"
                .getBytes(StandardCharsets.UTF_8);

        assertThatThrownBy(() -> sanitizer.sanitize(svg)).isInstanceOf(BusinessRuleException.class);
    }
}
