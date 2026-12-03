/*
 * This library is distributed under a modified BSD license.  See the included
 * LICENSE file for details.
 */
package org.fife.ui.aieditor.ai;

import org.fife.ui.aieditor.config.AiConfig;
import org.fife.ui.aieditor.config.AiConfigStore;
import org.fife.ui.aieditor.llm.LlmClient;
import org.fife.ui.aieditor.llm.LlmRequest;
import org.fife.ui.aieditor.llm.LlmResponse;
import org.fife.ui.aieditor.llm.MockLlmClient;
import org.fife.ui.aieditor.llm.OpenAiCompatibleClient;
import org.fife.ui.aieditor.llm.StreamHandle;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * AI 能力的统一门面。
 *
 * <p>界面层只与这个类打交道，不直接接触 {@link LlmClient}。这样做的价值在于：
 * 「有没有配置密钥」这个分支只在这里出现一次，四个功能不需要各自写一遍
 * 「未配置就走 Mock」的兜底逻辑。</p>
 *
 * <p>所有方法都立即返回，回调在后台线程触发，调用方负责切回 EDT。</p>
 *
 * @author Oiyuu
 * @version 0.3.0
 */
public final class AiAssistant {

	private static final Logger LOGGER = Logger.getLogger(AiAssistant.class.getName());

	/** 离线演示的模拟延迟，让「思考中」状态有机会被看到。 */
	private static final long MOCK_DELAY_MS = 260;

	private final AiConfig config;
	private final AiConfigStore configStore;
	private final LlmClient client;
	private final MockAiEngine mock = new MockAiEngine();

	/**
	 * 创建助手。
	 *
	 * @param config AI 配置，不可为 {@code null}
	 * @param configStore 配置读写器，用于保存设置，不可为 {@code null}
	 */
	public AiAssistant(AiConfig config, AiConfigStore configStore) {
		this.config = config;
		this.configStore = configStore;
		this.client = new OpenAiCompatibleClient(config);
	}

	/**
	 * 返回底层配置，供设置对话框读写。
	 *
	 * @return 配置对象
	 */
	public AiConfig getConfig() {
		return config;
	}

	/**
	 * 保存当前配置。
	 */
	public void saveConfig() {
		configStore.save(config);
	}

	/**
	 * 判断是否已具备真实调用条件。
	 *
	 * @return 已配置密钥且功能开启时返回 {@code true}
	 */
	public boolean isConfigured() {
		return config.isReady();
	}

	/**
	 * 返回可安全展示的配置摘要。
	 *
	 * @return 脱敏后的摘要
	 */
	public String describe() {
		return config.describeSafe();
	}

	/**
	 * 发起代码审查。
	 *
	 * @param code 代码全文
	 * @param style 语法风格键
	 * @return 异步结果；真实调用失败时以异常完成
	 */
	public CompletableFuture<List<ReviewFinding>> review(String code, String style) {
		if (!isConfigured()) {
			return delayed(mock.review(code));
		}
		LlmRequest request = PromptLibrary.review(code, languageName(style), config.getModel());
		return client.complete(request)
				.thenApply(response -> ReviewResponseParser.parse(response.getContentOrEmpty(), countLines(code)));
	}

	/**
	 * 发起行内补全。
	 *
	 * @param prefix 光标之前的行内文本
	 * @param context 光标附近的上下文
	 * @param style 语法风格键
	 * @return 异步结果，已清洗为单行文本
	 */
	public CompletableFuture<String> complete(String prefix, String context, String style) {
		if (!isConfigured()) {
			return delayed(CompletionSanitizer.sanitize(mock.complete(prefix)));
		}
		LlmRequest request = PromptLibrary.completion(prefix, context, languageName(style), config.getModel());
		return client.complete(request)
				.thenApply(response -> CompletionSanitizer.sanitize(response.getContentOrEmpty()));
	}

	/**
	 * 发起代码解释。
	 *
	 * @param snippet 待解释的片段
	 * @param style 语法风格键
	 * @return 异步结果
	 */
	public CompletableFuture<String> explain(String snippet, String style) {
		if (!isConfigured()) {
			return delayed(mock.explain(snippet));
		}
		LlmRequest request = PromptLibrary.explain(snippet, languageName(style), config.getModel());
		return client.complete(request).thenApply(LlmResponse::getContentOrEmpty);
	}

	/**
	 * 发起流式对话。
	 *
	 * @param question 用户问题
	 * @param context 当前文件上下文，可为空
	 * @param onChunk 增量回调
	 * @param onComplete 完成回调
	 * @param onError 失败回调
	 * @return 流句柄
	 */
	public StreamHandle chat(String question, String context, Consumer<String> onChunk,
			Consumer<LlmResponse> onComplete, Consumer<Throwable> onError) {
		if (!isConfigured()) {
			String answer = mock.answer(question);
			MockLlmClient.Builder builder = MockLlmClient.builder().delayMs(45);
			for (String chunk : mock.chunks(answer)) {
				builder.addChunk(chunk);
			}
			LlmRequest request = PromptLibrary.chat(question, "", config.getModel());
			return builder.build().completeStream(request, onChunk, onComplete, onError);
		}
		return client.completeStream(PromptLibrary.chat(question, context, config.getModel()),
				onChunk, onComplete, onError);
	}

	/**
	 * 把异步结果延迟返回，用于模拟真实请求的等待时间。
	 *
	 * @param value 结果值
	 * @param <T> 结果类型
	 * @return 延迟完成的异步结果
	 */
	private static <T> CompletableFuture<T> delayed(T value) {
		return CompletableFuture.supplyAsync(() -> value,
				CompletableFuture.delayedExecutor(MOCK_DELAY_MS, TimeUnit.MILLISECONDS));
	}

	/**
	 * 统计代码行数。
	 *
	 * @param code 代码
	 * @return 行数，至少为 1
	 */
	private static int countLines(String code) {
		if (code == null || code.isEmpty()) {
			return 1;
		}
		int lines = 1;
		for (int i = 0; i < code.length(); i++) {
			if (code.charAt(i) == '\n') {
				lines++;
			}
		}
		return lines;
	}

	/**
	 * 把语法风格键转换为便于模型理解的语言名。
	 *
	 * @param style 语法风格键，例如 {@code text/java}
	 * @return 语言名，例如 {@code Java}
	 */
	public static String languageName(String style) {
		if (style == null || style.isEmpty()) {
			return "纯文本";
		}
		String name = style;
		int slash = style.indexOf('/');
		if (slash >= 0) {
			name = style.substring(slash + 1);
		}
		if ("cpp".equals(name)) {
			return "C++";
		}
		if ("c".equals(name)) {
			return "C";
		}
		if ("csharp".equals(name) || "cs".equals(name)) {
			return "C#";
		}
		if ("javascript".equals(name)) {
			return "JavaScript";
		}
		if ("typescript".equals(name)) {
			return "TypeScript";
		}
		if ("plain".equals(name)) {
			return "纯文本";
		}
		if (name.isEmpty()) {
			return "纯文本";
		}
		return Character.toUpperCase(name.charAt(0)) + name.substring(1).toLowerCase(Locale.ROOT);
	}

	/**
	 * 记录一次非致命错误。供界面层在失败时调用，避免各处重复写日志代码。
	 *
	 * @param message 说明
	 * @param error 异常，可为 {@code null}
	 */
	public static void logFailure(String message, Throwable error) {
		LOGGER.log(Level.FINE, message, error);
	}
}
