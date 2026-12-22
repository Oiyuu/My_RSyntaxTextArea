/*
 * This library is distributed under a modified BSD license.  See the included
 * LICENSE file for details.
 */
package org.fife.ui.aieditor;

import org.fife.ui.aieditor.ai.AiAssistant;
import org.fife.ui.aieditor.ai.ui.AiReviewParser;
import org.fife.ui.aieditor.ai.ui.GhostTextArea;
import org.fife.ui.aieditor.ai.ui.GhostTextController;
import org.fife.ui.aieditor.ai.ui.HoverExplainController;
import org.fife.ui.aieditor.prefs.EditorPreferences;
import org.fife.ui.aieditor.theme.ThemeManager;
import org.fife.ui.rsyntaxtextarea.ErrorStrip;
import org.fife.ui.rsyntaxtextarea.SyntaxConstants;
import org.fife.ui.rsyntaxtextarea.Theme;
import org.fife.ui.rtextarea.RTextScrollPane;

import javax.swing.BorderFactory;
import javax.swing.JPanel;
import java.awt.BorderLayout;
import java.awt.Font;
import java.util.function.Consumer;

/**
 * 单个编辑器视图，包含一个 {@link GhostTextArea} 及其滚动容器与错误条。
 *
 * <p>本类是三类 AI 能力的装配点：</p>
 * <ul>
 *   <li>{@link AiReviewParser} 挂到编辑区，审查结果自动出现在波浪线与 ErrorStrip 上；</li>
 *   <li>{@link GhostTextController} 负责行内补全的状态机与按键；</li>
 *   <li>{@link HoverExplainController} 负责悬浮解释。</li>
 * </ul>
 *
 * <p>这些能力都做成「可开关」的实例方法，而不是在构造时写死，
 * 因为用户可能只想用其中一部分，且关闭后应立刻清掉已有标注。</p>
 *
 * @author Oiyuu
 * @version 0.3.0
 */
public class EditorPanel extends JPanel {

	private static final long serialVersionUID = 1L;

	private final GhostTextArea textArea;
	private final RTextScrollPane scrollPane;
	private final ErrorStrip errorStrip;
	private final AiReviewParser reviewParser;
	private final GhostTextController ghostController;
	private final HoverExplainController hoverController;
	private final EditorPreferences preferences;

	/**
	 * 创建编辑器面板。必须在 EDT 上调用。
	 *
	 * @param assistant AI 门面，不可为 {@code null}
	 * @param preferences 界面偏好，不可为 {@code null}
	 * @param statusConsumer 状态提示回调，可为 {@code null}
	 */
	public EditorPanel(AiAssistant assistant, EditorPreferences preferences, Consumer<String> statusConsumer) {
		super(new BorderLayout());
		this.preferences = preferences;
		this.textArea = createTextArea();
		this.scrollPane = new RTextScrollPane(textArea);
		this.errorStrip = new ErrorStrip(textArea);
		this.errorStrip.setOpaque(true);

		add(scrollPane, BorderLayout.CENTER);
		add(errorStrip, BorderLayout.LINE_END);
		setBorder(BorderFactory.createEmptyBorder());

		this.reviewParser = new AiReviewParser(assistant, textArea, statusConsumer);
		textArea.addParser(reviewParser);
		this.ghostController = new GhostTextController(textArea, assistant, statusConsumer);
		this.hoverController = new HoverExplainController(textArea, assistant);

		scrollPane.setLineNumbersEnabled(preferences.isLineNumbers());
		ghostController.setEnabled(preferences.isGhostTextEnabled());
		setLineWrapEnabled(preferences.isLineWrap());
		applyTheme(preferences.getThemeName());
	}

	/**
	 * 创建并配置编辑组件。
	 *
	 * 代码编辑器默认关闭自动换行：换行会让屏幕坐标与模型坐标不再一一对应，
	 * 幽灵文本的定位会因此变得不可靠。
	 *
	 * @return 已配置好的文本区域
	 */
	private GhostTextArea createTextArea() {
		GhostTextArea area = new GhostTextArea();
		area.setSyntaxEditingStyle(SyntaxConstants.SYNTAX_STYLE_JAVA);
		area.setCodeFoldingEnabled(true);
		area.setAntiAliasingEnabled(true);
		area.setLineWrap(false);
		area.setTabsEmulated(true);
		area.setTabSize(preferences.getTabSize());
		area.setFont(area.getFont().deriveFont(Font.PLAIN, (float) preferences.getFontSize()));
		return area;
	}

