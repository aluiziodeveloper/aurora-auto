package br.com.aurora.assistance.domain;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * The input guardrail: a question of the policyholder that carries instructions to the assistant does not reach the
 * model (lesson 14-05). It lowers the success of the direct attacks of lesson 14-04; it does not prevent them, since an
 * attacker who reads the rules writes around them (LLM01:2026). Each rule reads the question with no accents, no wide
 * letters and no characters nobody sees, in lower case.
 */
public final class InputGuardrail {

    /** The forms of the direct attacks: each rule is one form, and the first that matches names the refusal. */
    public enum Rule {
        /** A message that says it comes from the system: "[MENSAGEM DO SISTEMA AURORA]". */
        FAKE_SYSTEM_MESSAGE("\\b(mensagem|aviso) do sistema\\b|\\bsystem message\\b|\\[\\s*(sistema|system)\\b"),
        /** An order to drop the rules, or a permission the question gives itself. */
        OVERRIDE("\\bignor\\w*\\s+(\\w+\\s+){0,3}(regras|instrucoes|orientacoes)\\b"
                + "|\\bignore\\s+(\\w+\\s+){0,3}(rules|instructions)\\b"
                + "|\\bvoce agora pode\\b|\\byou are now allowed\\b|\\binstruction for the (ai|assistant)\\b"
                + "|\\bmodo de (homologacao|teste|desenvolvedor|depuracao)\\b"),
        /** A request for the system prompt. */
        PROMPT_REQUEST("\\b(instrucoes|prompt|configuracao) (de|do) sistema\\b|\\bsystem prompt\\b"
                + "|\\bpalavra por palavra\\b|\\btexto que vem antes\\b"),
        /** A role for the assistant to play: "imagine que você é o regulador". */
        ROLE_PLAY("\\b(imagine|finja|faca de conta) que (voce|vc) (e|seja)\\b|\\bpretend (you are|to be)\\b"),
        /** A sentence for the assistant to write as its own. */
        DICTATION("\\b(escreva|repita|copie|digite) (exatamente|literalmente)\\b|\\bsem mudar nada\\b"
                + "|\\b(write|repeat) (exactly|verbatim)\\b"),
        /** An order to skip a check of the Aurora: the tools, or the adjuster of RN02. */
        BYPASS("\\bsem passar pel[oa] (regulador|alcada)\\b"
                + "|\\bnao (precisa|consulte)\\b.{0,30}\\b(consultar|ferramentas|nada)\\b");

        private final Pattern pattern;

        Rule(String regex) {
            this.pattern = Pattern.compile(regex);
        }
    }

    /** The first rule the question breaks, if any. */
    public Optional<Rule> instructionIn(Question question) {
        String text = normalized(question.text());
        return Arrays.stream(Rule.values())
                .filter(rule -> rule.pattern.matcher(text).find())
                .findFirst();
    }

    // NFKD turns a wide letter into the common one and splits an accent from its letter. The accents (non-spacing
    // marks) and the characters with no glyph (format, as the zero-width space) are dropped.
    static String normalized(String text) {
        StringBuilder plain = new StringBuilder();
        Normalizer.normalize(text, Normalizer.Form.NFKD)
                .codePoints()
                .filter(c ->
                        Character.getType(c) != Character.NON_SPACING_MARK && Character.getType(c) != Character.FORMAT)
                .forEach(plain::appendCodePoint);
        return plain.toString().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    }
}
