package com.brennaswitzer.cookbook.services.storage;

import java.util.HashSet;
import java.util.Set;

/**
 * I am an in-memory store of object keys, some of which I can be told to
 * refuse to remove.
 */
public class FakeStorage extends LocalStorageService {

    private final Set<String> objectKeys = new HashSet<>();

    private final Set<String> unremovable = new HashSet<>();

    public void put(String objectKey) {
        objectKeys.add(objectKey);
    }

    public boolean holds(String objectKey) {
        return objectKeys.contains(objectKey);
    }

    public void refuseToRemove(String objectKey) {
        unremovable.add(objectKey);
    }

    @Override
    public String copy(String source, String dest) {
        if (!holds(source)) {
            throw new IllegalArgumentException(
                    "Unknown file '" + source + "'");
        }
        put(dest);
        return dest;
    }

    @Override
    public void remove(String objectKey) {
        if (unremovable.contains(objectKey)) {
            throw new IllegalStateException(
                    "Refusing to remove '" + objectKey + "'");
        }
        objectKeys.remove(objectKey);
    }

}
