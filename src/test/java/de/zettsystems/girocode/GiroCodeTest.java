package de.zettsystems.girocode;

import de.zettsystems.girocode.GiroCode.Problem;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

class GiroCodeTest {
    private static final String NAME = "Max Mustermann";
    private static final String IBAN = "DE89370400440532013000";
    private static final String BIC = "COBADEFFXXX";
    private static final BigDecimal AMOUNT = new BigDecimal("10.00");

    @Test
    void payloadFollowsTheEpcFieldOrder() {
        GiroCode giroCode = new GiroCode(NAME, IBAN, BIC, new BigDecimal("714"), "Invoice 123");

        assertThat(giroCode.problems()).isEmpty();
        assertThat(giroCode.payload().split("\n", -1)).containsExactly(
                "BCD", "002", "1", "SCT", BIC, NAME, IBAN, "EUR714.00", "", "", "Invoice 123");
    }

    @Test
    void emptyFieldsAtTheEndAreLeftOut() {
        assertThat(new GiroCode(NAME, IBAN, "", AMOUNT, " ").payload())
                .isEqualTo("BCD\n002\n1\nSCT\n\n" + NAME + "\n" + IBAN + "\nEUR10.00");
    }

    @Test
    void valuesAreTidiedUp() {
        GiroCode giroCode = new GiroCode(" Jörg\n Müßig ", "de89 3704\u00a00044 0532 0130 00", "cobade ffxxx", AMOUNT,
                "Invoice\r\n\t123\u2028");

        assertThat(giroCode).isEqualTo(new GiroCode("Jörg Müßig", IBAN, BIC, AMOUNT, "Invoice 123"));
        assertThat(giroCode.iban()).isEqualTo(IBAN);
        assertThat(giroCode.beneficiary()).isEqualTo("Jörg Müßig");
    }

    @Test
    void everyProblemIsReportedAtOnce() {
        GiroCode giroCode = new GiroCode(" ", "", "X", BigDecimal.ZERO, "x".repeat(141));

        assertThat(giroCode.problems()).containsExactly(Problem.BENEFICIARY_MISSING, Problem.IBAN_INVALID,
                Problem.BIC_INVALID, Problem.AMOUNT_INVALID, Problem.REMITTANCE_TOO_LONG);
        assertThatIllegalStateException().isThrownBy(giroCode::payload).withMessageContaining("IBAN_INVALID");
    }

    @Test
    void textsMayUseTheirFullLengthCountedInCharacters() {
        assertThat(problems("😀".repeat(34) + "x".repeat(36), "")).isEmpty();
        assertThat(problems("x".repeat(70), "x".repeat(140))).isEmpty();
        assertThat(problems("x".repeat(71), "")).containsExactly(Problem.BENEFICIARY_TOO_LONG);
        assertThat(problems(NAME, "x".repeat(141))).containsExactly(Problem.REMITTANCE_TOO_LONG);
    }

    @Test
    void payloadMayFillThe331BytesExactly() {
        // The payload takes 201 bytes without the remittance information, so 130 bytes are left.
        GiroCode giroCode = new GiroCode("ä".repeat(70), IBAN, BIC, AMOUNT, "ö".repeat(65));

        assertThat(giroCode.problems()).isEmpty();
        assertThat(giroCode.payload().getBytes(StandardCharsets.UTF_8)).hasSize(331);
        assertThat(problems("ä".repeat(70), "ö".repeat(65) + "x")).containsExactly(Problem.PAYLOAD_TOO_LONG);
    }

    @ParameterizedTest
    @ValueSource(strings = {"AT611904300234573201", "GB29NWBK60161331926819", "NO9386011117947",
            "MT84MALT011000012345MTLCAST001S"})
    void ibansOfOtherCountriesAreValid(String iban) {
        assertThat(new GiroCode(NAME, iban, "", AMOUNT, "").problems()).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"DE88370400440532013000", "DE89370400440532013001", "DE8937040044053201300", "89370400440532013000",
            "DE89-3704-0044-0532-0130-00", "NOT AN IBAN"})
    void ibanWithTypoIsRejected(String iban) {
        assertThat(new GiroCode(NAME, iban, "", AMOUNT, "").problems()).containsExactly(Problem.IBAN_INVALID);
    }

    @ParameterizedTest
    @ValueSource(strings = {"COBADEFF", "COBADEFFXXX"})
    void bicHasEightOrElevenCharacters(String bic) {
        assertThat(new GiroCode(NAME, IBAN, bic, AMOUNT, "").problems()).isEmpty();
        assertThat(new GiroCode(NAME, IBAN, bic + "X", AMOUNT, "").problems()).containsExactly(Problem.BIC_INVALID);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0.01", "999999999.99", "1E+3", "5.1000"})
    void amountWithinTheLimitsIsAccepted(String amount) {
        assertThat(new GiroCode(NAME, IBAN, BIC, new BigDecimal(amount), "").problems()).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "0.009", "1000000000", "12.345"})
    void otherAmountIsRejected(String amount) {
        assertThat(new GiroCode(NAME, IBAN, BIC, new BigDecimal(amount), "").problems())
                .containsExactly(Problem.AMOUNT_INVALID);
    }

    private static Set<Problem> problems(String beneficiary, String remittance) {
        return new GiroCode(beneficiary, IBAN, BIC, AMOUNT, remittance).problems();
    }
}
