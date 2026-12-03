/*
 * This library is distributed under a modified BSD license.  See the included
 * LICENSE file for details.
 */
package org.fife.ui.aieditor.ai;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * 离线演示引擎。
 *
 * <p>没有配置 API Key 时，四类 AI 能力仍然需要「有反应」，否则界面看起来像坏的。
 * 本类用规则与词典模拟模型的输出，<strong>结果完全确定</strong>：
 * 同一段代码每次得到同样的审查意见，同一行前缀每次得到同样的补全建议。
 * 这样做的好处是单元测试可以断言具体内容，演示时也不会因为网络波动翻车。</p>
 *
 * <p>它不冒充真实模型：对话回答里会明确写出当前处于离线演示模式。</p>
 *
 * @author Oiyuu
 * @version 0.3.0
 */
public final class MockAiEngine {

	private static final Pattern DEBUG_PRINT = Pattern.compile("System\\s*\\.\\s*(out|err)\\s*\\.\\s*print");
	private static final Pattern EMPTY_CATCH = Pattern.compile("catch\\s*\\([^)]*\\)\\s*\\{\\s*}");

	/**
	 * 创建离线引擎。
	 */
	public MockAiEngine() {
		// 无可变状态
	}

	/**
	 * 生成确定性的审查意见。
	 *
	 * @param code 待审查代码
	 * @return 审查意见列表
	 */
	public List<ReviewFinding> review(String code) {
		if (code == null || code.isEmpty()) {
			return Collections.emptyList();
		}
		String[] lines = code.split("\n", -1);
		List<ReviewFinding> findings = new ArrayList<>();
		for (int i = 0; i < lines.length && findings.size() < 6; i++) {
			String line = lines[i];
			String trimmed = line.trim();
			int number = i + 1;
			if (DEBUG_PRINT.matcher(trimmed).find()) {
				findings.add(new ReviewFinding(number, ReviewFinding.Severity.WARNING,
						"调试输出残留在代码中", "改用 java.util.logging.Logger，便于分级与统一关闭"));
			}
			else if (EMPTY_CATCH.matcher(trimmed).find() || isEmptyCatch(lines, i)) {
				findings.add(new ReviewFinding(number, ReviewFinding.Severity.ERROR,
						"空 catch 块会静默吞掉异常", "至少记录日志，或包装为业务异常后抛出"));
			}
			else if (trimmed.contains("printStackTrace()")) {
				findings.add(new ReviewFinding(number, ReviewFinding.Severity.WARNING,
						"printStackTrace 只写标准错误，无法落盘", "改用日志框架并保留异常对象"));
			}
			else if (trimmed.contains("Thread.sleep(")) {
				findings.add(new ReviewFinding(number, ReviewFinding.Severity.WARNING,
						"当前线程被阻塞睡眠", "改用定时器或异步调度，避免占用 EDT"));
			}
			else if (trimmed.startsWith("// TODO") || trimmed.startsWith("//TODO")) {
				findings.add(new ReviewFinding(number, ReviewFinding.Severity.INFO,
						"遗留的待办标记", "补上实现或登记为 issue，避免长期堆积"));
			}
			else if (line.length() > 110) {
				findings.add(new ReviewFinding(number, ReviewFinding.Severity.INFO,
						"单行长度 " + line.length() + " 字符，超出可读范围", "按运算符或参数换行"));
			}
		}
		return findings;
	}

	/**
	 * 判断当前行是否是「跨行空 catch」的起始行。
	 *
	 * 模型与用户都常写 {@code catch (Exception e) {} } 的两行版本，
	 * 只匹配单行正则会漏掉这种最常见的写法。
	 *
	 * @param lines 全部行
	 * @param index 当前行下标
	 * @return 是空 catch 起始行时返回 {@code true}
	 */
	private static boolean isEmptyCatch(String[] lines, int index) {
		String trimmed = lines[index].trim();
		if (!trimmed.matches(".*catch\\s*\\([^)]*\\)\\s*\\{")) {
			return false;
		}
		for (int i = index + 1; i < lines.length; i++) {
			String next = lines[i].trim();
			if (next.isEmpty()) {
				continue;
			}
			return "}".equals(next);
		}
		return false;
	}

