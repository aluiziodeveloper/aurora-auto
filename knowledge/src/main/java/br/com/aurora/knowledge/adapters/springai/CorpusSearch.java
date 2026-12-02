package br.com.aurora.knowledge.adapters.springai;

import br.com.aurora.knowledge.domain.AccessPolicy;
import br.com.aurora.knowledge.domain.Reader;
import br.com.aurora.shared.domain.PersonalDataMask;
import java.util.List;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;

/** The passages closest to a question, among the ones the reader may read (RN03). */
public final class CorpusSearch {

    private final VectorStore store;

    public CorpusSearch(VectorStore store) {
        this.store = store;
    }

    /**
     * The reader comes apart from the question: the filter is built from who asks, never from the text. The builder
     * passes each value as a value, so a quote in it cannot change the filter. The question goes to the embedding
     * model redacted (RN04): the embedding model is a model too, and may run outside the Aurora.
     */
    public List<Document> search(Reader reader, String question, int topK) {
        FilterExpressionBuilder filter = new FilterExpressionBuilder();
        return store.similaritySearch(SearchRequest.builder()
                .query(PersonalDataMask.redact(question))
                .topK(topK)
                .filterExpression(filter.in(
                                CorpusDocuments.READER,
                                AccessPolicy.readableBy(reader).toArray())
                        .build())
                .build());
    }
}
