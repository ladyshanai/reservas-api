package com.reservas.api.common.storage;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.UUID;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.reservas.api.common.exception.NotFoundException;

/**
 * Stores files in a folder of the server, with random names.
 * Keys are validated against a strict pattern, so a key can never point outside the folder.
 */
@Component
public class LocalFileStorage implements FileStorage {

    private static final Logger log = LoggerFactory.getLogger(LocalFileStorage.class);
    private static final Pattern EXTENSION = Pattern.compile("^[a-z]{3,4}$");
    private static final Pattern KEY = Pattern.compile("^[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}\\.[a-z]{3,4}$");

    private final Path root;

    public LocalFileStorage(@Value("${app.storage.photos-dir}") String directory) {
        this.root = Path.of(directory).toAbsolutePath().normalize();
        try {
            Files.createDirectories(root);
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo crear la carpeta de archivos: " + root, e);
        }
        log.info("Archivos subidos en {}", root);
    }

    @Override
    public String save(byte[] content, String extension) {
        if (!EXTENSION.matcher(extension).matches()) {
            throw new IllegalArgumentException("Extensión inválida");
        }
        String key = UUID.randomUUID() + "." + extension;
        try {
            Files.write(resolve(key), content, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo guardar el archivo", e);
        }
        return key;
    }

    @Override
    public byte[] load(String key) {
        try {
            return Files.readAllBytes(resolve(key));
        } catch (java.nio.file.NoSuchFileException e) {
            log.warn("Falta el archivo {} en la carpeta de archivos", key);
            throw new NotFoundException("El archivo no existe.");
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo leer el archivo", e);
        }
    }

    @Override
    public void delete(String key) {
        try {
            Files.deleteIfExists(resolve(key));
        } catch (IOException e) {
            log.warn("No se pudo borrar el archivo {}", key, e);
        }
    }

    private Path resolve(String key) {
        if (key == null || !KEY.matcher(key).matches()) {
            throw new IllegalArgumentException("Clave de archivo inválida");
        }
        Path path = root.resolve(key).normalize();
        if (!path.getParent().equals(root)) {
            throw new IllegalArgumentException("Clave de archivo inválida");
        }
        return path;
    }
}
