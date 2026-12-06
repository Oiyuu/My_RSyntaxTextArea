/*
 * This library is distributed under a modified BSD license.  See the included
 * LICENSE file for details.
 */
package org.fife.ui.aieditor.ai.ui;

import org.fife.ui.aieditor.ai.AiAssistant;

import javax.swing.AbstractAction;
import javax.swing.Action;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.event.CaretEvent;
import javax.swing.event.CaretListener;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.BadLocationException;
import java.awt.event.ActionEvent;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.KeyEvent;
import java.util.function.Consumer;

/**
 * 行内补全控制器，负责状态机、去抖、按键绑定与异步结果落屏。
 *
 * <p>状态机只有四个状态，但边界条件不少：</p>
 *
 * <ul>
 *   <li>{@code IDLE}：静止，等待用户输入；</li>
 *   <li>{@code PENDING}：已发出请求，尚未返回；此时若光标移动或文档变化，
 *       结果必须作废，否则补全会插到错误位置；</li>
 *   <li>{@code VISIBLE}：幽灵文本已显示，等待 Tab 采纳或 Esc 取消；</li>
 *   <li>{@code STALE}：请求已作废，仅用于区分「没请求」与「请求过期」。</li>
 * </ul>
 *
 * <p>另外两条硬约束写死在代码里：自动换行开启时直接禁用（屏幕坐标与模型坐标
 * 不再一一对应，幽灵文本会画错位置）；采纳后进入短暂冷却，避免连续弹出建议。</p>
 *
 * @author Oiyuu
 * @version 0.3.0
 */
public final class GhostTextController {

	/** 停止输入多久之后发起补全请求。 */
	private static final int DEBOUNCE_MS = 450;

	/** 采纳之后冷却多久，避免立刻弹出下一条建议。 */
	private static final long COOLDOWN_MS = 900;

	/** 上下文取光标前后的行数。 */
	private static final int CONTEXT_LINES = 20;

	private enum State {
		IDLE, PENDING, VISIBLE, STALE
	}

	private final GhostTextArea textArea;
	private final AiAssistant assistant;
	private final Consumer<String> statusConsumer;
	private final Timer debounce;
	private final Action tabAction;

	private State state = State.IDLE;
	private long generation;
	private long cooldownUntil;
	private int requestOffset = -1;
	private String currentSuggestion = "";
	private boolean enabled = true;

	/**
	 * 安装控制器。
	 *
	 * @param textArea 目标编辑区，不可为 {@code null}
	 * @param assistant AI 门面，不可为 {@code null}
	 * @param statusConsumer 状态提示回调，可为 {@code null}
	 */
	public GhostTextController(GhostTextArea textArea, AiAssistant assistant, Consumer<String> statusConsumer) {
		this.textArea = textArea;
		this.assistant = assistant;
		this.statusConsumer = statusConsumer;
		this.debounce = new Timer(DEBOUNCE_MS, event -> requestCompletion());
		this.debounce.setRepeats(false);
		this.tabAction = new AbstractAction() {
			private static final long serialVersionUID = 1L;

			@Override
			public void actionPerformed(ActionEvent event) {
				if (state == State.VISIBLE) {
					acceptSuggestion();
				}
				else {
					textArea.replaceSelection("\t");
				}
			}
		};
		installListeners();
		installKeyBindings();
	}

	/**
	 * 安装文档、光标与焦点监听。
	 */
	private void installListeners() {
		textArea.getDocument().addDocumentListener(new DocumentListener() {
			@Override
			public void insertUpdate(DocumentEvent event) {
				onDocumentChanged();
			}

			@Override
			public void removeUpdate(DocumentEvent event) {
				onDocumentChanged();
			}

			@Override
			public void changedUpdate(DocumentEvent event) {
				onDocumentChanged();
			}
		});
		textArea.addCaretListener(new CaretListener() {
			@Override
			public void caretUpdate(CaretEvent event) {
				onCaretMoved();
			}
		});
		textArea.addFocusListener(new FocusAdapter() {
			@Override
			public void focusLost(FocusEvent event) {
				dismiss();
			}
		});
	}

