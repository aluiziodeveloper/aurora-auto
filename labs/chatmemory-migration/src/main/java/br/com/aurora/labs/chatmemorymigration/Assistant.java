package br.com.aurora.labs.chatmemorymigration;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.session.advisor.SessionAdvisors;

/** The assistant after the migration: each conversation is a session, by its id. */
public class Assistant {

    static final String SYSTEM = """
            Você é o assistente virtual da Aurora Auto Seguros. Atenda os segurados com simpatia, \
            em português, em no máximo duas frases.""";

    private final ChatClient chatClient;

    public Assistant(ChatClient.Builder builder, SessionAdvisors.Builder sessions) {
        this.chatClient =
                builder.defaultSystem(SYSTEM).defaultAdvisors(sessions.build()).build();
    }

    public String ask(String conversation, String question) {
        String answer = chatClient
                .prompt()
                .user(question)
                .advisors(SessionAdvisors.session(conversation))
                .call()
                .content();
        return answer == null ? "" : answer;
    }
}
