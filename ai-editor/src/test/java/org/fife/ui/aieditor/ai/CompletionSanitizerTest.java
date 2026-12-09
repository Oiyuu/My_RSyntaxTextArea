/*
 * This library is distributed under a modified BSD license.  See the included
 * LICENSE file for details.
 */
package org.fife.ui.aieditor.ai;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link CompletionSanitizer} 的单元测试。
 *
 * @author Oiyuu
 * @version 0.3.0
 */
class CompletionSanitizerTest {

	@Test
	void testKeepsSingleLine() {
		assertEquals("println();", CompletionSanitizer.sanitize("println();"));
	}

	@Test
	void testDropsCodeFenceAndTakesFirstMeaningfulLine() {
		assertEquals("return value;", CompletionSanitizer.sanitize("```java\nreturn value;\n```"));
	}

	@Test
	void testStripsLabelPrefix() {
		assertEquals("println();", CompletionSanitizer.sanitize("补全：println();"));
	}

	@Test
	void testDropsApology() {
		assertTrue(CompletionSanitizer.sanitize("抱歉，我无法补全这段代码").isEmpty());
	}

	@Test
	void testLimitsLength() {
		StringBuilder builder = new StringBuilder();
		for (int i = 0; i < 200; i++) {
			builder.append('a');
		}
		String result = CompletionSanitizer.sanitize(builder.toString());
		assertEquals(120, result.length(), "超长建议应截断到 120 字符");
	}

	@Test
	void testNullAndEmpty() {
		assertTrue(CompletionSanitizer.sanitize(null).isEmpty());
		assertTrue(CompletionSanitizer.sanitize("   \n  ").isEmpty());
	}
}
