/*
 * This library is distributed under a modified BSD license.  See the included
 * LICENSE file for details.
 */
package org.fife.ui.aieditor.ai;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link MockAiEngine} 的单元测试。
 *
 * 离线引擎是演示与测试的基础，它的输出必须稳定可断言。
 *
 * @author Oiyuu
 * @version 0.3.0
 */
class MockAiEngineTest {

	private final MockAiEngine engine = new MockAiEngine();

	@Test
	void testReviewFindsDebugOutputAndEmptyCatch() {
		String code = "class A {\n\tvoid f() {\n\t\ttry {\n\t\t\tg();\n\t\t} catch (Exception e) {\n\t\t}\n" +
				"\t\tSystem." + "out.println(\"x\");\n\t}\n}";
		List<ReviewFinding> findings = engine.review(code);
		assertEquals(2, findings.size(), "应同时检出空 catch 与调试输出");
		assertEquals(5, findings.get(0).getLine());
		assertEquals(ReviewFinding.Severity.ERROR, findings.get(0).getSeverity());
		assertTrue(findings.get(1).getMessage().contains("调试输出"));
	}

	@Test
	void testReviewFindsTodoAndLongLine() {
		StringBuilder longLine = new StringBuilder("String value = \"");
		for (int i = 0; i < 120; i++) {
			longLine.append('a');
		}
		longLine.append("\";");
		String code = "// TODO: 补充\n" + longLine;
		List<ReviewFinding> findings = engine.review(code);
		assertEquals(2, findings.size());
		assertEquals(ReviewFinding.Severity.INFO, findings.get(0).getSeverity());
	}

	@Test
	void testReviewOnCleanCodeReturnsEmpty() {
		assertTrue(engine.review("class A {\n\tint f() {\n\t\treturn 1;\n\t}\n}").isEmpty());
	}

	@Test
	void testCompleteMatchesKnownPrefix() {
		assertEquals("println();", engine.complete("System.out."));
		assertEquals(" n; i++) {", engine.complete("for (int i = 0; i <"));
		assertTrue(engine.complete("int x = 1;").isEmpty());
	}

	@Test
	void testChunksReconstructOriginalText() {
		String text = "这段回答用于验证流式分片能够无损拼接。";
		StringBuilder builder = new StringBuilder();
		for (String chunk : engine.chunks(text)) {
			builder.append(chunk);
		}
		assertEquals(text, builder.toString());
		assertTrue(engine.chunks("").isEmpty());
	}
}
