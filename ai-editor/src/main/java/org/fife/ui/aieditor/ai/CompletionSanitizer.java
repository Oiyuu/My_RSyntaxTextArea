/*
 * This library is distributed under a modified BSD license.  See the included
 * LICENSE file for details.
 */
package org.fife.ui.aieditor.ai;

/**
 * 清洗模型返回的补全内容。
 *
 * <p>行内补全对格式极其敏感：模型经常会自作主张地加上代码围栏、
 * 重复一遍已有代码、或者返回整段解释。这些内容一旦被原样画进编辑器，
 * 用户按一次 Tab 就会把代码弄脏。因此这里采取「宁可不出，不可出错」的策略，
 * 任何可疑内容都直接丢弃。</p>
 *
 * @author Oiyuu
 * @version 0.3.0
 */
public final class CompletionSanitizer {

	/** 单行补全的最大长度，超过则认为模型跑偏。 */
	private static final int MAX_LENGTH = 120;

	/**
	 * 工具类不允许被实例化。
	 */
	private CompletionSanitizer() {
	}

	/**
	 * 清洗补全文本，只保留第一行有意义的内容。
	 *
	 * @param raw 模型原始输出，可为 {@code null}
	 * @return 可直接插入光标的续写文本；无有效内容时返回空字符串
	 */
	public static String sanitize(String raw) {
		if (raw == null) {
			return "";
		}
		String text = raw.replace("\r\n", "\n").replace('\r', '\n');
		String[] lines = text.split("\n", -1);
		for (String line : lines) {
			String candidate = cleanLine(line);
			if (!candidate.isEmpty()) {
				return candidate.length() > MAX_LENGTH ? candidate.substring(0, MAX_LENGTH) : candidate;
			}
		}
		return "";
	}

	/**
	 * 清洗单行文本。
	 *
	 * @param line 原始行
	 * @return 清洗后的行；无有效内容时返回空字符串
	 */
	private static String cleanLine(String line) {
		String candidate = line.replace("\t", "    ").trim();
		if (candidate.isEmpty()) {
			return "";
		}
		if (candidate.startsWith("```") || candidate.endsWith("```")) {
			return "";
		}
		// 模型有时会以「补全：」这类前缀开头，需要剥掉。
		int colon = candidate.indexOf('：');
		if (colon > 0 && colon <= 4) {
			candidate = candidate.substring(colon + 1).trim();
		}
		if (candidate.isEmpty() || candidate.startsWith("// 无法") || candidate.startsWith("抱歉")) {
			return "";
		}
		if (candidate.indexOf('`') >= 0) {
			return "";
		}
		return candidate;
	}
}
