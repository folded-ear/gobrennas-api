package com.brennaswitzer.cookbook.services.storage;

import com.brennaswitzer.cookbook.util.FakeTransaction;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RemoveStoredFileTest {

    private static final String OLD = "old.jpg";

    private static final String NEW = "new.jpg";

    private final FakeStorage storage = new FakeStorage();

    private final RemoveStoredFile removeFile = new RemoveStoredFile(storage);

    private FakeTransaction tx;

    @BeforeEach
    void setUp() {
        storage.put(OLD);
        storage.put(NEW);
        tx = new FakeTransaction();
        removeFile.afterCommit(OLD);
        removeFile.afterRollback(NEW);
    }

    @AfterEach
    void tearDown() {
        tx.close();
    }

    @Test
    void nothingIsRemovedWhileTheTransactionIsUnderway() {
        assertTrue(storage.holds(OLD));
        assertTrue(storage.holds(NEW));
    }

    @Test
    void commit() {
        tx.commit();

        assertFalse(storage.holds(OLD));
        assertTrue(storage.holds(NEW));
    }

    @Test
    void rollback() {
        tx.rollBack();

        assertTrue(storage.holds(OLD));
        assertFalse(storage.holds(NEW));
    }

    @Test
    void nothingIsRemovedIfTheOutcomeIsUnknown() {
        tx.loseTrack();

        assertTrue(storage.holds(OLD));
        assertTrue(storage.holds(NEW));
    }

    @Test
    void aFailedRemovalGoesNoFurther() {
        storage.refuseToRemove(OLD);
        storage.put("another.jpg");
        removeFile.afterCommit("another.jpg");

        assertDoesNotThrow(tx::commit);

        assertTrue(storage.holds(OLD));
        assertFalse(storage.holds("another.jpg"));
    }

}
