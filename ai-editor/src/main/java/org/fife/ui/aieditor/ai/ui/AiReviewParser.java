/*
 * This library is distributed under a modified BSD license.  See the included
 * LICENSE file for details.
 */
package org.fife.ui.aieditor.ai.ui;

import org.fife.ui.aieditor.ai.AiAssistant;
import org.fife.ui.aieditor.ai.ReviewFinding;
import org.fife.ui.rsyntaxtextarea.RSyntaxDocument;
import org.fife.ui.rsyntaxtextarea.RSyntaxTextArea;
import org.fife.ui.rsyntaxtextarea.parser.AbstractParser;
import org.fife.ui.rsyntaxtextarea.parser.DefaultParseResult;
import org.fife.ui.rsyntaxtextarea.parser.DefaultParserNotice;
import org.fife.ui.rsyntaxtextarea.parser.ParseResult;
import org.fife.ui.rsyntaxtextarea.parser.ParserNotice;

import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.text.BadLocationException;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

/**
 * AI 代码审查解析器，挂到 {@code RSyntaxTextArea} 的 ParserManager 上。
 *
 * <p>这是整个项目里最需要小心并发的地方。{@code parse()} 由文档变更同步触发，
 * 运行在 EDT 上，绝不能在其中发起网络请求，否则每敲一个字符界面就会卡住。
 * 因此这里采用「缓存 + 异步刷新」的两段式：</p>
 *
 * <ol>
 *   <li>{@code parse()} 只做三件事——取文本、比对缓存、必要时启动去抖计时器，
 *       然后立刻返回上一次的结果；</li>
 *   <li>请求在后台完成后再回到 EDT，把结果写入缓存，并调用
 *       {@code forceReparsing()} 让 RSTA 重新取一次结果。</li>
 * </ol>
 *
 * <p>去抖之外还有一层「代次」校验：用户连续输入会启动多次请求，
 * 先发的请求可能后到。只有代次仍是最新的结果才允许落到界面上，
 * 否则旧结果会覆盖新结果，表现为波浪线乱跳。</p>
 *
 * @author Oiyuu
 * @version 0.3.0
 */
public final class AiReviewParser extends AbstractParser {

	/** 停止输入多久之后才真正发起审查。 */
	private static final int DEBOUNCE_MS = 800;

	private final AiAssistant assistant;
	private final RSyntaxTextArea textArea;
	private final Consumer<String> statusConsumer;
	private final Timer debounce;

	private ParseResult cached;
	private String reviewedText = "";
	private String pendingText = "";
	private String pendingStyle = "";
	private long generation;
	private boolean reviewing;

	/**
	 * 创建解析器。
	 *
	 * @param assistant AI 门面，不可为 {@code null}
	 * @param textArea 目标编辑区，不可为 {@code null}
	 * @param statusConsumer 状态提示回调，可为 {@code null}
	 */
	public AiReviewParser(AiAssistant assistant, RSyntaxTextArea textArea, Consumer<String> statusConsumer) {
		this.assistant = assistant;
		this.textArea = textArea;
		this.statusConsumer = statusConsumer;
		this.cached = new DefaultParseResult(this);
		this.debounce = new Timer(DEBOUNCE_MS, event -> startReview());
		this.debounce.setRepeats(false);
	}

	/**
	 * 由 RSTA 在文档变更时调用。必须快速返回。
	 *
	 * @param doc 文档
	 * @param style 语法风格
	 * @return 上一次的解析结果
	 */
	@Override
	public ParseResult parse(RSyntaxDocument doc, String style) {
		String text;
		try {
			text = doc.getText(0, doc.getLength());
		}
		catch (BadLocationException ex) {
			return cached;
		}
		if (text.trim().isEmpty()) {
			reviewedText = "";
			pendingText = "";
			cached = new DefaultParseResult(this);
			return cached;
		}
		if (!text.equals(reviewedText) && !text.equals(pendingText)) {
			pendingText = text;
			pendingStyle = style;
			debounce.restart();
		}
		return cached;
	}

