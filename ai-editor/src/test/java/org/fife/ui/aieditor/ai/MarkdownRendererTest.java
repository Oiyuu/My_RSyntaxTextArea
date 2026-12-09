/*
 * This library is distributed under a modified BSD license.  See the included
 * LICENSE file for details.
 */
package org.fife.ui.aieditor.ai;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link MarkdownRenderer} 的单元测试。
 *
 * @author Oiyuu
 * @version 0.3.0
 */
class MarkdownRendererTest {

	@Test
	void testEscapesRawHtml() {
		String html = MarkdownRenderer.toHtml("<script>alert(1)</script>");
		assertFalse(html.contains("<script>"), "不得输出可执行的 script 标签");
		assertTrue(html.contains("&lt;script&gt;"), "尖括号应被转义");
	}

	@Test
	void testRendersCodeFence() {
		String html = MarkdownRenderer.toHtml("说明：\n```\nif (a < b) {}\n```");
		assertTrue(html.contains("<pre>"), "围栏代码块应转为 pre");
		assertTrue(html.contains("a &lt; b"), "代码块内的尖括号同样需要转义");
	}

	@Test
	void testRendersInlineCodeAndBold() {
		String html = MarkdownRenderer.toHtml("调用 `read()` 方法，**务必关闭流**。");
		assertTrue(html.contains("<code>read()</code>"));
		assertTrue(html.contains("<b>务必关闭流</b>"));
	}

	@Test
	void testRendersUnorderedList() {
		String html = MarkdownRenderer.toHtml("- 第一项\n- 第二项");
		assertTrue(html.contains("•"));
		assertTrue(html.contains("第一项"));
	}

	@Test
	void testNullInput() {
		assertTrue(MarkdownRenderer.toHtml(null).isEmpty());
	}
}
