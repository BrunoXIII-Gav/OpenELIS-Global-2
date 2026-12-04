package org.openelisglobal.testadditionalfield.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;

record TestDocumentConfig(List<String> mimeTypes, int maxSizeMb) {
    static TestDocumentConfig parse(String metadata) {
        List<String> types = new ArrayList<>();
        int size = 10;
        try {
            var document = new ObjectMapper().readTree(metadata).path("document");
            if (document.path("accept").isArray())
                document.path("accept").forEach(value -> {
                    if (!value.asText().isBlank())
                        types.add(value.asText().trim());
                });
            if (document.path("maxSizeMb").isNumber() && document.path("maxSizeMb").asInt() > 0)
                size = document.path("maxSizeMb").asInt();
        } catch (Exception ignored) {
            // Existing document defaults also apply to missing metadata.
        }
        return new TestDocumentConfig(types.isEmpty() ? List.of("application/pdf") : List.copyOf(types), size);
    }
}