	/**
	 * 绑定 Tab 与 Esc。Tab 需要接管默认行为，因此保存并在需要时让位。
	 */
	private void installKeyBindings() {
		KeyStroke tabKey = KeyStroke.getKeyStroke(KeyEvent.VK_TAB, 0);
		textArea.getInputMap().put(tabKey, "aiGhostTab");
		textArea.getActionMap().put("aiGhostTab", tabAction);
		textArea.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "aiGhostDismiss");
		textArea.getActionMap().put("aiGhostDismiss", new AbstractAction() {
			private static final long serialVersionUID = 1L;

			@Override
			public void actionPerformed(ActionEvent event) {
				if (state == State.VISIBLE) {
					dismiss();
					notifyStatus("已取消补全");
				}
			}
		});
	}

	/**
	 * 文档变化时的处理：清除旧建议并重新计时。
	 */
	private void onDocumentChanged() {
		if (state == State.VISIBLE || state == State.PENDING) {
			generation++;
			state = State.IDLE;
			currentSuggestion = "";
			textArea.clearGhostText();
		}
		if (!enabled || System.currentTimeMillis() < cooldownUntil) {
			return;
		}
		if (textArea.getLineWrap()) {
			return;
		}
		debounce.restart();
	}

	/**
	 * 光标移动时的处理：建议位置失效则作废。
	 */
	private void onCaretMoved() {
		if (state == State.VISIBLE && textArea.getCaretPosition() != requestOffset) {
			dismiss();
		}
		else if (state == State.PENDING && textArea.getCaretPosition() != requestOffset) {
			state = State.STALE;
			generation++;
		}
	}

	/**
	 * 发起一次补全请求。
	 */
	private void requestCompletion() {
		if (!enabled || !textArea.isFocusOwner() || textArea.getLineWrap()) {
			return;
		}
		if (textArea.getSelectionStart() != textArea.getSelectionEnd()) {
			return;
		}
		int caret = textArea.getCaretPosition();
		try {
			int line = textArea.getLineOfOffset(caret);
			int lineStart = textArea.getLineStartOffset(line);
			String prefix = textArea.getText(lineStart, caret - lineStart);
			if (prefix.trim().isEmpty()) {
				return;
			}
			String context = contextAround(caret);
			long token = ++generation;
			requestOffset = caret;
			state = State.PENDING;
			assistant.complete(prefix, context, textArea.getSyntaxEditingStyle())
					.whenComplete((suggestion, error) -> SwingUtilities.invokeLater(
							() -> finishCompletion(token, suggestion, error)));
		}
		catch (BadLocationException ex) {
			// 文档正在变化，本次放弃即可。
			state = State.IDLE;
		}
	}

	/**
	 * 在 EDT 上接收补全结果。
	 *
	 * @param token 请求代次
	 * @param suggestion 补全文本
	 * @param error 失败原因
	 */
	private void finishCompletion(long token, String suggestion, Throwable error) {
		if (token != generation || state != State.PENDING) {
			return;
		}
		if (error != null) {
			state = State.IDLE;
			return;
		}
		if (!textArea.isFocusOwner() || textArea.getCaretPosition() != requestOffset) {
			state = State.IDLE;
			return;
		}
		String cleaned = suggestion == null ? "" : suggestion.trim();
		if (cleaned.isEmpty() || duplicatesWhatFollows(cleaned)) {
			state = State.IDLE;
			return;
		}
		currentSuggestion = cleaned;
		textArea.setGhostText(cleaned, requestOffset);
		state = State.VISIBLE;
		notifyStatus("AI 补全建议已就绪，Tab 采纳，Esc 取消");
	}

	/**
	 * 判断建议是否与光标后已有的文本重复。
	 *
	 * @param suggestion 建议文本
	 * @return 重复时返回 {@code true}
	 */
	private boolean duplicatesWhatFollows(String suggestion) {
		int caret = textArea.getCaretPosition();
		try {
			int line = textArea.getLineOfOffset(caret);
			int lineEnd = textArea.getLineEndOffset(line);
			String rest = textArea.getText(caret, Math.max(0, lineEnd - caret)).trim();
			return !rest.isEmpty() && rest.startsWith(suggestion.trim());
		}
		catch (BadLocationException ex) {
			return false;
		}
	}

	/**
	 * 采纳当前建议。
	 */
	private void acceptSuggestion() {
		if (currentSuggestion == null || currentSuggestion.isEmpty()) {
			return;
		}
		String suggestion = currentSuggestion;
		generation++;
		state = State.IDLE;
		currentSuggestion = "";
		cooldownUntil = System.currentTimeMillis() + COOLDOWN_MS;
		textArea.clearGhostText();
		textArea.replaceSelection(suggestion);
		notifyStatus("已采纳 AI 补全");
	}

	/**
	 * 取消当前建议。
	 */
	private void dismiss() {
		generation++;
		state = State.IDLE;
		currentSuggestion = "";
		requestOffset = -1;
		textArea.clearGhostText();
	}

	/**
	 * 立即请求一次补全，供菜单项与快捷键使用。
	 */
	public void triggerNow() {
		debounce.stop();
		requestCompletion();
	}

	/**
	 * 临时挂起补全，用于批量加载文件后避免立即弹建议。
	 */
	public void suspend() {
		dismiss();
		cooldownUntil = System.currentTimeMillis() + COOLDOWN_MS;
	}

	/**
	 * 启用或停用行内补全。
	 *
	 * @param enabled 启用则为 {@code true}
	 */
	public void setEnabled(boolean enabled) {
		this.enabled = enabled;
		if (!enabled) {
			debounce.stop();
			dismiss();
		}
	}

	/**
	 * 返回是否启用行内补全。
	 *
	 * @return 启用时返回 {@code true}
	 */
	public boolean isEnabled() {
		return enabled;
	}

	/**
	 * 返回当前状态名，供测试与状态栏使用。
	 *
	 * @return 状态名
	 */
	public String getStateName() {
		return state.name();
	}

	/**
	 * 取光标附近的上下文文本。
	 *
	 * @param caret 光标偏移
	 * @return 上下文文本
	 */
	private String contextAround(int caret) {
		try {
			int line = textArea.getLineOfOffset(caret);
			int first = Math.max(0, line - CONTEXT_LINES);
			int last = Math.min(textArea.getLineCount() - 1, line + CONTEXT_LINES);
			int start = textArea.getLineStartOffset(first);
			int end = textArea.getLineEndOffset(last);
			return textArea.getText(start, end - start);
		}
		catch (BadLocationException ex) {
			return "";
		}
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
}
