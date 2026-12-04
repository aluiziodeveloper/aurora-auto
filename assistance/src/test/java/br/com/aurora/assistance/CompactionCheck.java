package br.com.aurora.assistance;

import br.com.aurora.assistance.application.AnswerQuestion;
import br.com.aurora.assistance.domain.Answer;
import br.com.aurora.assistance.domain.ConversationId;
import br.com.aurora.assistance.domain.Question;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.ollama.OllamaChatModel;
import org.springframework.ai.session.EventType;
import org.springframework.ai.session.SessionEvent;
import org.springframework.ai.session.SessionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;

/**
 * Not part of the build: the 45 turns of lesson 07-01 through the assistant and the Ollama in the compose, with the
 * compaction of the configuration. Prints the tokens of each request to the model, as Ollama counted them. Run it with
 * -Dtest=CompactionCheck -Dsurefire.failIfNoSpecifiedTests=false, and -Daurora.assistance.conversation.summarize=false
 * for the window alone (lesson 07-03).
 */
@SpringBootTest
// The assistant does not answer without the tools of the policy (lesson 12-04).
@Import(TestPolicyServer.class)
class CompactionCheck {

    static final String FIRST = "Bati o carro agora há pouco na Av. Paulista, 1500. A placa é BRA2E19, a apólice é a"
            + " AUR-2026-000123, e o carro não liga. Preciso de guincho.";

    static final String PLATE =
            "Qual é a placa do meu carro e o endereço onde ele estava, que eu informei na primeira mensagem?";

    static final List<String> WAITING = List.of(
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
            "Tenho direito a carro reserva?",
            "Uso o carro para trabalhar. O que eu faço enquanto isso?",
            "Se o conserto passar do valor do carro, o que acontece?",
            "Como é calculada a indenização de perda total?",
            "A franquia é descontada na perda total?",
            "Posso acompanhar o sinistro pelo aplicativo?",
            "Bom dia, voltei. Alguma novidade?",
            "A oficina pediu uma peça que está em falta. Isso atrasa?",
            "Posso pagar a franquia parcelado?",
            "Se eu não concordar com o orçamento, posso contestar?",
            "Meu seguro vai ficar mais caro na renovação?",
            "Quem paga o conserto do outro carro, se eu tiver culpa?",
            "Tenho cobertura para terceiros?",
            "O que é bônus no seguro?");

    static final List<String> A_WEEK_LATER = List.of(
            "Voltei depois de uma semana. O carro ainda está na oficina?",
            "A oficina disse que falta o para-choque. Quem compra?",
            "Posso levar o carro para outra oficina no meio do conserto?",
            "O que acontece se a oficina atrasar mais um mês?",
            "Tenho direito a reembolso do táxi que peguei?",
            "Como eu mando a nota fiscal do táxi?",
            "O pintor vai combinar a cor certa?",
            "Se o conserto ficar ruim, a garantia é de quanto tempo?",
            "Posso pedir uma segunda vistoria?",
            "O alarme parou de funcionar depois da batida. Entra no conserto?",
            "Recebi uma ligação dizendo ser da Aurora. Como confiro?",
            "Quanto tempo depois do conserto eu posso renovar?",
            "Meu filho pode dirigir o carro consertado?",
            "Se eu vender o carro, o seguro passa para o comprador?",
            "Posso mudar o endereço de pernoite?",
            "O que acontece se eu atrasar a parcela do seguro?",
            "Vocês têm assistência para pane seca?",
            "E para troca de pneu?");

    // Every call to Ollama, the turns and the summaries, with the tokens of the request.
    @TestConfiguration
    static class MeasuredModel {

        @Bean
        @Primary
        ChatModel measuredModel(OllamaChatModel ollama) {
            // The calls of the assistant set no options: each one goes with the Ollama options of application.yaml,
            // temperature 0, seed 42 and think off.
            return prompt -> {
                long start = System.nanoTime();
                ChatResponse response = ollama.call(new Prompt(prompt.getInstructions(), ollama.getDefaultOptions()));
                boolean summary = String.valueOf(prompt.getSystemMessage().getText())
                        .startsWith("You are a conversation summarizer");
                System.out.printf(
                        "    %s: %d tokens, %d ms%n",
                        summary ? "summary" : "turn",
                        response.getMetadata().getUsage().getPromptTokens(),
                        (System.nanoTime() - start) / 1_000_000);
                if (summary) {
                    System.out.printf(
                            "%s%n", response.getResults().getFirst().getOutput().getText());
                }
                return response;
            };
        }
    }

    @Autowired
    AnswerQuestion answerQuestion;

    @Autowired
    SessionService sessions;

    @Test
    void theConversationOfLesson0701() {
        ConversationId conversation = ConversationId.newOne();
        List<String> turns = Stream.of(List.of(FIRST), WAITING, List.of(PLATE), A_WEEK_LATER, List.of(PLATE))
                .flatMap(List::stream)
                .toList();
        for (int n = 1; n <= turns.size(); n++) {
            System.out.printf("--- turn %d%n", n);
            Answer answer = answerQuestion.answer(conversation, new Question(turns.get(n - 1)));
            if (turns.get(n - 1).equals(PLATE)) {
                System.out.printf("> %s%n%s%n", PLATE, answer.text());
            }
        }

        List<SessionEvent> events = sessions.getEvents(conversation.value());
        System.out.printf(
                "--- the log: %d messages, %d compactions; the active view: %d messages%n",
                events.stream()
                        .filter(e -> e.getType().equals(EventType.MESSAGE) && !e.isSynthetic())
                        .count(),
                events.stream()
                        .filter(e -> e.getType().equals(EventType.COMPACTION))
                        .count(),
                sessions.getActiveMessages(conversation.value()).size());
        sessions.getActiveMessages(conversation.value()).stream()
                .filter(message -> message.getMessageType() == MessageType.ASSISTANT)
                .findFirst()
                .ifPresent(first -> System.out.printf("--- the first answer in the view%n%s%n", first.getText()));
    }
}
