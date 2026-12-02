package br.com.aurora.knowledge.adapters.springai;

import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;

/**
 * An embedding model that writes the prefixes its model card asks for, which Spring AI does not (D57).
 *
 * <p>The vector store embeds a question with {@link #embed(String)} and a passage through
 * {@link #getEmbeddingContent(Document)}: each one gets its own prefix, only on the way to the model. The stored text
 * keeps no prefix.
 */
public final class PrefixedEmbeddingModel implements EmbeddingModel {

    private final EmbeddingModel model;
    private final String queryPrefix;
    private final String documentPrefix;

    public PrefixedEmbeddingModel(EmbeddingModel model, String queryPrefix, String documentPrefix) {
        this.model = model;
        this.queryPrefix = queryPrefix;
        this.documentPrefix = documentPrefix;
    }

    /** The prefixes of the embeddinggemma card, as the lab of lesson 09-03 measured them. */
    public static PrefixedEmbeddingModel embeddingGemma(EmbeddingModel model) {
        return new PrefixedEmbeddingModel(model, "task: search result | query: ", "title: none | text: ");
    }

    @Override
    public EmbeddingResponse call(EmbeddingRequest request) {
        return model.call(request);
    }

    @Override
    public float[] embed(String text) {
        return model.embed(queryPrefix + text);
    }

    @Override
    public @Nullable String getEmbeddingContent(Document document) {
        String text = document.getText();
        return text == null ? null : documentPrefix + text;
    }

    @Override
    public float[] embed(Document document) {
        return model.embed(List.of(String.valueOf(getEmbeddingContent(document))))
                .getFirst();
    }

    @Override
    public int dimensions() {
        return model.dimensions();
    }
}
