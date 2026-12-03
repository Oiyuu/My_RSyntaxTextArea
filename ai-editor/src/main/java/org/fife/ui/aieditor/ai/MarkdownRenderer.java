/*
 * This library is distributed under a modified BSD license.  See the included
 * LICENSE file for details.
 */
package org.fife.ui.aieditor.ai;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 极简 Markdown 到 HTML 的转换器，用于对话侧栏与悬浮提示。
 *
 * <p>引入完整的 Markdown 库会带来数百 KB 依赖，而这里只需要处理模型回答中
 * 最常见的几种标记：段落、无序列表、标题、粗体、行内代码与围栏代码块。
 * 自己写三十行比引一个库更划算。</p>
 *
 * <p><strong>安全约束：</strong>所有输入先做 HTML 转义再拼接标签。
 * 模型输出属于不可信内容，未转义的 {@code <script>} 会被 Swing 的 HTML 解析器
 * 当作标签处理，轻则排版错乱，重则触发意外的资源加载。</p>
 *
 * @author Oiyuu
 * @version 0.3.0
 */
public final class MarkdownRenderer {

	private static final Pattern INLINE_CODE = Pattern.compile("`([^`]+)`");
	private static final Pattern BOLD = Pattern.compile("\\*\\*([^*]+)\\*\\*");

	/**
	 * 工具类不允许被实例化。
	 */
	private MarkdownRenderer() {
	}

	/**
	 * 把 Markdown 文本转换为 HTML 片段。
	 *
	 * @param markdown Markdown 文本，可为 {@code null}
	 * @return HTML 片段，永不为 {@code null}
	 */
	public static String toHtml(String markdown) {
		if (markdown == null || markdown.isEmpty()) {
			return "";
		}
		String[] lines = markdown.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1);
		StringBuilder html = new StringBuilder();
		List<String> codeBuffer = null;
		for (String line : lines) {
			if (line.trim().startsWith("```")) {
				if (codeBuffer == null) {
					codeBuffer = new ArrayList<>();
				}
				else {
					html.append("<pre>").append(escapeHtml(String.join("\n", codeBuffer))).append("</pre>");
					codeBuffer = null;
				}
				continue;
			}
			if (codeBuffer != null) {
				codeBuffer.add(line);
				continue;
			}
			html.append(renderLine(line));
		}
		if (codeBuffer != null) {
			html.append("<pre>").append(escapeHtml(String.join("\n", codeBuffer))).append("</pre>");
		}
		return html.toString();
	}

	/**
	 * 转换单行内容。
	 *
	 * @param line 原始行
	 * @return HTML 片段
	 */
	private static String renderLine(String line) {
		String trimmed = line.trim();
		if (trimmed.isEmpty()) {
			return "<br>";
		}
		if (trimmed.startsWith("### ")) {
			return "<p><b>" + inline(trimmed.substring(4)) + "</b></p>";
		}
		if (trimmed.startsWith("## ")) {
			return "<p><b>" + inline(trimmed.substring(3)) + "</b></p>";
		}
		if (trimmed.startsWith("# ")) {
			return "<p><b>" + inline(trimmed.substring(2)) + "</b></p>";
		}
		if (trimmed.startsWith("- ") || trimmed.startsWith("* ")) {
			return "&nbsp;&nbsp;•&nbsp;" + inline(trimmed.substring(2)) + "<br>";
		}
		if (trimmed.startsWith("> ")) {
			return "<p><i>" + inline(trimmed.substring(2)) + "</i></p>";
		}
		return inline(line) + "<br>";
	}

	/**
	 * 处理行内标记。
	 *
	 * @param text 原始文本
	 * @return HTML 片段
	 */
	private static String inline(String text) {
		String escaped = escapeHtml(text);
		String withCode = replace(INLINE_CODE, escaped, "<code>$1</code>");
		return replace(BOLD, withCode, "<b>$1</b>");
	}

	/**
	 * 执行一次正则替换，替换内容按字面量处理，避免 {@code $} 被当作分组引用。
	 *
	 * @param pattern 模式
	 * @param input 输入
	 * @param replacement 替换模板
	 * @return 替换结果
	 */
	private static String replace(Pattern pattern, String input, String replacement) {
		Matcher matcher = pattern.matcher(input);
		StringBuilder out = new StringBuilder();
		while (matcher.find()) {
			String value = replacement.replace("$1", matcher.group(1));
			matcher.appendReplacement(out, Matcher.quoteReplacement(value));
		}
		matcher.appendTail(out);
		return out.toString();
	}

	/**
	 * 转义 HTML 特殊字符。
	 *
	 * @param text 原始文本
	 * @return 转义后的文本
	 */
	public static String escapeHtml(String text) {
		if (text == null) {
			return "";
		}
		StringBuilder out = new StringBuilder(text.length() + 16);
		for (int i = 0; i < text.length(); i++) {
			char ch = text.charAt(i);
			switch (ch) {
			case '&':
				out.append("&amp;");
				break;
			case '<':
				out.append("&lt;");
				break;
			case '>':
				out.append("&gt;");
				break;
			case '"':
				out.append("&quot;");
				break;
			default:
				out.append(ch);
				break;
			}
		}
		return out.toString();
	}
}