	/**
	 * 立即发起一次审查，跳过去抖等待。供菜单项使用。
	 */
	public void reviewNow() {
		String text = textArea.getText();
		if (text == null || text.trim().isEmpty()) {
			return;
		}
		pendingText = text;
		pendingStyle = textArea.getSyntaxEditingStyle();
		debounce.stop();
		startReview();
	}

	/**
	 * 清空已有结果，用于关闭审查功能时。
	 */
	public void clearResults() {
		generation++;
		reviewing = false;
		reviewedText = "";
		pendingText = "";
		cached = new DefaultParseResult(this);
		textArea.forceReparsing(this);
	}

	/**
	 * 返回当前是否有请求在途。
	 *
	 * @return 请求在途时返回 {@code true}
	 */
	public boolean isReviewing() {
		return reviewing;
	}

	/**
	 * 执行一次后台审查。
	 */
	private void startReview() {
		final String snapshot = pendingText;
		final String style = pendingStyle;
		if (snapshot == null || snapshot.isEmpty()) {
			return;
		}
		final long token = ++generation;
		reviewing = true;
		notifyStatus("AI 正在审查代码…");
		assistant.review(snapshot, style).whenComplete((findings, error) ->
				SwingUtilities.invokeLater(() -> finishReview(snapshot, token, findings, error)));
	}

	/**
	 * 在 EDT 上接收审查结果。
	 *
	 * @param snapshot 发起请求时的代码快照
	 * @param token 发起请求时的代次
	 * @param findings 审查结果，失败时为 {@code null}
	 * @param error 失败原因，成功时为 {@code null}
	 */
	private void finishReview(String snapshot, long token, List<ReviewFinding> findings, Throwable error) {
		if (token != generation) {
			return;
		}
		reviewing = false;
		if (error != null) {
			notifyStatus("AI 审查失败：" + rootMessage(error));
			return;
		}
		List<ReviewFinding> safe = findings == null ? Collections.emptyList() : findings;
		reviewedText = snapshot;
		cached = buildResult(safe);
		textArea.forceReparsing(this);
		notifyStatus(safe.isEmpty() ? "AI 审查完成，未发现问题" : "AI 审查完成，共 " + safe.size() + " 条提示");
	}

	/**
	 * 把审查意见转换为 RSTA 的解析结果。
	 *
	 * @param findings 审查意见
	 * @return 解析结果
	 */
	private DefaultParseResult buildResult(List<ReviewFinding> findings) {
		DefaultParseResult result = new DefaultParseResult(this);
		int lineCount = textArea.getLineCount();
		for (ReviewFinding finding : findings) {
			if (finding.getLine() < 1 || finding.getLine() > lineCount) {
				continue;
			}
			DefaultParserNotice notice = new DefaultParserNotice(this, finding.getMessage(), finding.getLine());
			notice.setLevel(finding.getSeverity() == ReviewFinding.Severity.ERROR ?
					ParserNotice.Level.ERROR :
					ParserNotice.Level.WARNING);
			notice.setToolTipText(finding.toToolTipText());
			result.addNotice(notice);
		}
		return result;
	}

	/**
	 * 提示当前状态。
	 *
	 * @param message 提示文本
	 */
	private void notifyStatus(String message) {
		if (statusConsumer != null) {
			statusConsumer.accept(message);
		}
	}

	/**
	 * 取异常链中最内层的信息，便于在状态栏里显示。
	 *
	 * @param error 异常
	 * @return 简短描述
	 */
	private static String rootMessage(Throwable error) {
		Throwable current = error;
		while (current.getCause() != null && current.getCause() != current) {
			current = current.getCause();
		}
		String message = current.getMessage();
		return message == null || message.isEmpty() ? current.getClass().getSimpleName() : message;
	}
}
