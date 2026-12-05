package br.com.aurora.assistance.application;

import br.com.aurora.assistance.domain.Answer;
import br.com.aurora.assistance.domain.ConversationId;
import br.com.aurora.assistance.domain.Question;

/** An agent that answers a turn of a conversation: the assistant and the notice agent (lesson 15-05). */
public interface Agent {

    Answer answer(ConversationId conversation, Question question);
}