	/**
	 * 生成确定性的单行补全。
	 *
	 * @param prefix 光标之前的行内文本
	 * @return 续写内容；无匹配时返回空字符串
	 */
	public String complete(String prefix) {
		if (prefix == null) {
			return "";
		}
		String text = prefix.stripTrailing();
		if (text.endsWith("System.out.")) {
			return "println();";
		}
		if (text.endsWith("System.err.")) {
			return "println();";
		}
		if (text.endsWith("for (int i = 0; i <")) {
			return " n; i++) {";
		}
		if (text.endsWith("if (")) {
			return "value != null) {";
		}
		if (text.endsWith("public static void main(String[] args) {")) {
			return " ";
		}
		if (text.endsWith("//")) {
			return " TODO: 补充实现";
		}
		if (text.endsWith("try {")) {
			return " ";
		}
		if (text.endsWith("new String")) {
			return "Builder();";
		}
		return "";
	}

	/**
	 * 生成确定性的代码解释。
	 *
	 * @param snippet 代码片段或标识符
	 * @return 中文解释
	 */
	public String explain(String snippet) {
		if (snippet == null || snippet.trim().isEmpty()) {
			return "没有可解释的内容。";
		}
		String text = snippet.trim();
		String lower = text.toLowerCase(Locale.ROOT);
		if (text.contains("System.out.println")) {
			return "**System.out.println** 向标准输出打印一行文本，调试方便但不分级、不落盘，" +
					"生产代码中建议改用 Logger。";
		}
		if (lower.contains("catch")) {
			return "**try-catch** 用于捕获并处理异常。注意不要留空 catch，" +
					"否则异常会被静默吞掉，事后无法定位问题。";
		}
		if (lower.contains("for (") || lower.contains("for(")) {
			return "这是一个 **for 循环**，按下标遍历区间。若不需要下标，" +
					"用增强 for 或 Stream 会更安全、更易读。";
		}
		if (lower.contains("class ")) {
			return "这里声明了一个**类**。类名应当使用大驼峰，并让职责保持单一。";
		}
		String symbol = text.length() > 24 ? text.substring(0, 24) + "…" : text;
		return "**" + symbol + "** 是当前上下文中的标识符。它在本文件内被引用，" +
				"具体语义取决于声明处的类型与调用方式。";
	}

	/**
	 * 生成确定性的对话回答。
	 *
	 * @param question 用户问题
	 * @return 回答文本
	 */
	public String answer(String question) {
		String topic = question == null || question.trim().isEmpty() ? "当前代码" : question.trim();
		return "关于「" + topic + "」，可以从三个角度看：\n\n" +
				"1. **意图**：先确认这段代码要解决的问题，再判断实现是否绕远路。\n" +
				"2. **风险**：重点关注空指针、资源释放与异常处理，这三类问题最难在测试中暴露。\n" +
				"3. **可读性**：方法保持单一职责，命名表达意图，注释只解释「为什么」。\n\n" +
				"> 当前为离线演示模式，未配置 API Key。配置后将由真实模型结合当前文件作答。";
	}

	/**
	 * 把一段文本切成适合流式演示的小片。
	 *
	 * @param text 完整文本
	 * @return 分片列表
	 */
	public List<String> chunks(String text) {
		if (text == null || text.isEmpty()) {
			return Collections.emptyList();
		}
		List<String> chunks = new ArrayList<>();
		int step = 12;
		for (int i = 0; i < text.length(); i += step) {
			chunks.add(text.substring(i, Math.min(text.length(), i + step)));
		}
		return chunks;
	}
}
