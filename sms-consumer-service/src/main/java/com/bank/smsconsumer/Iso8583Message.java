package com.bank.smsconsumer;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;

public class Iso8583Message {

    private String mti;
    private final Map<Integer, String> fields = new TreeMap<>();

    public Iso8583Message(String mti) {
        this.mti = mti;
    }

    public String getMti() {
        return mti;
    }

    public void setMti(String mti) {
        this.mti = mti;
    }

    public void setField(int fieldNum, String value) {
        if (value != null) {
            fields.put(fieldNum, value);
        }
    }

    public String getField(int fieldNum) {
        return fields.get(fieldNum);
    }

    public Map<Integer, String> getAllFields() {
        return new LinkedHashMap<>(fields);
    }

    /**
     * Packs MTI + 32-char Hex Secondary-Aware Bitmap + Pipe-Delimited Field Values
     * (Clear, human-readable wire format for TCP debugging and UAT logging)
     */
    public String pack() {
        long highBits = 0L; // Fields 1..64
        long lowBits = 0L;  // Fields 65..128
        boolean hasSecondary = false;

        for (int field : fields.keySet()) {
            if (field > 64) {
                hasSecondary = true;
                lowBits |= (1L << (128 - field));
            } else if (field > 1) {
                highBits |= (1L << (64 - field));
            }
        }
        if (hasSecondary) {
            highBits |= (1L << 63); // Bit 1 indicates Secondary Bitmap presence
        }

        String bitmapHex = String.format("%016X", highBits)
                + (hasSecondary ? String.format("%016X", lowBits) : "");

        StringBuilder sb = new StringBuilder();
        sb.append(mti).append("|").append(bitmapHex);
        for (Map.Entry<Integer, String> entry : fields.entrySet()) {
            sb.append("|DE").append(entry.getKey()).append("=").append(entry.getValue());
        }
        return sb.toString();
    }

    public static Iso8583Message unpack(String rawWire) {
        String[] parts = rawWire.trim().split("\\|");
        if (parts.length < 2) {
            throw new IllegalArgumentException("Invalid ISO 8583 wire frame: " + rawWire);
        }
        Iso8583Message msg = new Iso8583Message(parts[0]);
        for (int i = 2; i < parts.length; i++) {
            String token = parts[i];
            if (token.startsWith("DE") && token.contains("=")) {
                int eqIdx = token.indexOf('=');
                int fieldNum = Integer.parseInt(token.substring(2, eqIdx));
                String val = token.substring(eqIdx + 1);
                msg.setField(fieldNum, val);
            }
        }
        return msg;
    }
}
