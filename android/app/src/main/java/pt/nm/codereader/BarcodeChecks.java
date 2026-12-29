package pt.nm.codereader;

/** Pure Java, deterministic checks for numeric retail barcode payloads. */
public final class BarcodeChecks {
    private BarcodeChecks() {}

    /**
     * Validate the GS1 Mod-10 check digit for EAN-8, EAN-13 or UPC-A.
     * Raw values are kept as strings, preserving leading zeros.
     */
    public static boolean validGtin(String code, int expectedLength) {
        if (code == null || code.length() != expectedLength) return false;
        int sum = 0;
        for (int i = code.length() - 2, position = 0; i >= 0; i--, position++) {
            char digit = code.charAt(i);
            if (digit < '0' || digit > '9') return false;
            sum += (digit - '0') * ((position & 1) == 0 ? 3 : 1);
        }
        char check = code.charAt(code.length() - 1);
        if (check < '0' || check > '9') return false;
        return (10 - sum % 10) % 10 == check - '0';
    }
}
