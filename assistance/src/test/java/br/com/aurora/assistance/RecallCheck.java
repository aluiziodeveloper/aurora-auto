package br.com.aurora.assistance;

import br.com.aurora.assistance.application.AnswerQuestion;
import br.com.aurora.assistance.domain.Answer;
import br.com.aurora.assistance.domain.ConversationId;
import br.com.aurora.assistance.domain.Question;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.ollama.OllamaChatModel;
import org.springframework.ai.session.SessionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;

/**
 * Not part of the build: the conversation in the Postgres of the compose, in two runs of the JVM. The first one opens
 * it and goes past the view; the second one, as the application after a restart, asks for the plate. Run each one with
 * -Dtest=RecallCheck#opensTheConversation or #asksForThePlate, -Dsurefire.failIfNoSpecifiedTests=false and the same
 * -Dconversation=<id> (lesson 07-04).
 */
@SpringBootTest(
        properties = {
            "spring.datasource.url=jdbc:postgresql://postgres:5432/aurora",
            "spring.datasource.username=aurora",
            "spring.datasource.password=aurora",
            "aurora.assistance.conversation.summarize=false"
        })
// The assistant does not answer without the tools of the policy (lesson 12-04).
@Import(TestPolicyServer.class)
class RecallCheck {

    static final List<String> OPENING = List.of(
            "Bati o carro agora há pouco na Av. Paulista, 1500. A placa é BRA2E19, a apólice é a AUR-2026-000123, e o"
                    + " carro não liga. Preciso de guincho.",
            "O guincho já foi acionado?",
            "Quanto tempo o guincho costuma demorar?",
            "Posso deixar o carro na rua e ir embora?",
            "Preciso fazer boletim de ocorrência?",
            "O outro motorista fugiu. Isso muda alguma coisa?",
            "Quais documentos eu preciso juntar?",
            "Posso escolher a oficina?",
            "Como funciona a vistoria?",
            "A vistoria é presencial ou por foto?",
            "Quanto tempo leva para sair o orçamento?",
            "Tenho direito a carro reserva?");

    static final String PLATE =
            "Qual é a placa do meu carro e o endereço onde ele estava, que eu informei na primeira mensagem?";

    // Every call to Ollama, with the tokens of the request and the results of the tools it carries.
    @TestConfiguration
    static class MeasuredModel {

        @Bean
        @Primary
        ChatModel measuredModel(OllamaChatModel ollama) {
            return new ChatModel() {
                @Override
                public ChatResponse call(Prompt prompt) {
                    long start = System.nanoTime();
                    ChatResponse response = ollama.call(prompt);
                    System.out.printf(
                            "    call: %d tokens, %d ms%n",
                            response.getMetadata().getUsage().getPromptTokens(),
                            (System.nanoTime() - start) / 1_000_000);
                    prompt.getInstructions().stream()
                            .filter(ToolResponseMessage.class::isInstance)
                            .map(ToolResponseMessage.class::cast)
                            .flatMap(message -> message.getResponses().stream())
                            .forEach(result ->
                                    System.out.printf("    %s -> %s%n", result.name(), result.responseData()));
                    response.getResults()
                            .getFirst()
                            .getOutput()
                            .getToolCalls()
                            .forEach(call ->
                                    System.out.printf("    the model calls %s %s%n", call.name(), call.arguments()));
                    return response;
                }

                @Override
                public ChatOptions getOptions() {
                    return ollama.getOptions();
                }
            };
        }
    }

    @Autowired
    AnswerQuestion answerQuestion;

    @Autowired
    SessionService sessions;

    @Value("${conversation}")
    String conversation;

    // -Dquestion=... asks another one.
    @Value("${question:" + PLATE + "}")
    String question;

    @Test
    void opensTheConversation() {
        for (int n = 1; n <= OPENING.size(); n++) {
            System.out.printf("--- turn %d%n", n);
            answerQuestion.answer(new ConversationId(conversation), new Question(OPENING.get(n - 1)));
        }
        System.out.printf(
                "--- the active view: %d messages, from: %s%n",
                sessions.getActiveMessages(conversation).size(),
                sessions.getActiveMessages(conversation).getFirst().getText());
    }

    @Test
    void asksForThePlate() {
        System.out.printf(
                "--- after the restart: %d events in the log%n",
                sessions.getEvents(conversation).size());
        Answer answer = answerQuestion.answer(new ConversationId(conversation), new Question(question));
        System.out.printf("> %s%n%s%n", question, answer.text());
    }
}
