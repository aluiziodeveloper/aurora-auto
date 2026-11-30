package br.com.aurora.labs.chatmemorymigration;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.session.CreateSessionRequest;
import org.springframework.ai.session.SessionAlreadyExistsException;
import org.springframework.ai.session.SessionService;
import org.springframework.jdbc.BadSqlGrammarException;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Copies the conversations ChatMemory kept in SPRING_AI_CHAT_MEMORY to sessions: the session memory has its own tables
 * and does not read that one. ChatMemory kept only the last messages of each conversation, so that is what comes over.
 */
public class ChatMemoryImport {

    /** One conversation: how many messages it had, and whether they became a new session. */
    public record Result(String conversation, int messages, boolean imported) {}

    private final JdbcTemplate jdbc;
    private final SessionService sessions;

    public ChatMemoryImport(JdbcTemplate jdbc, SessionService sessions) {
        this.jdbc = jdbc;
        this.sessions = sessions;
    }

    public List<Result> run() {
        Map<String, List<Message>> conversations = new LinkedHashMap<>();
        try {
            jdbc.query(
                    "SELECT conversation_id, type, content FROM SPRING_AI_CHAT_MEMORY"
                            + " ORDER BY conversation_id, sequence_id",
                    row -> {
                        conversations
                                .computeIfAbsent(row.getString("conversation_id"), id -> new ArrayList<>())
                                .add(message(row.getString("type"), row.getString("content")));
                    });
        } catch (BadSqlGrammarException noTable) {
            return List.of();
        }
        return conversations.entrySet().stream()
                .map(conversation -> imported(conversation.getKey(), conversation.getValue()))
                .toList();
    }

    // A conversation that is already a session stays as it is: the new version answered in it, and the old messages
    // would land after the new ones. create, and not findOrCreate, makes this check and the creation one step.
    private Result imported(String conversation, List<Message> messages) {
        try {
            sessions.create(CreateSessionRequest.builder()
                    .id(conversation)
                    .metadata("imported-from", "SPRING_AI_CHAT_MEMORY")
                    .build());
        } catch (SessionAlreadyExistsException alreadyASession) {
            return new Result(conversation, messages.size(), false);
        }
        messages.forEach(message -> sessions.appendMessage(conversation, message));
        return new Result(conversation, messages.size(), true);
    }

    // JdbcChatMemoryRepository keeps no tool calls: a USER or an ASSISTANT message, with its text.
    private static Message message(String type, String content) {
        return switch (type) {
            case "USER" -> new UserMessage(content);
            case "ASSISTANT" -> new AssistantMessage(content);
            default -> throw new IllegalStateException("a " + type + " message is not imported");
        };
    }
}
