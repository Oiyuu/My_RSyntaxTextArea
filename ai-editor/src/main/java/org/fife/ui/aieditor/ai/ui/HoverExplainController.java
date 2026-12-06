/*
 * This library is distributed under a modified BSD license.  See the included
 * LICENSE file for details.
 */
package org.fife.ui.aieditor.ai.ui;

import org.fife.ui.aieditor.ai.AiAssistant;
import org.fife.ui.aieditor.ai.MarkdownRenderer;
import org.fife.ui.rsyntaxtextarea.RSyntaxTextArea;
import org.fife.ui.rsyntaxtextarea.focusabletip.FocusableTip;

import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.text.BadLocationException;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseMotionAdapter;
import java.util.HashMap;
import java.util.Map;

/**
 * 悬浮解释：鼠标在标识符上停留一段时间后，弹出 AI 生成的说明。
 *
 * <p>两个细节决定这个功能是否好用：</p>
 *
 * <ul>
 *   <li><strong>停留时间</strong>——太短会在用户只是划过的路径上频繁弹窗，
 *       太长又让人以为没有这个功能。700 毫秒是折中值。</li>
 *   <li><strong>缓存</strong>——同一个标识符只请求一次。没有缓存时，
 *       鼠标在变量名上轻微抖动就会重复调用模型，既费钱又会让提示框闪烁。</li>
 * </ul>
 *
 * @author Oiyuu
 * @version 0.3.0
 */
public final class HoverExplainController {

	/** 鼠标停留多久后触发解释。 */
	private static final int DWELL_MS = 700;

	/** 标识符最大长度，防止把整行代码当成一个词。 */
	private static final int MAX_WORD_LENGTH = 40;

	private final AiAssistant assistant;
	private final RSyntaxTextArea textArea;
	private final FocusableTip tip;
	private final Timer timer;
	private final Map<String, String> cache = new HashMap<>();

	private MouseEvent lastEvent;
	private long generation;

	/**
	 * 安装悬浮解释。
	 *
	 * @param textArea 目标编辑区，不可为 {@code null}
	 * @param assistant AI 门面，不可为 {@code null}
	 */
	public HoverExplainController(RSyntaxTextArea textArea, AiAssistant assistant) {
		this.textArea = textArea;
		this.assistant = assistant;
		this.tip = new FocusableTip(textArea, null);
		this.tip.setMaxSize(new java.awt.Dimension(380, 260));
		this.timer = new Timer(DWELL_MS, event -> explain());
		this.timer.setRepeats(false);
		installListeners();
	}

	/**
	 * 安装鼠标监听。
	 */
	private void installListeners() {
		textArea.addMouseMotionListener(new MouseMotionAdapter() {
			@Override
			public void mouseMoved(MouseEvent event) {
				if (textArea.getSelectionStart() != textArea.getSelectionEnd()) {
					timer.stop();
					return;
				}
				lastEvent = event;
				timer.restart();
			}
		});
		textArea.addMouseListener(new MouseAdapter() {
			@Override
			public void mouseExited(MouseEvent event) {
				timer.stop();
				lastEvent = null;
			}
		});
	}

	/**
	 * 取词并发起解释请求。
	 */
	private void explain() {
		if (lastEvent == null || !textArea.isShowing()) {
			return;
		}
		int offset = textArea.viewToModel2D(lastEvent.getPoint());
		String word = wordAt(offset);
		if (word == null) {
			return;
		}
		String cached = cache.get(word);
		if (cached != null) {
			show(cached);
			return;
		}
		long token = ++generation;
		assistant.explain(word, textArea.getSyntaxEditingStyle()).whenComplete((text, error) ->
				SwingUtilities.invokeLater(() -> {
					if (token != generation || error != null || text == null || text.trim().isEmpty()) {
						return;
					}
					String html = MarkdownRenderer.toHtml(text);
					cache.put(word, html);
					show(html);
				}));
	}

	/**
	 * 显示提示框。
	 *
	 * @param html HTML 片段
	 */
	private void show(String html) {
		if (lastEvent == null || html.isEmpty()) {
			return;
		}
		String document = "<html><body style='width:300px;font-family:Microsoft YaHei UI,Segoe UI;" +
				"font-size:12px;'>" + html + "</body></html>";
		tip.toolTipRequested(lastEvent, document);
	}

	/**
	 * 取指定偏移处的标识符。
	 *
	 * @param offset 文档偏移
	 * @return 标识符；不在标识符上或长度不足时返回 {@code null}
	 */
	private String wordAt(int offset) {
		try {
			if (offset < 0 || offset >= textArea.getDocument().getLength()) {
				return null;
			}
			String text = textArea.getDocument().getText(0, textArea.getDocument().getLength());
			int start = offset;
			while (start > 0 && Character.isJavaIdentifierPart(text.charAt(start - 1))) {
				start--;
			}
			int end = offset;
			while (end < text.length() && Character.isJavaIdentifierPart(text.charAt(end))) {
				end++;
			}
			if (end - start < 3 || end - start > MAX_WORD_LENGTH) {
				return null;
			}
			String word = text.substring(start, end);
			if (!Character.isJavaIdentifierStart(word.charAt(0))) {
				return null;
			}
			return word;
		}
		catch (BadLocationException ex) {
			return null;
		}
	}

	/**
	 * 清空解释缓存，用于切换文件后避免串味。
	 */
	public void clearCache() {
		cache.clear();
	}
}
