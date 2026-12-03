package br.com.aurora.assistance.adapters.knowledge;

import br.com.aurora.assistance.application.AuroraDocuments;
import br.com.aurora.assistance.domain.DocumentAnswer;
import br.com.aurora.knowledge.adapters.springai.CitedAnswers;
import br.com.aurora.knowledge.adapters.springai.CorpusSearch;
import br.com.aurora.knowledge.domain.Answer;
import br.com.aurora.knowledge.domain.Citation;
import br.com.aurora.knowledge.domain.Reader;
import java.util.Optional;

/**
 * Adapter and anticorruption layer: asks the knowledge context and translates its answer to the assistant's words. The
 * answer is the cited one of lesson 09-08, with its citations checked: the assistant gets the answer, not the passages.
 */
public final class KnowledgeContextAnswers implements AuroraDocuments {

    /** The passages the answer gets: the k of the recall measured in lesson 09-10. */
    static final int PASSAGES = 4;

    private final CorpusSearch search;
    private final CitedAnswers answers;

    public KnowledgeContextAnswers(CorpusSearch search, CitedAnswers answers) {
        this.search = search;
        this.answers = answers;
    }

    @Override
    public Optional<DocumentAnswer> answer(String question) {
        // RN03: the reader comes from who is authenticated, never from the question (D61). Until module 13 gives the
        // insured an identity, the assistant reads as someone not identified: what everyone reads.
        Answer answer = answers.answer(question, search.search(Reader.anonymous(), question, PASSAGES));
        return switch (answer) {
            case Answer.Cited cited ->
                Optional.of(new DocumentAnswer(
                        cited.text(),
                        cited.citations().stream().map(Citation::label).toList()));
            case Answer.NoSource none -> Optional.empty();
        };
    }
}
