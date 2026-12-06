/*
 * This library is distributed under a modified BSD license.  See the included
 * LICENSE file for details.
 */
package org.fife.ui.aieditor.ai.ui;

import org.fife.ui.aieditor.ai.AiAssistant;
import org.fife.ui.aieditor.ai.MarkdownRenderer;
import org.fife.ui.aieditor.llm.LlmResponse;
import org.fife.ui.aieditor.llm.StreamHandle;
import org.fife.ui.rsyntaxtextarea.Theme;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextPane;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.AbstractAction;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * 右侧 AI 对话侧栏。
 *
 * <p>采用「一问一答 + 流式追加」的交互：请求发出后先把用户问题与一个空的
 * AI 气泡放进记录，随后每个增量片段都追加到气泡里。这样用户能立刻看到回应，
 * 而不是对着一个静止的界面等待十几秒。</p>
 *
 * <p>渲染上刻意使用 {@link JTextPane} 的 HTML 能力而不是自绘：
 * Swing 的 HTML 子集足够展示粗体、行内代码与代码块，成本远低于引入浏览器组件。
 * 代价是所有模型输出必须先经过 {@link MarkdownRenderer} 转义。</p>
 *
 * @author Oiyuu
 * @version 0.3.0
 */
public final class AiChatPanel extends JPanel {

	private static final long serialVersionUID = 1L;

	/** 流式刷新间隔，太密会抢 EDT，太疏会显得卡顿。 */
	private static final int RENDER_INTERVAL_MS = 80;

	private final AiAssistant assistant;
	private final Consumer<String> statusConsumer;
	private final JTextPane transcript;
	private final JTextArea input;
	private final JButton sendButton;
	private final JButton stopButton;
	private final List<Message> messages = new ArrayList<>();

	private StreamHandle handle;
	private StringBuilder streamingBuffer;
	private Timer renderTimer;
	private Supplier<String> contextSupplier = () -> "";
	private Color background = new Color(0x1e1f22);
	private Color foreground = new Color(0xdfe1e5);
	private Color accent = new Color(0x7fb3ff);

	/**
	 * 创建对话侧栏。
	 *
	 * @param assistant AI 门面，不可为 {@code null}
	 * @param statusConsumer 状态提示回调，可为 {@code null}
	 */
	public AiChatPanel(AiAssistant assistant, Consumer<String> statusConsumer) {
		super(new BorderLayout(0, 6));
		this.assistant = assistant;
		this.statusConsumer = statusConsumer;
		this.transcript = createTranscript();
		this.input = createInput();
		this.sendButton = new JButton("发送");
		this.stopButton = new JButton("停止");

		add(createHeader(), BorderLayout.NORTH);
		add(new JScrollPane(transcript), BorderLayout.CENTER);
		add(createInputPanel(), BorderLayout.SOUTH);

		setPreferredSize(new Dimension(360, 10));
		setMinimumSize(new Dimension(300, 10));
		this.renderTimer = new Timer(RENDER_INTERVAL_MS, event -> renderTranscript());
		this.renderTimer.setRepeats(false);

		appendAssistantMessage("你好，我是集成在这个编辑器里的 AI 助手。可以问我代码问题，" +
				"也可以选中代码后点「解释选中代码」。");
	}

