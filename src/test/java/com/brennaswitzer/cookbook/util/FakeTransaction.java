package com.brennaswitzer.cookbook.util;

import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;

/**
 * I let code register for a transaction's completion on the current thread,
 * without there being a transaction.
 */
public class FakeTransaction implements AutoCloseable {

    public FakeTransaction() {
        TransactionSynchronizationManager.initSynchronization();
    }

    public void commit() {
        var registered = end();
        registered.forEach(TransactionSynchronization::afterCommit);
        complete(registered, TransactionSynchronization.STATUS_COMMITTED);
    }

    public void rollBack() {
        complete(end(), TransactionSynchronization.STATUS_ROLLED_BACK);
    }

    public void loseTrack() {
        complete(end(), TransactionSynchronization.STATUS_UNKNOWN);
    }

    /**
     * I abandon the transaction, if it's still underway.
     */
    @Override
    public void close() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    private List<TransactionSynchronization> end() {
        var registered = TransactionSynchronizationManager.getSynchronizations();
        TransactionSynchronizationManager.clearSynchronization();
        return registered;
    }

    private void complete(List<TransactionSynchronization> registered,
                          int status) {
        registered.forEach(s -> s.afterCompletion(status));
    }

}
