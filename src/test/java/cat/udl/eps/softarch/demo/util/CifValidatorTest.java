package cat.udl.eps.softarch.demo.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CifValidatorTest {

    @Test
    void acceptsLetterSevenDigitsAndControlCharacter() {
        assertTrue(CifValidator.isValid("B12345678"));
        assertTrue(CifValidator.isValid("Q1234567J"));
        assertTrue(CifValidator.isValid(" b12345678 "));
    }

    @Test
    void rejectsMalformedValues() {
        assertFalse(CifValidator.isValid(null));
        assertFalse(CifValidator.isValid(""));
        assertFalse(CifValidator.isValid("12345678B"));
        assertFalse(CifValidator.isValid("B1234567"));
        assertFalse(CifValidator.isValid("B123456789"));
        assertFalse(CifValidator.isValid("I12345678"));
        assertFalse(CifValidator.isValid("B1234567K"));
    }

    @Test
    void normalizesTrimmingAndUpperCasing() {
        assertEquals("B12345678", CifValidator.normalize(" b12345678 "));
        assertNull(CifValidator.normalize(null));
    }
}
