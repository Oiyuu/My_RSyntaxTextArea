/*
 * This library is distributed under a modified BSD license.  See the included
 * LICENSE file for details.
 */
package org.fife.ui.aieditor.prefs;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link PreferencesStore} 与 {@link EditorPreferences} 的单元测试。
 *
 * @author Oiyuu
 * @version 0.3.0
 */
class PreferencesStoreTest {

	@TempDir
	Path tempDir;

	@Test
	void testRoundTrip() {
		Path path = tempDir.resolve("prefs.json");
		PreferencesStore store = new PreferencesStore(path);
		EditorPreferences prefs = new EditorPreferences();
		prefs.setThemeName("monokai");
		prefs.setFontSize(16);
		prefs.setLineWrap(true);
		prefs.setAiSidebarVisible(false);

		store.save(prefs);
		EditorPreferences loaded = store.load();

		assertEquals("monokai", loaded.getThemeName());
		assertEquals(16, loaded.getFontSize());
		assertTrue(loaded.isLineWrap());
		assertFalse(loaded.isAiSidebarVisible());
	}

	@Test
	void testMissingFileReturnsDefaults() {
		PreferencesStore store = new PreferencesStore(tempDir.resolve("absent.json"));
		assertEquals(EditorPreferences.DEFAULT_THEME, store.load().getThemeName());
	}

	@Test
	void testCorruptedFileFallsBackAndBacksUp() throws IOException {
		Path path = tempDir.resolve("prefs.json");
		Files.write(path, "这不是 JSON".getBytes(StandardCharsets.UTF_8));
		PreferencesStore store = new PreferencesStore(path);

		EditorPreferences loaded = store.load();

		assertEquals(EditorPreferences.DEFAULT_THEME, loaded.getThemeName());
		assertTrue(Files.exists(tempDir.resolve("prefs.json.broken")), "损坏文件应被备份");
	}

	@Test
	void testNormalizeClampsIllegalValues() {
		EditorPreferences prefs = new EditorPreferences();
		prefs.setFontSize(1);
		prefs.setTabSize(0);
		prefs.setWindowWidth(10);
		prefs.setThemeName("  ");

		prefs.normalize();

		assertEquals(EditorPreferences.MIN_FONT_SIZE, prefs.getFontSize());
		assertEquals(2, prefs.getTabSize());
		assertEquals(900, prefs.getWindowWidth());
		assertEquals(EditorPreferences.DEFAULT_THEME, prefs.getThemeName());
	}
}
