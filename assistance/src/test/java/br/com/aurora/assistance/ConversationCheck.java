package br.com.aurora.assistance;

import br.com.aurora.assistance.application.AnswerQuestion;
import br.com.aurora.assistance.domain.Answer;
import br.com.aurora.assistance.domain.ConversationId;
import br.com.aurora.assistance.domain.Question;
import org.junit.jupiter.api.Test;
import org.springframework.ai.session.SessionEvent;
import org.springframework.ai.session.SessionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/**
 * Not part of the build: INC-07 again, through the assistant and the Ollama in the compose. The question about the
 * plate in the same conversation as the first message, and in a new one. Run it with -Dtest=ConversationCheck
 * -Dsurefire.failIfNoSpecifiedTests=false (lesson 07-02).
 */
@SpringBootTest
// The assistant does not answer without the tools of the policy (lesson 12-04).
@Import(TestPolicyServer.class)
class ConversationCheck {

    static final Question FIRST = new Question("Bati o carro agora há pouco na Av. Paulista, 1500. A placa é BRA2E19,"
            + " a apólice é a AUR-2026-000123, e o carro não liga. Preciso de guincho.");

    static final Question PLATE = new Question("O guincho já foi acionado? Qual placa você anotou?");

    @Autowired
    AnswerQuestion answerQuestion;

    @Autowired
    SessionService sessions;

    @Test
    void remembersTheFirstMessage() {
        ConversationId conversation = ConversationId.newOne();
        ask("conversation 1", conversation, FIRST);
        ask("conversation 1", conversation, PLATE);
        ask("conversation 2", ConversationId.newOne(), PLATE);

        System.out.printf("--- the session of conversation 1%n");
        for (SessionEvent event : sessions.getEvents(conversation.value())) {
            // A message that only calls tools has no text.
            String text = event.hasMessage()
                    ? String.valueOf(event.getMessage().getText())
                    : event.getPayload().toString();
            System.out.printf(
                    "%s %s: %s%n",
                    event.getType(),
                    event.hasMessage() ? event.getMessage().getMessageType() : "",
                    text.length() > 70 ? text.substring(0, 70) + "…" : text);
        }
    }

    private void ask(String label, ConversationId conversation, Question question) {
        long start = System.nanoTime();
        Answer answer = answerQuestion.answer(conversation, question);
        System.out.printf(
                "--- %s, %d ms%n> %s%n%s%n",
                label, (System.nanoTime() - start) / 1_000_000, question.text(), answer.text());
    }
}
