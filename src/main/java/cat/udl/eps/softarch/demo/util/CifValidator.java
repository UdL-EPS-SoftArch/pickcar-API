package cat.udl.eps.softarch.demo.util;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Format check for Spanish company tax identifiers (CIF): an organisation-type letter,
 * seven digits and a control character (digit or letter A-J). Only the format is checked,
 * not the control digit.
 */
public final class CifValidator {

    public static final Pattern CIF_PATTERN = Pattern.compile("^[ABCDEFGHJNPQRSUVW]\\d{7}[0-9A-J]$");

    private CifValidator() {
    }

    /** @return the CIF trimmed and in upper case, or null if it is null. */
    public static String normalize(String cif) {
        return cif == null ? null : cif.trim().toUpperCase(Locale.ROOT);
    }

    /** @return true if the (normalized) CIF has a valid format; false for null or malformed values. */
    public static boolean isValid(String cif) {
        String normalized = normalize(cif);
        return normalized != null && CIF_PATTERN.matcher(normalized).matches();
    }
}
