package br.com.aurora.labs.chatmemorymigration;

import java.util.List;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.session.SessionService;
import org.springframework.ai.session.advisor.SessionAdvisors;
import org.springframework.ai.session.compaction.TurnCountTrigger;
import org.springframework.ai.session.compaction.WindowCompactionStrategy;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Asks one question in a conversation, against the Ollama in the compose, and prints the answer:
 *
 * <pre>./mvnw -q -ntp -pl labs/chatmemory-migration spring-boot:run \
 *     -Dspring-boot.run.arguments="--conversation=c1 --question='...'"</pre>
 */
@SpringBootApplication
public class ChatMemoryMigrationLabApplication {

    public static void main(String[] args) {
        SpringApplication.run(ChatMemoryMigrationLabApplication.class, args);
    }

    // Six messages were three turns: past three turns, the view keeps the last three. The log keeps every message.
    @Bean
    Assistant assistant(ChatClient.Builder builder, SessionService sessions) {
        return new Assistant(
                builder,
                SessionAdvisors.builder(sessions)
                        .compaction(
                                new TurnCountTrigger(3),
                                WindowCompactionStrategy.builder().lastTurns(3).build()));
    }

    @Bean
    ChatMemoryImport chatMemoryImport(JdbcTemplate jdbc, SessionService sessions) {
        return new ChatMemoryImport(jdbc, sessions);
    }

    // Before the first question: a conversation asked in before its import stays out of it.
    @Bean
    @Order(1)
    ApplicationRunner importOldConversations(ChatMemoryImport chatMemoryImport) {
        return args -> chatMemoryImport
                .run()
                .forEach(result -> System.out.printf(
                        "import %s: %d messages, %s%n",
                        result.conversation(),
                        result.messages(),
                        result.imported() ? "imported" : "already a session, left out"));
    }

    @Bean
    @Order(2)
    ApplicationRunner askOne(Assistant assistant) {
        return args -> {
            List<String> conversation = args.getOptionValues("conversation");
            List<String> question = args.getOptionValues("question");
            if (conversation == null || question == null) {
                return;
            }
            System.out.printf(
                    "> %s%n%s%n", question.getFirst(), assistant.ask(conversation.getFirst(), question.getFirst()));
        };
    }
}
