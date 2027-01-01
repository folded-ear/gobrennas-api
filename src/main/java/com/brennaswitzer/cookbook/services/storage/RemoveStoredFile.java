package com.brennaswitzer.cookbook.services.storage;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * I remove stored files once the current transaction completes. Removal is
 * best effort: I log a failure, and carry on.
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class RemoveStoredFile {

    private final StorageService storageService;

    /**
     * I remove the file if the current transaction commits.
     */
    public void afterCommit(String ref) {
        removeOn(TransactionSynchronization.STATUS_COMMITTED, ref);
    }

    /**
     * I remove the file if the current transaction rolls back.
     */
    public void afterRollback(String ref) {
        removeOn(TransactionSynchronization.STATUS_ROLLED_BACK, ref);
    }

    private void removeOn(int desiredStatus, String ref) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == desiredStatus) remove(ref);
            }
        });
    }

    private void remove(String ref) {
        try {
            storageService.remove(ref);
        } catch (RuntimeException e) {
            log.warn("Failed to remove stored file '{}'", ref, e);
        }
    }

}
