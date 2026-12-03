/*
 * This library is distributed under a modified BSD license.  See the included
 * LICENSE file for details.
 */
package org.fife.ui.aieditor.ai;

import java.util.Locale;

/**
 * 一条代码审查意见。
 *
 * <p>行号采用 1 为起点，与编辑器显示的行号一致；转换发生在解析阶段，
 * 这样界面层不需要反复做 {@code +1 / -1} 的心算。</p>
 *
 * @author Oiyuu
 * @version 0.3.0
 */
public final class ReviewFinding {

	/**
	 * 审查意见的严重级别。
	 *
	 * <p>刻意不把模型输出直接映射为 {@code ERROR}：AI 的判断存在误报，
	 * 用红色错误级别标满屏幕会让用户迅速失去信任。默认一律 {@code WARNING}，
	 * 只有模型明确给出 {@code ERROR} 时才升级。</p>
	 */
	public enum Severity {

		/** 明确的错误。 */
		ERROR,

		/** 可疑写法或坏味道。 */
		WARNING,

		/** 提示性建议。 */
		INFO;

		/**
		 * 解析级别字符串，非法值回退为 {@code WARNING}。
		 *
		 * @param text 级别文本
		 * @return 级别
		 */
		public static Severity fromString(String text) {
			if (text == null) {
				return WARNING;
			}
			try {
				return valueOf(text.trim().toUpperCase(Locale.ROOT));
			}
			catch (IllegalArgumentException ex) {
				return WARNING;
			}
		}
	}

	private final int line;
	private final Severity severity;
	private final String message;
	private final String suggestion;

	/**
	 * 创建一条审查意见。
	 *
	 * @param line 行号，从 1 开始
	 * @param severity 严重级别
	 * @param message 问题描述
	 * @param suggestion 修改建议，可为空
	 */
	public ReviewFinding(int line, Severity severity, String message, String suggestion) {
		this.line = line;
		this.severity = severity == null ? Severity.WARNING : severity;
		this.message = message == null ? "" : message.trim();
		this.suggestion = suggestion == null ? "" : suggestion.trim();
	}

	/**
	 * 返回行号。
	 *
	 * @return 行号，从 1 开始
	 */
	public int getLine() {
		return line;
	}

	/**
	 * 返回严重级别。
	 *
	 * @return 级别
	 */
	public Severity getSeverity() {
		return severity;
	}

	/**
	 * 返回问题描述。
	 *
	 * @return 描述文本
	 */
	public String getMessage() {
		return message;
	}

	/**
	 * 返回修改建议。
	 *
	 * @return 建议文本，可能为空
	 */
	public String getSuggestion() {
		return suggestion;
	}

	/**
	 * 生成用于悬浮提示的纯文本。
	 *
	 * @return 含问题与建议的提示文本
	 */
	public String toToolTipText() {
		if (suggestion.isEmpty()) {
			return message;
		}
		return message + "\n建议：" + suggestion;
	}

	/**
	 * 返回用于状态栏的简短描述。
	 *
	 * @return 形如 {@code 第 12 行：建议改用 Logger} 的描述
	 */
	public String toShortText() {
		return "第 " + line + " 行：" + message;
	}
}
