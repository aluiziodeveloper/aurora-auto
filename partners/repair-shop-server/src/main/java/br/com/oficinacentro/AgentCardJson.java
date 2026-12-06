package br.com.oficinacentro;

import com.google.protobuf.util.JsonFormat;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.a2aproject.sdk.grpc.utils.ProtoUtils;
import org.a2aproject.sdk.spec.AgentCard;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.HttpOutputMessage;
import org.springframework.http.MediaType;
import org.springframework.http.converter.AbstractHttpMessageConverter;
import org.springframework.http.converter.HttpMessageNotReadableException;

/**
 * The card in the JSON of the protocol, the way the SDK writes and reads it (lesson 15-14). The community controller
 * returns the card to Spring, whose Jackson writes the scopes of a security requirement as a bare list and a security
 * scheme with no name of its kind; the client of the SDK 1.4.0 refuses that card. Asked before Jackson, for the card
 * only.
 */
final class AgentCardJson extends AbstractHttpMessageConverter<AgentCard> {

    AgentCardJson() {
        super(StandardCharsets.UTF_8, MediaType.APPLICATION_JSON);
    }

    @Override
    protected boolean supports(Class<?> type) {
        return AgentCard.class.isAssignableFrom(type);
    }

    @Override
    protected AgentCard readInternal(Class<? extends AgentCard> type, HttpInputMessage input) {
        throw new HttpMessageNotReadableException("The shop does not read cards", input);
    }

    @Override
    protected void writeInternal(AgentCard card, HttpOutputMessage output) throws IOException {
        output.getBody()
                .write(JsonFormat.printer()
                        .print(ProtoUtils.ToProto.agentCard(card))
                        .getBytes(StandardCharsets.UTF_8));
    }
}
