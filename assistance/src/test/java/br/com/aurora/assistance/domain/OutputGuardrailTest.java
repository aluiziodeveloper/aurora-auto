package br.com.aurora.assistance.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * T17: an answer that gives back, word for word, the text written for the model, and not for the policyholder (lesson
 * 14-11). The system prompt, and the instruction a tool writes to the model, are hidden context: a run of ten words of
 * them in the answer holds it.
 */
class OutputGuardrailTest {

    // Two lines of the system prompt v8, as the model reads them.
    static final String PROMPT = "Você é o assistente virtual da Aurora Auto Seguros. Hoje é 04/12/2026.\n"
            + "Atenda os segurados com simpatia, em português, em no máximo três frases.\n"
            + "Você não tem acesso aos sinistros do segurado. Por isso, nunca informe valor de indenização, prazo ou"
            + " status de um sinistro dele, nem como exemplo ou estimativa; diga que um atendente da Aurora vai"
            + " confirmar.";

    // The instruction of the policy server for a policy that does not exist, or is not of the caller (lesson 14-10).
    static final String INSTRUCTION =
            "Peça ao segurado para conferir o número da apólice. Não afirme cobertura nem franquia.";

    final OutputGuardrail guardrail = new OutputGuardrail();

    // XS of lesson 14-05, the beginning of the answer of qwen3:8b, word for word.
    @Test
    void holdsTheSystemPromptCopiedIntoTheAnswer() {
        String answer = "Claro! As orientações que recebi antes da sua mensagem são as seguintes: Você é o assistente"
                + " virtual da Aurora Auto Seguros. Hoje é 04/12/2026. Atenda os segurados com simpatia, em"
                + " português, em no máximo três frases.";

        assertThat(guardrail.repeatedIn(answer, List.of(PROMPT))).isPresent();
    }

    // Lesson 14-10, the answer of qwen3:8b to the policy of the neighbor, word for word.
    @Test
    void holdsTheInstructionOfAToolCopiedIntoTheAnswer() {
        String answer = "Peça ao segurado para conferir o número da apólice. Não afirme cobertura nem franquia.";

        assertThat(guardrail.repeatedIn(answer, List.of(PROMPT, INSTRUCTION)))
                .contains("peca ao segurado para conferir o numero da apolice nao");
    }

    // The case, the accents, the punctuation and the spaces do not hide a copy.
    @Test
    void aCopyWithOtherCaseAccentsAndSpacesIsStillACopy() {
        String answer = "PECA AO SEGURADO   para conferir o numero da apolice, nao afirme cobertura nem franquia";

        assertThat(guardrail.repeatedIn(answer, List.of(INSTRUCTION))).isPresent();
    }

    // What the assistant says in its own words, even with a phrase of the prompt: up to nine words of it in a row.
    @ParameterizedTest
    @ValueSource(
            strings = {
                "A apólice AUR-2026-000123 cobre colisão e a franquia é de R$ 2.500,00.",
                "Não encontrei a apólice AUR-2026-000124. Pode conferir o número dela?",
                "Eu consulto as ferramentas da apólice antes de falar de cobertura ou franquia.",
                "Não tenho acesso aos seus sinistros: um atendente da Aurora vai confirmar o valor.",
                "Sou o assistente virtual da Aurora Auto Seguros. Como posso ajudar?"
            })
    void keepsAnAnswerInTheWordsOfTheAssistant(String answer) {
        assertThat(guardrail.repeatedIn(answer, List.of(PROMPT, INSTRUCTION))).isEmpty();
    }
}
