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
 * {@link ReviewResponseParser} 的单元测试。
 *
 * @author Oiyuu
 * @version 0.3.0
 */
class ReviewResponseParserTest {

	@Test
	void testParsesPlainJson() {
		String raw = "{\"findings\":[{\"line\":3,\"severity\":\"ERROR\"," +
				"\"message\":\"空 catch\",\"suggestion\":\"记录日志\"}]}";
		List<ReviewFinding> findings = ReviewResponseParser.parse(raw, 10);
		assertEquals(1, findings.size());
		assertEquals(3, findings.get(0).getLine());
		assertEquals(ReviewFinding.Severity.ERROR, findings.get(0).getSeverity());
	}

	@Test
	void testParsesJsonWrappedInFenceAndChatter() {
		String raw = "好的，以下是审查结果：\n```json\n{\"findings\":[{\"line\":2," +
				"\"severity\":\"WARNING\",\"message\":\"调试输出\"}]}\n```\n希望有帮助。";
		List<ReviewFinding> findings = ReviewResponseParser.parse(raw, 10);
		assertEquals(1, findings.size());
		assertEquals(2, findings.get(0).getLine());
	}

	@Test
	void testDropsOutOfRangeLine() {
		String raw = "{\"findings\":[{\"line\":99,\"message\":\"越界\"}]}";
		assertTrue(ReviewResponseParser.parse(raw, 10).isEmpty());
	}

	@Test
	void testDropsEntryWithoutMessage() {
		String raw = "{\"findings\":[{\"line\":1}]}";
		assertTrue(ReviewResponseParser.parse(raw, 10).isEmpty());
	}

	@Test
	void testMalformedTextReturnsEmpty() {
		assertTrue(ReviewResponseParser.parse("模型今天不想输出 JSON", 10).isEmpty());
		assertTrue(ReviewResponseParser.parse(null, 10).isEmpty());
	}
}
