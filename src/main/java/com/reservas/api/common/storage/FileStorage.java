package com.reservas.api.common.storage;

/**
 * Port for storing uploaded files. Today a local folder; a cloud bucket later
 * only needs another implementation of this interface.
 */
public interface FileStorage {

    /** Stores the content and returns the generated key. The key never comes from the client. */
    String save(byte[] content, String extension);

    byte[] load(String key);

    void delete(String key);
}
