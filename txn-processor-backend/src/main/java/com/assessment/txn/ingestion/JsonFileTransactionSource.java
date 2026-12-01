package com.assessment.txn.ingestion;

import com.assessment.txn.domain.TransactionPayload;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Reads a .json file (array of objects) or a .jsonl file (one object per line) using NIO.
 * Garbage elements and unparseable lines become empty payloads, so they surface as validation
 * failures instead of aborting the batch. Decimals keep their exact text (no double rounding).
 */
public class JsonFileTransactionSource implements TransactionSource {

    private final Path path;
    private final ObjectMapper mapper;

    public JsonFileTransactionSource(Path path, ObjectMapper mapper) {
        this.path = path;
        this.mapper = mapper.copy().enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
    }

    @Override
    public List<IncomingRequest> readAll() throws IOException {
        List<IncomingRequest> out = new ArrayList<>();
        String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
        if (name.endsWith(".jsonl")) {
            try (BufferedReader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (line.isBlank()) continue;
                    try {
                        out.add(toRequest(mapper.readTree(line)));
                    } catch (JsonProcessingException e) {
                        out.add(toRequest(null));
                    }
                }
            }
        } else {
            try (InputStream in = Files.newInputStream(path)) {
                JsonNode root = mapper.readTree(in);
                if (root == null || root.isMissingNode()) throw new IOException("input file is empty");
                if (root.isArray()) root.forEach(n -> out.add(toRequest(n)));
                else if (root.isObject()) out.add(toRequest(root));
                else throw new IOException("input must be a JSON array or object");
            }
        }
        return out;
    }

    private static IncomingRequest toRequest(JsonNode n) {
        if (n == null || !n.isObject()) {
            return new IncomingRequest(null, new TransactionPayload(null, null, null, null, null, null, null, null));
        }
        String requestId = text(n, "requestId");
        TransactionPayload p = new TransactionPayload(requestId, text(n, "transactionId"), text(n, "sequenceNumber"),
                text(n, "accountId"), text(n, "transactionType"), text(n, "amount"), text(n, "currency"), text(n, "reversalOf"));
        return new IncomingRequest(requestId, p);
    }

    private static String text(JsonNode n, String field) {
        JsonNode v = n.get(field);
        if (v == null || v.isNull() || v.isContainerNode()) return null;
        return v.asText();
    }
}
