package com.black.radiodj.music;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;

public class LibraryModelTest {

    private static AudioTrack t(String name) {
        return new AudioTrack(name.hashCode(), "content://x/" + name, name, "", "", 1000L, 10L);
    }

    @Test
    public void newLibraryIsEmpty() {
        LibraryModel m = new LibraryModel();
        assertEquals(0, m.count(LibraryModel.FOLDER_ALL));
        assertTrue(m.folders().isEmpty());
    }

    @Test
    public void emptyFolderCanBeCreated() {
        LibraryModel m = new LibraryModel();
        LibraryModel.Folder f = m.createFolder("Lagu Dusun");
        assertNotNull(f);
        assertEquals(1, m.folders().size());
        assertEquals(0, m.count(f.id));
    }

    @Test
    public void nameValidation() {
        LibraryModel m = new LibraryModel();
        assertNotNull(m.validateName("", null));
        assertNotNull(m.validateName("   ", null));
        assertNotNull(m.validateName(null, null));
        assertNotNull(m.validateName(new String(new char[41]).replace('\0', 'a'), null));
        assertNull(m.validateName(new String(new char[40]).replace('\0', 'a'), null));
        assertNotNull("aksara kawalan ditolak", m.validateName("a\u0001b", null));
        assertNull("baris baharu dinormalkan menjadi ruang", m.validateName("a\nb", null));
        assertEquals("a b", LibraryModel.normalizeName("a\nb"));
        assertNull(m.validateName("Lagu Murut", null));
    }

    @Test
    public void duplicateNamesAreRejectedCaseInsensitively() {
        LibraryModel m = new LibraryModel();
        assertNotNull(m.createFolder("Lagu Melayu"));
        assertNotNull(m.validateName("lagu melayu", null));
        assertNotNull(m.validateName("  LAGU   MELAYU ", null));
        assertNull(m.createFolder("LAGU MELAYU"));
        assertEquals(1, m.folders().size());
    }

    @Test
    public void namesAreNormalized() {
        LibraryModel m = new LibraryModel();
        LibraryModel.Folder f = m.createFolder("  Lagu   English  ");
        assertEquals("Lagu English", f.name);
    }

    @Test
    public void renameKeepsTracksAndAllowsSameNameForSameFolder() {
        LibraryModel m = new LibraryModel();
        LibraryModel.Folder f = m.createFolder("Lagu Promo");
        m.addTracks(Arrays.asList(t("a"), t("b")), f.id);
        assertTrue(m.renameFolder(f.id, "Promo Radio"));
        assertEquals("Promo Radio", m.folder(f.id).name);
        assertEquals(2, m.count(f.id));
        assertNull("nama sendiri tidak dianggap pendua", m.validateName("Promo Radio", f.id));
        LibraryModel.Folder g = m.createFolder("Lagu Dusun");
        assertFalse("tidak boleh menukar kepada nama folder lain", m.renameFolder(g.id, "promo radio"));
    }

    @Test
    public void tracksGoToChosenFolderAndDuplicatesAreSkipped() {
        LibraryModel m = new LibraryModel();
        LibraryModel.Folder f = m.createFolder("Lagu Dusun");
        assertEquals(2, m.addTracks(Arrays.asList(t("a"), t("b")), f.id));
        assertEquals("lagu sama dilangkau", 1, m.addTracks(Arrays.asList(t("a"), t("c")), LibraryModel.FOLDER_NONE));
        assertEquals(3, m.count(LibraryModel.FOLDER_ALL));
        assertEquals(2, m.count(f.id));
        assertEquals("lagu sedia ada tidak dialihkan oleh tambahan semula", f.id, m.folderIdOf("content://x/a"));
        assertEquals(1, m.count(LibraryModel.FOLDER_NONE));
    }

    @Test
    public void unknownFolderIdFallsBackToNone() {
        LibraryModel m = new LibraryModel();
        m.addTracks(Arrays.asList(t("a")), "f-tidak-wujud");
        assertEquals(LibraryModel.FOLDER_NONE, m.folderIdOf("content://x/a"));
        m.addTracks(Arrays.asList(t("b")), LibraryModel.FOLDER_ALL);
        assertEquals(LibraryModel.FOLDER_NONE, m.folderIdOf("content://x/b"));
    }

    @Test
    public void moveAndRemoveTrack() {
        LibraryModel m = new LibraryModel();
        LibraryModel.Folder f = m.createFolder("Lagu English");
        m.addTracks(Arrays.asList(t("a")), LibraryModel.FOLDER_NONE);
        assertTrue(m.moveTrack("content://x/a", f.id));
        assertEquals(1, m.count(f.id));
        assertFalse(m.moveTrack("content://x/tiada", f.id));
        assertTrue(m.removeTrack("content://x/a"));
        assertEquals(0, m.count(LibraryModel.FOLDER_ALL));
        assertFalse(m.removeTrack("content://x/a"));
    }

    @Test
    public void deletingFolderKeepsItsTracksAsUnfiled() {
        LibraryModel m = new LibraryModel();
        LibraryModel.Folder f = m.createFolder("Lagu Promo");
        m.addTracks(Arrays.asList(t("a"), t("b")), f.id);
        assertTrue(m.deleteFolder(f.id));
        assertNull(m.folder(f.id));
        assertEquals(2, m.count(LibraryModel.FOLDER_ALL));
        assertEquals(2, m.count(LibraryModel.FOLDER_NONE));
        assertFalse(m.deleteFolder(f.id));
    }

    @Test
    public void suggestedFoldersAreAddedOnceAndSkipExisting() {
        LibraryModel m = new LibraryModel();
        m.createFolder("lagu dusun");
        int added = m.addSuggestedFolders();
        assertEquals(LibraryModel.SUGGESTED_FOLDERS.length - 1, added);
        assertEquals(0, m.addSuggestedFolders());
        assertEquals(LibraryModel.SUGGESTED_FOLDERS.length, m.folders().size());
    }

    @Test
    public void filtersAllNoneAndFolder() {
        LibraryModel m = new LibraryModel();
        LibraryModel.Folder f = m.createFolder("Lagu Murut");
        m.addTracks(Arrays.asList(t("a")), f.id);
        m.addTracks(Arrays.asList(t("b")), LibraryModel.FOLDER_NONE);
        assertEquals(2, m.tracksIn(LibraryModel.FOLDER_ALL).size());
        assertEquals("b", m.tracksIn(LibraryModel.FOLDER_NONE).get(0).title);
        assertEquals("a", m.tracksIn(f.id).get(0).title);
    }

    @Test
    public void restoreDropsStaleFolderReferences() {
        LibraryModel m = new LibraryModel();
        List<LibraryModel.Folder> folders = new ArrayList<>();
        folders.add(new LibraryModel.Folder("f1", "Lagu Dusun"));
        java.util.Map<String, String> assign = new HashMap<>();
        assign.put("content://x/a", "f1");
        assign.put("content://x/b", "f-hilang");
        m.restore(folders, Arrays.asList(t("a"), t("b"), t("a")), assign);
        assertEquals("pendua dalam data dibuang", 2, m.count(LibraryModel.FOLDER_ALL));
        assertEquals("f1", m.folderIdOf("content://x/a"));
        assertEquals(LibraryModel.FOLDER_NONE, m.folderIdOf("content://x/b"));
    }
}