	/**
	 * 创建顶部标题栏。
	 *
	 * @return 标题栏
	 */
	private JPanel createHeader() {
		JPanel header = new JPanel(new BorderLayout());
		JLabel title = new JLabel("AI 助手");
		title.setFont(title.getFont().deriveFont(Font.BOLD, 13f));
		title.setBorder(BorderFactory.createEmptyBorder(6, 8, 0, 0));
		JButton clearButton = new JButton("清空");
		clearButton.addActionListener(event -> clear());
		JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 2));
		right.add(clearButton);
		header.add(title, BorderLayout.WEST);
		header.add(right, BorderLayout.EAST);
		clearButton.setFocusable(false);
		return header;
	}

	/**
	 * 创建消息显示区。
	 *
	 * @return 文本面板
	 */
	private JTextPane createTranscript() {
		JTextPane pane = new JTextPane();
		pane.setEditable(false);
		pane.setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));
		pane.setContentType("text/html");
		return pane;
	}

	/**
	 * 创建输入区。
	 *
	 * @return 输入框
	 */
	private JTextArea createInput() {
		JTextArea area = new JTextArea(3, 20);
		area.setLineWrap(true);
		area.setWrapStyleWord(true);
		area.setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));
		area.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "aiChatSend");
		area.getActionMap().put("aiChatSend", new AbstractAction() {
			private static final long serialVersionUID = 1L;

			@Override
			public void actionPerformed(ActionEvent event) {
				sendFromInput();
			}
		});
		return area;
	}

	/**
	 * 创建底部输入面板。
	 *
	 * @return 面板
	 */
	private JPanel createInputPanel() {
		JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 0));
		sendButton.addActionListener(event -> sendFromInput());
		stopButton.addActionListener(event -> stopStreaming());
		stopButton.setEnabled(false);
		sendButton.setFocusable(false);
		stopButton.setFocusable(false);
		buttons.add(stopButton);
		buttons.add(sendButton);

		JPanel panel = new JPanel(new BorderLayout(0, 4));
		panel.setBorder(BorderFactory.createEmptyBorder(0, 6, 6, 6));
		panel.add(new JScrollPane(input), BorderLayout.CENTER);
		panel.add(buttons, BorderLayout.SOUTH);
		panel.setPreferredSize(new Dimension(320, 120));
		return panel;
	}

	/**
	 * 从输入框取内容并发送。
	 */
	private void sendFromInput() {
		String question = input.getText();
		if (question == null || question.trim().isEmpty()) {
			return;
		}
		input.setText("");
		ask(question.trim());
	}

	/**
	 * 发送一个问题。
	 *
	 * @param question 问题文本
	 */
	public void ask(String question) {
		if (question == null || question.trim().isEmpty()) {
			return;
		}
		if (handle != null && !handle.isDone()) {
			stopStreaming();
		}
		messages.add(new Message(true, question.trim()));
		Message answer = new Message(false, "");
		messages.add(answer);
		streamingBuffer = new StringBuilder();
		renderTranscript();
		notifyStatus("AI 正在思考…");
		sendButton.setEnabled(false);
		stopButton.setEnabled(true);

		handle = assistant.chat(question, safeContext(), chunk -> SwingUtilities.invokeLater(() -> {
			streamingBuffer.append(chunk);
			scheduleRender();
		}), response -> SwingUtilities.invokeLater(() -> finishStreaming(response, null)),
				error -> SwingUtilities.invokeLater(() -> finishStreaming(null, error)));
	}

	/**
	 * 解释一段代码，结果直接进入对话记录。
	 *
	 * @param code 代码片段
	 */
	public void explainSelection(String code) {
		if (code == null || code.trim().isEmpty()) {
			notifyStatus("请先在编辑器中选中要解释的代码");
			return;
		}
		ask("请解释下面这段代码的作用，并指出潜在风险：\n```\n" + code + "\n```");
	}

	/**
	 * 停止当前流式请求。
	 */
	public void stopStreaming() {
		if (handle != null) {
			handle.cancel();
			handle = null;
		}
		if (streamingBuffer != null && !messages.isEmpty()) {
			Message last = messages.get(messages.size() - 1);
			if (!last.user) {
				last.text = streamingBuffer + "\n\n（已停止）";
			}
		}
		streamingBuffer = null;
		sendButton.setEnabled(true);
		stopButton.setEnabled(false);
		renderTranscript();
		notifyStatus("已停止生成");
	}

	/**
	 * 流式完成或失败时的收尾。
	 *
	 * @param response 完整响应，失败时为 {@code null}
	 * @param error 失败原因，成功时为 {@code null}
	 */
	private void finishStreaming(LlmResponse response, Throwable error) {
		String text;
		if (error != null) {
			text = (streamingBuffer == null ? "" : streamingBuffer.toString()) +
					"\n\n**请求失败：** " + rootMessage(error) + "\n\n若未配置密钥，请先在「AI → AI 设置」中填写。";
		}
		else if (response != null && !response.getContentOrEmpty().isEmpty()) {
			text = response.getContentOrEmpty();
		}
		else {
			text = streamingBuffer == null ? "" : streamingBuffer.toString();
		}
		if (!messages.isEmpty()) {
			Message last = messages.get(messages.size() - 1);
			if (!last.user) {
				last.text = text;
			}
		}
		streamingBuffer = null;
		handle = null;
		sendButton.setEnabled(true);
		stopButton.setEnabled(false);
		renderTranscript();
		notifyStatus(error == null ? "AI 回答完成" : "AI 请求失败");
	}

	/**
	 * 追加一条助手消息。
	 *
	 * @param text 消息文本
	 */
	private void appendAssistantMessage(String text) {
		messages.add(new Message(false, text));
		renderTranscript();
	}

	/**
	 * 清空对话记录。
	 */
	public void clear() {
		stopStreaming();
		messages.clear();
		appendAssistantMessage("对话已清空。可以继续提问，或选中代码后让我解释。");
	}

	/**
	 * 设置当前文件上下文的提供者。
	 *
	 * @param supplier 上下文提供者，不可为 {@code null}
	 */
	public void setContextSupplier(Supplier<String> supplier) {
		this.contextSupplier = supplier == null ? () -> "" : supplier;
	}

	/**
	 * 按主题更新配色。必须在 EDT 上调用。
	 *
	 * @param theme 当前主题
	 */
	public void applyTheme(Theme theme) {
		if (theme == null) {
			return;
		}
		Color base = theme.bgColor == null ? new Color(0x1e1f22) : theme.bgColor;
		background = base;
		foreground = theme.scheme == null || theme.scheme.getStyle(0) == null ||
				theme.scheme.getStyle(0).foreground == null ?
						new Color(0xdfe1e5) :
						theme.scheme.getStyle(0).foreground;
		int luminance = (foreground.getRed() + foreground.getGreen() + foreground.getBlue()) / 3;
		accent = luminance > 128 ? new Color(0x1a5fb4) : new Color(0x7fb3ff);
		setBackground(background);
		transcript.setBackground(background);
		transcript.setForeground(foreground);
		input.setBackground(adjust(base, luminance > 128 ? 0.6 : 0.12));
		input.setForeground(foreground);
		input.setCaretColor(foreground);
		renderTranscript();
	}

	/**
	 * 请求一次延迟渲染，避免每个 token 都重排 HTML。
	 */
	private void scheduleRender() {
		renderTimer.restart();
	}

	/**
	 * 渲染完整对话记录。
	 */
	private void renderTranscript() {
		StringBuilder html = new StringBuilder(512);
		html.append("<html><body style='font-family:Microsoft YaHei UI,Segoe UI;font-size:12px;color:")
				.append(hex(foreground)).append(";'>");
		for (Message message : messages) {
			if (message.user) {
				html.append("<p style='color:").append(hex(accent))
						.append(";margin-top:8px;margin-bottom:2px;'><b>你</b></p>");
				html.append("<p style='margin-top:0;'>")
						.append(MarkdownRenderer.escapeHtml(message.text).replace("\n", "<br>"))
						.append("</p>");
			}
			else {
				html.append("<p style='margin-top:8px;margin-bottom:2px;'><b>AI</b></p>");
				html.append("<p style='margin-top:0;'>").append(MarkdownRenderer.toHtml(message.text))
						.append("</p>");
			}
		}
		html.append("</body></html>");
		transcript.setText(html.toString());
		transcript.setCaretPosition(transcript.getDocument().getLength());
	}

	/**
	 * 取当前文件上下文，限制长度避免把整个大文件塞进提示词。
	 *
	 * @return 上下文文本
	 */
	private String safeContext() {
		String context = contextSupplier.get();
		if (context == null) {
			return "";
		}
		String[] lines = context.split("\n", -1);
		if (lines.length <= 200) {
			return context;
		}
		StringBuilder builder = new StringBuilder();
		for (int i = 0; i < 200; i++) {
			builder.append(lines[i]).append('\n');
		}
		return builder.toString();
	}

	/**
	 * 提示状态。
	 *
	 * @param message 提示文本
	 */
	private void notifyStatus(String message) {
		if (statusConsumer != null) {
			statusConsumer.accept(message);
		}
	}

	/**
	 * 把颜色转为 HTML 十六进制串。
	 *
	 * @param color 颜色
	 * @return 形如 {@code #1e1f22} 的字符串
	 */
	private static String hex(Color color) {
		return String.format("#%02x%02x%02x", color.getRed(), color.getGreen(), color.getBlue());
	}

	/**
	 * 按比例调亮或调暗颜色。
	 *
	 * @param color 原色
	 * @param ratio 正数调亮，负数调暗
	 * @return 新颜色
	 */
	private static Color adjust(Color color, double ratio) {
		Color target = ratio >= 0 ? Color.WHITE : Color.BLACK;
		double r = Math.min(1, Math.abs(ratio));
		return new Color(
				(int) Math.round(color.getRed() * (1 - r) + target.getRed() * r),
				(int) Math.round(color.getGreen() * (1 - r) + target.getGreen() * r),
				(int) Math.round(color.getBlue() * (1 - r) + target.getBlue() * r));
	}

	/**
	 * 取异常最内层信息。
	 *
	 * @param error 异常
	 * @return 简短描述
	 */
	private static String rootMessage(Throwable error) {
		Throwable current = error;
		while (current.getCause() != null && current.getCause() != current) {
			current = current.getCause();
		}
		return current.getMessage() == null ? current.getClass().getSimpleName() : current.getMessage();
	}

	/**
	 * 一条对话消息。
	 */
	private static final class Message {

		private final boolean user;
		private String text;

		/**
		 * 创建消息。
		 *
		 * @param user 是否为用户发言
		 * @param text 内容
		 */
		Message(boolean user, String text) {
			this.user = user;
			this.text = text;
		}
	}
}
