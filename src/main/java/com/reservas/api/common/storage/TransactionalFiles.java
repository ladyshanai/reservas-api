package com.reservas.api.common.storage;

import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Files that go along with a row of the database. Call it inside the transaction that saves the row: whatever happens
 * to it, there is neither a row without its file nor a file nobody uses.
 */
@Component
public class TransactionalFiles {

    private final FileStorage storage;

    public TransactionalFiles(FileStorage storage) {
        this.storage = storage;
    }

    /** Stores the file and returns its key. If the transaction fails, the file is removed. */
    public String save(byte[] content, String extension) {
        String key = storage.save(content, extension);
        afterCompletion(key, false);
        return key;
    }

    /** Removes the file once the transaction is committed: if it fails, the row still needs it. */
    public void delete(String key) {
        afterCompletion(key, true);
    }

    private void afterCompletion(String key, boolean deleteIfCommitted) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if ((status == STATUS_COMMITTED) == deleteIfCommitted) {
                    storage.delete(key);
                }
            }
        });
    }
}
