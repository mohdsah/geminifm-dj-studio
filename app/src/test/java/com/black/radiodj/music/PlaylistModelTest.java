package com.black.radiodj.music;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;

public class PlaylistModelTest {

    private static AudioTrack t(String prefix, int i) {
        return new AudioTrack(i, "content://" + prefix + "/" + i, prefix + i, "", "", 1000L, 1L);
    }

    @Test
    public void systemPlaylistsAlwaysFirstAndProtected() {
        PlaylistModel m = new PlaylistModel();
        assertEquals(PlaylistModel.DEFAULT_ID, m.playlists().get(0).id);
        assertEquals(PlaylistModel.AUTODJ_ID, m.playlists().get(1).id);
        assertFalse(m.delete(PlaylistModel.DEFAULT_ID));
        assertFalse(m.delete(PlaylistModel.AUTODJ_ID));
        assertFalse(m.rename(PlaylistModel.AUTODJ_ID, "Lain"));
    }

    @Test
    public void namesAreValidated() {
        PlaylistModel m = new PlaylistModel();
        assertNotNull(m.create(" Dusun "));
        assertEquals("Dusun", m.playlists().get(2).name);
        assertNull(m.create("dusun"));
        assertNull(m.create(""));
        assertNull(m.create("autodj"));
        assertNull(m.create(new String(new char[41]).replace('\0', 'x')));
    }

    @Test
    public void tracksDoNotMixBetweenPlaylists() {
        PlaylistModel m = new PlaylistModel();
        String dusun = m.create("Dusun").id;
        String iban = m.create("Iban").id;
        assertTrue(m.add(dusun, t("a", 1)));
        assertFalse(m.add(dusun, t("a", 1)));
        assertTrue(m.add(iban, t("b", 1)));
        assertEquals(1, m.count(dusun));
        assertEquals(1, m.count(iban));
        assertFalse(m.contains(dusun, "content://b/1"));
        assertEquals(0, m.count(PlaylistModel.AUTODJ_ID));
    }

    @Test
    public void moveReordersAndTransferCopiesOrMoves() {
        PlaylistModel m = new PlaylistModel();
        String a = m.create("A").id;
        String b = m.create("B").id;
        m.addAll(a, Arrays.asList(t("s", 1), t("s", 2), t("s", 3)));
        assertTrue(m.move(a, 0, 2));
        assertEquals("content://s/1", m.tracks(a).get(2).uri);
        assertFalse(m.move(a, 0, 9));
        assertTrue(m.transfer(a, b, "content://s/2", false));
        assertEquals(3, m.count(a));
        assertTrue(m.transfer(a, b, "content://s/3", true));
        assertEquals(2, m.count(a));
        assertEquals(2, m.count(b));
    }

    @Test
    public void restoreDropsDuplicatesAndContinuesIds() {
        PlaylistModel m = new PlaylistModel();
        m.restore("pl7", "Melayu", Arrays.asList(t("b", 1), t("b", 1), t("b", 2)));
        assertEquals(2, m.count("pl7"));
        assertEquals("pl8", m.create("Baru").id);
    }

    @Test
    public void deleteRemovesCustomPlaylistOnly() {
        PlaylistModel m = new PlaylistModel();
        String id = m.create("Sementara").id;
        assertTrue(m.delete(id));
        assertNull(m.get(id));
        assertEquals(2, m.playlists().size());
    }
}
