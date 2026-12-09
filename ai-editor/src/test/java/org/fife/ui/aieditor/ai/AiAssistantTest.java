/*
 * This library is distributed under a modified BSD license.  See the included
 * LICENSE file for details.
 */
package org.fife.ui.aieditor.ai;

import org.fife.ui.aieditor.config.AiConfig;
import org.fife.ui.aieditor.config.AiConfigStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link AiAssistant} 的单元测试，重点覆盖「未配置密钥时走离线引擎」这条分支。
 *
 * @author Oiyuu
 * @version 0.3.0
 */
class AiAssistantTest {

	@TempDir
	Path tempDir;

	@Test
	void testLanguageNameMapping() {
		assertEquals("Java", AiAssistant.languageName("text/java"));
		assertEquals("C++", AiAssistant.languageName("text/cpp"));
		assertEquals("JavaScript", AiAssistant.languageName("text/javascript"));
		assertEquals("纯文本", AiAssistant.languageName("text/plain"));
		assertEquals("纯文本", AiAssistant.languageName(null));
	}

	@Test
	void testReviewFallsBackToMockWithoutApiKey() throws Exception {
		AiAssistant assistant = createAssistant();
		assertFalse(assistant.isConfigured());

		String code = "class A {\n\tvoid f() {\n\t\tSystem." +
				"out.println(1);\n\t}\n}";
		List<ReviewFinding> findings = assistant.review(code, "text/java").get(5, TimeUnit.SECONDS);

		assertEquals(1, findings.size());
		assertEquals(3, findings.get(0).getLine());
	}

	@Test
	void testCompleteFallsBackToMock() throws Exception {
		AiAssistant assistant = createAssistant();
		String suggestion = assistant.complete("System.out.", "", "text/java").get(5, TimeUnit.SECONDS);
		assertEquals("println();", suggestion);
	}

	@Test
	void testExplainFallsBackToMock() throws Exception {
		AiAssistant assistant = createAssistant();
		String explanation = assistant.explain("for (int i = 0; i < n; i++)", "text/java")
				.get(5, TimeUnit.SECONDS);
		assertTrue(explanation.contains("for"));
	}

	/**
	 * 创建一个未配置密钥的助手。
	 *
	 * @return 助手实例
	 */
	private AiAssistant createAssistant() {
		AiConfig config = new AiConfig();
		config.setApiKey("");
		return new AiAssistant(config, new AiConfigStore(tempDir.resolve("config.json")));
	}
}
