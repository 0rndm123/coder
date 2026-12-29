package pt.nm.codereader;

import org.junit.Test;
import static org.junit.Assert.*;

public class BarcodeChecksTest {
    @Test public void acceptsValidEan13() {
        assertTrue(BarcodeChecks.validGtin("4006381333931", 13));
        assertTrue(BarcodeChecks.validGtin("07613421005047", 14));
    }

    @Test public void acceptsValidEan8AndUpca() {
        assertTrue(BarcodeChecks.validGtin("96385074", 8));
        assertTrue(BarcodeChecks.validGtin("036000291452", 12));
    }

    @Test public void rejectsWrongCheckDigitAndMalformedPayloads() {
        assertFalse(BarcodeChecks.validGtin("4006381333932", 13));
        assertFalse(BarcodeChecks.validGtin("96385075", 8));
        assertFalse(BarcodeChecks.validGtin("40063813339A1", 13));
        assertFalse(BarcodeChecks.validGtin(" 4006381333931", 13));
        assertFalse(BarcodeChecks.validGtin("", 13));
        assertFalse(BarcodeChecks.validGtin(null, 13));
    }

    @Test public void preservesLeadingZeros() {
        assertTrue(BarcodeChecks.validGtin("036000291452", 12));
        assertFalse(BarcodeChecks.validGtin("36000291452", 12));
    }
}
