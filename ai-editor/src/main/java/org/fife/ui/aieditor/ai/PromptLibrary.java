/*
 * This library is distributed under a modified BSD license.  See the included
 * LICENSE file for details.
 */
package org.fife.ui.aieditor.ai;

import org.fife.ui.aieditor.llm.LlmRequest;

/**
 * 集中管理四类 AI 能力的提示词。
 *
 * <p>提示词单独成类的原因是可测试、可对比：把它们散落在各个 Controller 里，
 * 一旦回答格式变了，就得满项目搜索字符串。这里每个方法都对应一种固定的
 * 输出契约，解析器与提示词成对出现。</p>
 *
 * @author Oiyuu
 * @version 0.3.0
 */
public final class PromptLibrary {

	/**
	 * 工具类不允许被实例化。
	 */
	private PromptLibrary() {
	}

	/**
	 * 构造代码审查请求。
	 *
	 * @param code 待审查代码
	 * @param language 语言名，例如 {@code Java}
	 * @param model 模型名
	 * @return 请求对象
	 */
	public static LlmRequest review(String code, String language, String model) {
		String system = "你是一名严格的代码审查员。请审查给出的 " + language + " 代码，找出真正的缺陷与坏味道，" +
				"例如空 catch、资源未关闭、明显的空指针风险、调试输出残留、过长的行。" +
				"不要评价代码风格偏好，不要重复代码本身。" +
				"只输出 JSON，格式为：{\"findings\":[{\"line\":12,\"severity\":\"WARNING\"," +
				"\"message\":\"一句话说明问题\",\"suggestion\":\"一句话给出改法\"}]}。" +
				"line 使用从 1 开始的行号，severity 只能是 ERROR、WARNING 或 INFO，最多 6 条。";
		String user = "语言：" + language + "\n代码：\n```\n" + code + "\n```";
		return LlmRequest.builder()
				.model(model)
				.systemPrompt(system)
				.userPrompt(user)
				.temperature(0.0)
				.maxTokens(900)
				.build();
	}

	/**
	 * 构造行内补全请求。
	 *
	 * @param prefix 光标所在行、光标之前的内容
	 * @param context 光标附近的上下文
	 * @param language 语言名
	 * @param model 模型名
	 * @return 请求对象
	 */
	public static LlmRequest completion(String prefix, String context, String language, String model) {
		String system = "你是一个代码补全引擎。根据上下文，续写光标处应当出现的 " + language + " 代码。" +
				"只输出需要插入的续写内容，最多一行，不要重复光标之前已有的字符，" +
				"不要输出代码围栏、解释或引号。若没有把握，输出空字符串。";
		String user = "上下文：\n```\n" + context + "\n```\n光标所在行前缀：" + prefix;
		return LlmRequest.builder()
				.model(model)
				.systemPrompt(system)
				.userPrompt(user)
				.temperature(0.0)
				.maxTokens(64)
				.addStop("\n")
				.build();
	}

	/**
	 * 构造代码解释请求。
	 *
	 * @param snippet 待解释的代码片段或标识符
	 * @param language 语言名
	 * @param model 模型名
	 * @return 请求对象
	 */
	public static LlmRequest explain(String snippet, String language, String model) {
		String system = "你是集成在代码编辑器里的助手。用不超过 120 个汉字解释给定 " + language +
				" 代码片段的作用，指出关键 API 与潜在风险。可以使用简单的 Markdown。";
		return LlmRequest.builder()
				.model(model)
				.systemPrompt(system)
				.userPrompt(snippet)
				.temperature(0.2)
				.maxTokens(400)
				.build();
	}

	/**
	 * 构造对话请求。
	 *
	 * @param question 用户问题
	 * @param context 当前文件上下文，可为空字符串
	 * @param model 模型名
	 * @return 请求对象
	 */
	public static LlmRequest chat(String question, String context, String model) {
		String system = "你是一个集成在 Java 代码编辑器中的 AI 编程助手。回答要简洁、可执行，" +
				"优先给出代码示例。可以使用 Markdown，但不要输出 HTML。";
		String user = context == null || context.trim().isEmpty() ?
				question :
				"当前文件内容如下：\n```\n" + context + "\n```\n\n问题：" + question;
		return LlmRequest.builder()
				.model(model)
				.systemPrompt(system)
				.userPrompt(user)
				.temperature(0.2)
				.maxTokens(900)
				.build();
	}
}
