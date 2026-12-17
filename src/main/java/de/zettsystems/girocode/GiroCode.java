package de.zettsystems.girocode;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * A SEPA credit transfer that banking apps read from a QR code, following EPC069-12 (version 002).
 *
 * <p>The constructor only tidies the values up: IBAN and BIC lose their spaces and become upper case, line breaks and
 * repeated spaces in the texts become one space. Call {@link #problems()} to find out whether the transfer is valid;
 * {@link #payload()} then delivers the text to encode. Nothing is ever shortened silently.
 *
 * <p>The QR code itself has to be created with error correction level M and the payload encoded as UTF-8.
 *
 * @param beneficiary account holder, at most 70 characters
 * @param iban        IBAN of the beneficiary, spaces allowed
 * @param bic         BIC of the beneficiary's bank, empty if not needed (it is optional within the EEA)
 * @param amount      amount in euros from 0.01 to 999999999.99 with at most two decimals
 * @param remittance  unstructured remittance information, at most 140 characters, may be empty
 */
public record GiroCode(String beneficiary, String iban, String bic, BigDecimal amount, String remittance) {
    private static final int MAX_BENEFICIARY_LENGTH = 70;
    private static final int MAX_REMITTANCE_LENGTH = 140;
    private static final int MAX_PAYLOAD_BYTES = 331;
    private static final BigDecimal MIN_AMOUNT = new BigDecimal("0.01");
    private static final BigDecimal MAX_AMOUNT = new BigDecimal("999999999.99");

    private static final Pattern BLANKS = Pattern.compile("[\\s\\p{Z}\\p{Cntrl}]+");
    private static final Pattern IBAN_FORMAT = Pattern.compile("[A-Z]{2}\\d{2}[A-Z0-9]{11,30}");
    private static final Pattern BIC_FORMAT = Pattern.compile("[A-Z0-9]{4}[A-Z]{2}[A-Z0-9]{2}([A-Z0-9]{3})?");

    /** Reasons why a transfer cannot be encoded. */
    public enum Problem {
        /** No beneficiary given. */
        BENEFICIARY_MISSING,
        /** More than 70 characters. */
        BENEFICIARY_TOO_LONG,
        /** Missing, malformed or wrong check digits. */
        IBAN_INVALID,
        /** Given but malformed. */
        BIC_INVALID,
        /** Outside 0.01 to 999999999.99 or more than two decimals. */
        AMOUNT_INVALID,
        /** More than 140 characters. */
        REMITTANCE_TOO_LONG,
        /** Every field is fine, but together they exceed 331 bytes. Happens with many non-ASCII characters. */
        PAYLOAD_TOO_LONG
    }

    /** Tidies the values up, see the class description. */
    public GiroCode {
        beneficiary = singleLine(beneficiary);
        iban = compact(iban);
        bic = compact(bic);
        Objects.requireNonNull(amount, "amount");
        remittance = singleLine(remittance);
    }

    /**
     * Checks the transfer against the rules of EPC069-12.
     *
     * @return all problems found, empty if the transfer is valid
     */
    public Set<Problem> problems() {
        Set<Problem> problems = EnumSet.noneOf(Problem.class);
        addIf(beneficiary.isEmpty(), Problem.BENEFICIARY_MISSING, problems);
        addIf(length(beneficiary) > MAX_BENEFICIARY_LENGTH, Problem.BENEFICIARY_TOO_LONG, problems);
        addIf(!isIban(iban), Problem.IBAN_INVALID, problems);
        addIf(!bic.isEmpty() && !BIC_FORMAT.matcher(bic).matches(), Problem.BIC_INVALID, problems);
        addIf(!isPayable(amount), Problem.AMOUNT_INVALID, problems);
        addIf(length(remittance) > MAX_REMITTANCE_LENGTH, Problem.REMITTANCE_TOO_LONG, problems);
        if (problems.isEmpty()) {
            addIf(encode().getBytes(StandardCharsets.UTF_8).length > MAX_PAYLOAD_BYTES, Problem.PAYLOAD_TOO_LONG, problems);
        }
        return Collections.unmodifiableSet(problems);
    }

    /**
     * Returns the text to encode as QR code.
     *
     * @return the payload, at most 331 bytes in UTF-8
     * @throws IllegalStateException if there are {@link #problems()}
     */
    public String payload() {
        Set<Problem> problems = problems();
        if (!problems.isEmpty()) {
            throw new IllegalStateException("Not a valid SEPA credit transfer: " + problems);
        }
        return encode();
    }

    /** Twelve fields separated by line feeds; empty ones at the end are left out. */
    private String encode() {
        String transfer = String.join("\n",
                "BCD", // service tag
                "002", // version
                "1", // character set UTF-8
                "SCT", // SEPA credit transfer
                bic,
                beneficiary,
                iban,
                "EUR" + amount.setScale(2, RoundingMode.UNNECESSARY).toPlainString());
        // Purpose code and structured remittance information stay empty.
        return remittance.isEmpty() ? transfer : transfer + "\n\n\n" + remittance;
    }

    private static void addIf(boolean found, Problem problem, Set<Problem> problems) {
        if (found) {
            problems.add(problem);
        }
    }

    private static boolean isPayable(BigDecimal amount) {
        return amount.compareTo(MIN_AMOUNT) >= 0 && amount.compareTo(MAX_AMOUNT) <= 0
                && amount.stripTrailingZeros().scale() <= 2;
    }

    private static boolean isIban(String iban) {
        return IBAN_FORMAT.matcher(iban).matches() && hasValidCheckDigits(iban);
    }

    /** ISO 7064 MOD 97-10: letters count as 10 to 35, the first four characters move to the end. */
    private static boolean hasValidCheckDigits(String iban) {
        String rearranged = iban.substring(4) + iban.substring(0, 4);
        int remainder = 0;
        for (int i = 0; i < rearranged.length(); i++) {
            int value = Character.digit(rearranged.charAt(i), Character.MAX_RADIX);
            remainder = (remainder * (value < 10 ? 10 : 100) + value) % 97;
        }
        return remainder == 1;
    }

    private static String singleLine(String value) {
        return BLANKS.matcher(value).replaceAll(" ").trim();
    }

    private static String compact(String value) {
        return BLANKS.matcher(value).replaceAll("").toUpperCase(Locale.ROOT);
    }

    private static int length(String value) {
        return value.codePointCount(0, value.length());
    }
}
