package com.assessment.txn.ingestion;

import java.io.IOException;
import java.util.List;

/** Port: any replaceable input source (file, queue, API, ...). */
public interface TransactionSource {
    List<IncomingRequest> readAll() throws IOException;
}
