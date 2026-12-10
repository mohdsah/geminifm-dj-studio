package com.black.radiodj.streaming;

/** Status enjin streaming. LIVE hanya digunakan apabila transport rangkaian sebenar telah dibuka. */
public enum StreamingStatus {
    OFFLINE("OFFLINE"),
    CONNECTING("CONNECTING"),
    AUTHENTICATING("AUTHENTICATING"),
    SOURCE_CONNECTED("SOURCE CONNECTED"),
    LIVE("LIVE"),
    RECONNECTING("RECONNECTING"),
    ERROR("ERROR"),
    /** Encoder berjalan dan menulis ke fail ujian dalaman. Bukan siaran radio. */
    TEST_FILE("UJIAN FAIL");

    private final String label;

    StreamingStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
