package com.black.radiodj.request;

/** Satu request pendengar yang diterima daripada Worker. */
public final class RemoteRequest {

    public final long id;
    public final String songId;
    /** "next" = selepas lagu semasa; "now" = tukar serta-merta. */
    public final String mode;
    public final String title;
    public final String artist;

    public RemoteRequest(long id, String songId, String mode, String title, String artist) {
        this.id = id;
        this.songId = songId == null ? "" : songId;
        this.mode = mode == null ? "next" : mode;
        this.title = title == null ? "" : title;
        this.artist = artist == null ? "" : artist;
    }

    public boolean wantsNow() {
        return "now".equals(mode);
    }
}
