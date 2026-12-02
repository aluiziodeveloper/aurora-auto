package br.com.aurora.shared.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PersonalDataMaskTest {

    private final PersonalDataMask mask = new PersonalDataMask();

    @ParameterizedTest
    @ValueSource(strings = {"123.456.789-09", "12345678909"})
    void masksTheCpfWithOrWithoutPunctuation(String cpf) {
        assertThat(mask.mask("Meu CPF é " + cpf + ".")).isEqualTo("Meu CPF é [CPF].");
    }

    @Test
    void masksTheCnhAfterItsName() {
        assertThat(mask.mask("Minha CNH: 98765432100.")).isEqualTo("Minha CNH: [CNH].");
    }

    @ParameterizedTest
    @ValueSource(strings = {"(11) 98765-4321", "+55 11 98765-4321", "11 3456-7890"})
    void masksThePhone(String phone) {
        assertThat(mask.mask("Ligue no " + phone + ", por favor.")).isEqualTo("Ligue no [telefone], por favor.");
    }

    @Test
    void masksTheEmail() {
        assertThat(mask.mask("Escreva para ana.souza@exemplo.com.br hoje.")).isEqualTo("Escreva para [e-mail] hoje.");
    }

    @Test
    void givesEachPlateAPseudonymAndTakesItBack() {
        String masked = mask.mask("Bati o bra-2e19 no ABC 1234; o BRA2E19 é o meu.");

        assertThat(masked).isEqualTo("Bati o PLACA-1 no PLACA-2; o PLACA-1 é o meu.");
        assertThat(mask.restore("A PLACA-1 bateu na PLACA-2.")).isEqualTo("A BRA2E19 bateu na ABC1234.");
    }

    @Test
    void holdsAPseudonymAtTheEndOfAStreamUntilItEnds() {
        mask.mask("A placa é BRA2E19.");
        PersonalDataMask.Restoring restoring = mask.restoring();

        assertThat(restoring.next("Anotei a ")).isEqualTo("Anotei a ");
        assertThat(restoring.next("PLACA-")).isEmpty();
        assertThat(restoring.next("1")).isEmpty();
        assertThat(restoring.rest()).isEqualTo("BRA2E19");
    }

    @ParameterizedTest
    @ValueSource(strings = {"PLACA-1", "PLACA1", "placa-1"})
    void takesThePlateBackHoweverTheModelWroteThePseudonym(String pseudonym) {
        // qwen3:8b wrote PLACA1 in 17 of 30 answers: the schema asks for a plate without a dash (lesson 06-10).
        mask.mask("A placa é BRA2E19.");

        assertThat(mask.restore("{\"plate\": \"" + pseudonym + "\"}")).isEqualTo("{\"plate\": \"BRA2E19\"}");
    }

    @Test
    void redactsForGoodWhatIsStored() {
        // A stored PLACA-1 would come back, through restore, as the plate of whoever asks next (lesson 09-09).
        assertThat(
                        PersonalDataMask.redact(
                                "Segurada Marina, CPF 123.456.789-09, telefone (11) 98765-4321, placa QRS4T56, Rua das Acácias."))
                .isEqualTo("Segurada Marina, CPF [CPF], telefone [telefone], placa [placa], Rua das Acácias.");
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "apólice AUR-2026-000123",
                "apólice aur 2026 000123",
                "apólice AUR2026000123",
                "no dia 20/11/2026 às 14h30",
                "uma franquia de R$ 2.500,00"
            })
    void leavesThePolicyNumberDatesAndValuesAlone(String text) {
        assertThat(mask.mask(text)).isEqualTo(text);
    }
}
