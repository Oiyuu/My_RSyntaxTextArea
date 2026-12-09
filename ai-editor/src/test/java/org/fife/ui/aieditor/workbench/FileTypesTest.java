/*
 * This library is distributed under a modified BSD license.  See the included
 * LICENSE file for details.
 */
package org.fife.ui.aieditor.workbench;

import org.fife.ui.rsyntaxtextarea.SyntaxConstants;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link FileTypes} 的单元测试。
 *
 * @author Oiyuu
 * @version 0.3.0
 */
class FileTypesTest {

	@TempDir
	Path tempDir;

	@Test
	void testJavaMapping() {
		assertEquals(SyntaxConstants.SYNTAX_STYLE_JAVA, FileTypes.styleOf("Main.java"));
		assertEquals(SyntaxConstants.SYNTAX_STYLE_MARKDOWN, FileTypes.styleOf("README.MD"));
		assertEquals(SyntaxConstants.SYNTAX_STYLE_CPLUSPLUS, FileTypes.styleOf("a.cpp"));
	}

	@Test
	void testUnknownExtensionFallsBackToPlainText() {
		assertEquals(SyntaxConstants.SYNTAX_STYLE_NONE, FileTypes.styleOf("data.xyz"));
		assertEquals(SyntaxConstants.SYNTAX_STYLE_NONE, FileTypes.styleOf((String) null));
	}

	@Test
	void testSpecialFileNames() {
		assertEquals(SyntaxConstants.SYNTAX_STYLE_DOCKERFILE, FileTypes.styleOf("Dockerfile"));
		assertEquals(SyntaxConstants.SYNTAX_STYLE_MAKEFILE, FileTypes.styleOf("Makefile"));
	}

	@Test
	void testIsTextFile() throws IOException {
		File java = Files.write(tempDir.resolve("A.java"),
				"class A {}".getBytes(StandardCharsets.UTF_8)).toFile();
		File binary = Files.write(tempDir.resolve("a.bin"), new byte[] {0, 1, 2}).toFile();
		assertTrue(FileTypes.isTextFile(java));
		assertFalse(FileTypes.isTextFile(binary));
		assertFalse(FileTypes.isTextFile(tempDir.toFile()), "目录不算文本文件");
	}
}
