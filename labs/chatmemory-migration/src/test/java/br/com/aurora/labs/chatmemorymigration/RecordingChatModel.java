package br.com.aurora.labs.chatmemorymigration;

import java.util.ArrayList;
import java.util.List;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;

/** A model that answers "Resposta 1", "Resposta 2"... and keeps what each prompt carried, but the system message. */
final class RecordingChatModel implements ChatModel {

    private final List<List<String>> prompts = new ArrayList<>();

    @Override
    public synchronized ChatResponse call(Prompt prompt) {
        prompts.add(prompt.getInstructions().stream()
                .filter(message -> message.getMessageType() != MessageType.SYSTEM)
                .map(RecordingChatModel::line)
                .toList());
        return new ChatResponse(List.of(new Generation(new AssistantMessage("Resposta " + prompts.size()))));
    }

    /** The messages of the last prompt, as "USER: text" and "ASSISTANT: text". */
    synchronized List<String> lastPrompt() {
        return prompts.getLast();
    }

    synchronized void clear() {
        prompts.clear();
    }

    private static String line(Message message) {
        return message.getMessageType() + ": " + message.getText();
    }
}
