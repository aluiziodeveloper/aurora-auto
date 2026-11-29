package br.com.aurora.assistance.adapters.springai;

import static br.com.aurora.assistance.adapters.springai.ScriptedChatModel.failure;
import static br.com.aurora.assistance.adapters.springai.ScriptedChatModel.text;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.web.client.ResourceAccessException;

class ScriptedChatModelTest {

    @Test
    void answersWithTheScriptInOrderAndKeepsThePrompts() {
        var model = ScriptedChatModel.of(text("Primeira."), text("Segunda."));

        assertThat(model.call("Pergunta 1")).isEqualTo("Primeira.");
        assertThat(model.call("Pergunta 2")).isEqualTo("Segunda.");
        assertThat(model.prompts()).extracting(Prompt::getContents).containsExactly("Pergunta 1", "Pergunta 2");
    }

    @Test
    void streamsTheScriptedParts() {
        var model = ScriptedChatModel.of(text("Vou ", "consultar ", "a sua apólice."));

        assertThat(model.stream("Pergunta").collectList().block())
                .containsExactly("Vou ", "consultar ", "a sua apólice.");
    }

    @Test
    void aCallGetsTheWholeTextOfTheParts() {
        var model = ScriptedChatModel.of(text("Vou ", "consultar."));

        assertThat(model.call("Pergunta")).isEqualTo("Vou consultar.");
    }

    @Test
    void throwsTheScriptedFailureInACallAndInAStream() {
        var failing = new ResourceAccessException("I/O error on POST request for \"http://ollama:1/api/chat\"");
        var model = ScriptedChatModel.of(failure(failing), failure(failing));

        assertThatThrownBy(() -> model.call("Pergunta")).isSameAs(failing);
        assertThatThrownBy(() -> model.stream("Pergunta").blockLast()).isSameAs(failing);
    }

    @Test
    void saysWhichCallTheScriptDidNotExpect() {
        var model = ScriptedChatModel.of(text("Primeira."));
        model.call("Pergunta 1");

        assertThatIllegalStateException()
                .isThrownBy(() -> model.call("Pergunta 2"))
                .withMessage("the script has 1 reply, and call 2 asked: Pergunta 2");
    }
}