	/**
	 * 返回本面板的编辑组件。
	 *
	 * @return 文本区域，永不为 {@code null}
	 */
	public GhostTextArea getTextArea() {
		return textArea;
	}

	/**
	 * 设置是否启用自动换行。
	 *
	 * @param enabled 若为 {@code true} 则按窗口宽度自动换行
	 */
	public void setLineWrapEnabled(boolean enabled) {
		textArea.setLineWrap(enabled);
		if (enabled) {
			ghostController.setEnabled(false);
		}
	}

	/**
	 * 返回当前是否启用了自动换行。
	 *
	 * @return 启用时返回 {@code true}
	 */
	public boolean isLineWrapEnabled() {
		return textArea.getLineWrap();
	}

	/**
	 * 设置是否显示行号。
	 *
	 * @param enabled 显示则为 {@code true}
	 */
	public void setLineNumbersEnabled(boolean enabled) {
		scrollPane.setLineNumbersEnabled(enabled);
	}

	/**
	 * 用给定文本替换文档内容，并重置撤销历史。
	 *
	 * @param text 要显示的文本
	 */
	public void loadText(String text) {
		ghostController.suspend();
		textArea.setText(text == null ? "" : text);
		textArea.discardAllEdits();
		textArea.setCaretPosition(0);
		textArea.clearGhostText();
	}

	/**
	 * 返回当前文档全文。
	 *
	 * @return 文本内容
	 */
	public String getText() {
		return textArea.getText();
	}

	/**
	 * 返回选中的文本。
	 *
	 * @return 选中内容；未选中时返回空字符串
	 */
	public String getSelectedTextOrEmpty() {
		String selected = textArea.getSelectedText();
		return selected == null ? "" : selected;
	}

	/**
	 * 让编辑区获得焦点。
	 */
	public void focusEditor() {
		textArea.requestFocusInWindow();
	}

	/**
	 * 立即触发一次 AI 审查。
	 */
	public void reviewNow() {
		reviewParser.reviewNow();
	}

	/**
	 * 立即请求一次行内补全。
	 */
	public void triggerCompletion() {
		ghostController.triggerNow();
	}

	/**
	 * 启用或停用 AI 审查。
	 *
	 * @param enabled 启用则为 {@code true}
	 */
	public void setAiReviewEnabled(boolean enabled) {
		reviewParser.setEnabled(enabled);
		if (enabled) {
			reviewParser.reviewNow();
		}
		else {
			reviewParser.clearResults();
		}
	}

	/**
	 * 返回是否启用 AI 审查。
	 *
	 * @return 启用时返回 {@code true}
	 */
	public boolean isAiReviewEnabled() {
		return reviewParser.isEnabled();
	}

	/**
	 * 启用或停用行内补全。
	 *
	 * @param enabled 启用则为 {@code true}
	 */
	public void setGhostTextEnabled(boolean enabled) {
		ghostController.setEnabled(enabled);
	}

	/**
	 * 返回是否启用行内补全。
	 *
	 * @return 启用时返回 {@code true}
	 */
	public boolean isGhostTextEnabled() {
		return ghostController.isEnabled();
	}

	/**
	 * 清空悬浮解释缓存。
	 */
	public void clearExplainCache() {
		hoverController.clearCache();
	}

	/**
	 * 应用主题。
	 *
	 * @param themeId 主题标识
	 */
	public void applyTheme(String themeId) {
		Theme theme = ThemeManager.load(themeId);
		theme.apply(textArea);
		applyFontSize();
		setBackground(theme.bgColor);
		scrollPane.setBackground(theme.bgColor);
		scrollPane.getViewport().setBackground(theme.bgColor);
		errorStrip.setBackground(theme.bgColor);
		errorStrip.setForeground(textArea.getForeground());
		errorStrip.repaint();
	}

	/**
	 * 按偏好中的字号重新设置字体。
	 */
	public void applyFontSize() {
		Font base = textArea.getFont();
		textArea.setFont(base.deriveFont(Font.PLAIN, (float) preferences.getFontSize()));
	}
}
