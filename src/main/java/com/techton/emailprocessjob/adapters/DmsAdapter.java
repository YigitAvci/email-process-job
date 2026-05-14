package com.techton.emailprocessjob.adapters;

import java.io.InputStream;

public interface DmsAdapter {
    // InputStream alarak memory'i şişirmeden doğrudan akış (piping) yapar
    String uploadDocumentStream(String fileName, InputStream inputStream);
}