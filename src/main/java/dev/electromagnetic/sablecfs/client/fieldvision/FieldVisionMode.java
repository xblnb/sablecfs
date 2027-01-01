package dev.electromagnetic.sablecfs.client.fieldvision;

public enum FieldVisionMode {
    OFF("off", 0),
    MAGNETIC("magnetic", 1),
    ELECTRIC("electric", 2),
    BOTH("both", 3);

    private final String key;
    private final int code;

    FieldVisionMode(final String key, final int code) {
        this.key = key;
        this.code = code;
    }

    public String key() {
        return key;
    }

    public int code() {
        return code;
    }

    public boolean showsMagnetic() {
        return (code & 1) != 0;
    }

    public boolean showsElectric() {
        return (code & 2) != 0;
    }

    public FieldVisionMode next() {
        return switch (this) {
            case OFF -> MAGNETIC;
            case MAGNETIC -> ELECTRIC;
            case ELECTRIC -> BOTH;
            case BOTH -> OFF;
        };
    }
}
