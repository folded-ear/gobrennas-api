package com.brennaswitzer.cookbook.services.storage;

public interface ScratchFileDetails extends FileDetails {

    void copyTo(String targetFilename);

    void moveTo(String targetFilename);

    void remove();

}
