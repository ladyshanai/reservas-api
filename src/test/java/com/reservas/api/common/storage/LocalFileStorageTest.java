package com.reservas.api.common.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.reservas.api.common.exception.NotFoundException;

class LocalFileStorageTest {

    @TempDir
    Path folder;

    @Test
    void savesWithARandomNameAndLoadsIt() {
        LocalFileStorage storage = new LocalFileStorage(folder.toString());

        String key = storage.save(new byte[] {1, 2, 3}, "jpg");

        assertThat(key).matches("^[0-9a-f-]{36}\\.jpg$");
        assertThat(storage.load(key)).containsExactly(1, 2, 3);
        storage.delete(key);
        assertThatThrownBy(() -> storage.load(key)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void neverReadsOutsideItsFolder() {
        LocalFileStorage storage = new LocalFileStorage(folder.toString());

        assertThatThrownBy(() -> storage.load("../../etc/passwd")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> storage.load("..\\..\\windows\\win.ini")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> storage.save(new byte[] {1}, "../jpg")).isInstanceOf(IllegalArgumentException.class);
    }
}
