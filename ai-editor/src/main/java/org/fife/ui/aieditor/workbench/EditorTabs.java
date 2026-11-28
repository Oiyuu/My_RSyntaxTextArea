/*
 * This library is distributed under a modified BSD license.  See the included
 * LICENSE file for details.
 */
package org.fife.ui.aieditor.workbench;

import org.fife.ui.aieditor.EditorPanel;
import org.fife.ui.aieditor.StatusBar;
import org.fife.ui.aieditor.ai.AiAssistant;
import org.fife.ui.aieditor.prefs.EditorPreferences;

import javax.swing.JFileChooser;
import javax.swing.JOptionPane;
import javax.swing.JTabbedPane;
import javax.swing.SwingWorker;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * 多标签编辑区。
 *
 * <p>负责标签的增删、文件的打开与保存、脏标记维护。文件读取分两条路径：
 * 小于阈值的文件在 EDT 上直接读（几百 KB 的读取通常在毫秒级，异步反而更慢）；
 * 超过阈值的走 {@link SwingWorker}，并在加载期间给出提示，避免打开大文件时界面假死。</p>
 *
 * @author Oiyuu
 * @version 0.3.0
 */
public final class EditorTabs extends JTabbedPane {

	private static final long serialVersionUID = 1L;

	/** 超过该大小改用后台线程加载。 */
	private static final long LARGE_FILE_BYTES = 2L * 1024 * 1024;

	private final AiAssistant assistant;
	private final EditorPreferences preferences;
	private final StatusBar statusBar;
	private final List<EditorTab> tabs = new ArrayList<>();

	private int untitledCounter;
	private Consumer<EditorTab> activeTabListener = tab -> { };

	/**
	 * 创建多标签编辑区。必须在 EDT 上调用。
	 *
	 * @param assistant AI 门面，不可为 {@code null}
	 * @param preferences 界面偏好，不可为 {@code null}
	 * @param statusBar 状态栏，不可为 {@code null}
	 */
	public EditorTabs(AiAssistant assistant, EditorPreferences preferences, StatusBar statusBar) {
		this.assistant = assistant;
		this.preferences = preferences;
		this.statusBar = statusBar;
		setTabLayoutPolicy(SCROLL_TAB_LAYOUT);
		addChangeListener(event -> onTabChanged());
	}

	/**
	 * 新建一个空白标签。
	 *
	 * @return 新建的标签
	 */
	public EditorTab newTab() {
		String name = "未命名 " + (++untitledCounter);
		EditorTab tab = createTab(name);
		tabs.add(tab);
		addTab(tab.getTitle(), tab.getPanel());
		setSelectedComponent(tab.getPanel());
		tab.getPanel().focusEditor();
		return tab;
	}

	/**
	 * 用给定文本填充当前标签，并清除脏标记。用于首次启动时展示示例代码。
	 *
	 * @param text 文本内容
	 */
	public void setActiveText(String text) {
		EditorTab tab = getActiveTab();
		if (tab == null) {
			tab = newTab();
		}
		tab.getPanel().loadText(text);
		tab.setDirty(false);
		updateTitle(tab);
	}

	/**
	 * 创建标签并安装脏标记监听。
	 *
	 * @param name 未命名时的显示名
	 * @return 标签对象
	 */
	private EditorTab createTab(String name) {
		EditorPanel panel = new EditorPanel(assistant, preferences, statusBar::setMessage);
		EditorTab tab = new EditorTab(panel, name);
		panel.getTextArea().getDocument().addDocumentListener(new DocumentListener() {
			@Override
			public void insertUpdate(DocumentEvent event) {
				markDirty(tab);
			}

			@Override
			public void removeUpdate(DocumentEvent event) {
				markDirty(tab);
			}

			@Override
			public void changedUpdate(DocumentEvent event) {
				markDirty(tab);
			}
		});
		return tab;
	}

	/**
	 * 标记标签为已修改并刷新标题。
	 *
	 * @param tab 标签
	 */
	private void markDirty(EditorTab tab) {
		if (!tab.isDirty()) {
			tab.setDirty(true);
			updateTitle(tab);
		}
	}

	/**
	 * 刷新标签标题与提示。
	 *
	 * @param tab 标签
	 */
	private void updateTitle(EditorTab tab) {
		int index = indexOfComponent(tab.getPanel());
		if (index >= 0) {
			setTitleAt(index, tab.getTitle());
			setToolTipTextAt(index, tab.getToolTipText());
		}
	}

	/**
	 * 打开一个文件；已打开时直接切换过去。
	 *
	 * @param file 文件
	 */
	public void openFile(File file) {
		if (file == null || !file.isFile()) {
			return;
		}
		EditorTab existing = findByFile(file);
		if (existing != null) {
			setSelectedComponent(existing.getPanel());
			return;
		}
		if (file.length() > LARGE_FILE_BYTES) {
			int choice = JOptionPane.showConfirmDialog(this,
					"文件较大（" + (file.length() / 1024 / 1024) + " MB），打开可能需要几秒，是否继续？",
					"打开大文件", JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE);
			if (choice != JOptionPane.YES_OPTION) {
				return;
			}
			loadAsync(file);
			return;
		}
		try {
			String text = readText(file);
			EditorTab tab = createTab(file.getName());
			tabs.add(tab);
			addTab(tab.getTitle(), tab.getPanel());
			tab.bind(file, text);
			updateTitle(tab);
			setSelectedComponent(tab.getPanel());
			statusBar.setMessage("已打开 " + file.getName() + "（" + text.length() + " 字符）");
		}
		catch (IOException ex) {
			showError("无法打开文件：" + file.getName(), ex);
		}
	}

	/**
	 * 在后台加载大文件。
	 *
	 * @param file 文件
	 */
	private void loadAsync(File file) {
		statusBar.setMessage("正在加载 " + file.getName() + " …");
		new SwingWorker<String, Void>() {
			@Override
			protected String doInBackground() throws Exception {
				return readText(file);
			}

			@Override
			protected void done() {
				try {
					String text = get();
					EditorTab tab = createTab(file.getName());
					tabs.add(tab);
					addTab(tab.getTitle(), tab.getPanel());
					tab.bind(file, text);
					updateTitle(tab);
					setSelectedComponent(tab.getPanel());
					statusBar.setMessage("已打开 " + file.getName() + "（" + text.length() + " 字符）");
				}
				catch (Exception ex) {
					showError("无法打开文件：" + file.getName(), ex);
				}
			}
		}.execute();
	}

	/**
	 * 读取文件文本，按 UTF-8 解码并去掉 BOM。
	 *
	 * @param file 文件
	 * @return 文本
	 * @throws IOException 读取失败
	 */
	private static String readText(File file) throws IOException {
		String text = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
		if (!text.isEmpty() && text.charAt(0) == '\uFEFF') {
			text = text.substring(1);
		}
		return text;
	}

	/**
	 * 按文件查找已打开的标签。
	 *
	 * @param file 文件
	 * @return 标签；未打开时返回 {@code null}
	 */
	private EditorTab findByFile(File file) {
		for (EditorTab tab : tabs) {
			File opened = tab.getFile();
			if (opened != null && opened.getAbsolutePath().equals(file.getAbsolutePath())) {
				return tab;
			}
		}
		return null;
	}

	/**
	 * 返回当前标签。
	 *
	 * @return 标签；没有标签时返回 {@code null}
	 */
	public EditorTab getActiveTab() {
		int index = getSelectedIndex();
		if (index < 0 || index >= tabs.size()) {
			return null;
		}
		return tabs.get(index);
	}

	/**
	 * 返回全部标签。
	 *
	 * @return 标签列表
	 */
	public List<EditorTab> getTabs() {
		return new ArrayList<>(tabs);
	}

	/**
	 * 保存当前标签；未关联文件时转入另存为。
	 *
	 * @return 保存成功返回 {@code true}
	 */
	public boolean saveActive() {
		EditorTab tab = getActiveTab();
		if (tab == null) {
			return false;
		}
		if (tab.getFile() == null) {
			return saveActiveAs();
		}
		try {
			tab.save();
			updateTitle(tab);
			statusBar.setMessage("已保存 " + tab.getFile().getName());
			return true;
		}
		catch (IOException ex) {
			showError("保存失败：" + tab.getFile().getName(), ex);
			return false;
		}
	}

	/**
	 * 另存当前标签。
	 *
	 * @return 保存成功返回 {@code true}
	 */
	public boolean saveActiveAs() {
		EditorTab tab = getActiveTab();
		if (tab == null) {
			return false;
		}
		JFileChooser chooser = new JFileChooser();
		chooser.setDialogTitle("另存为");
		File directory = tab.getFile() == null ? defaultDirectory() : tab.getFile().getParentFile();
		if (directory != null && directory.isDirectory()) {
			chooser.setCurrentDirectory(directory);
		}
		chooser.setSelectedFile(tab.getFile() != null ? tab.getFile() :
				new File(directory, tab.getTitle().replace("*", "").trim() + ".java"));
		if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
			return false;
		}
		File target = chooser.getSelectedFile();
		if (target.exists()) {
			int choice = JOptionPane.showConfirmDialog(this, "文件已存在，是否覆盖？", "确认覆盖",
					JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
			if (choice != JOptionPane.YES_OPTION) {
				return false;
			}
		}
		try {
			tab.saveAs(target);
			preferences.setLastDirectory(target.getParent());
			updateTitle(tab);
			statusBar.setMessage("已保存 " + target.getName());
			return true;
		}
		catch (IOException ex) {
			showError("保存失败：" + target.getName(), ex);
			return false;
		}
	}

	/**
	 * 返回默认的起始目录。
	 *
	 * @return 目录
	 */
	private File defaultDirectory() {
		String last = preferences.getLastDirectory();
		if (last != null && !last.isEmpty()) {
			File directory = new File(last);
			if (directory.isDirectory()) {
				return directory;
			}
		}
		return new File(System.getProperty("user.home", "."));
	}

	/**
	 * 关闭当前标签，关闭前处理未保存修改。
	 *
	 * @return 已关闭返回 {@code true}
	 */
	public boolean closeActive() {
		EditorTab tab = getActiveTab();
		if (tab == null) {
			return true;
		}
		if (tab.isDirty()) {
			int choice = JOptionPane.showConfirmDialog(this,
					"「" + tab.getTitle() + "」有未保存的修改，是否保存？", "关闭确认",
					JOptionPane.YES_NO_CANCEL_OPTION, JOptionPane.QUESTION_MESSAGE);
			if (choice == JOptionPane.CANCEL_OPTION || choice == JOptionPane.CLOSED_OPTION) {
				return false;
			}
			if (choice == JOptionPane.YES_OPTION && !saveActive()) {
				return false;
			}
		}
		tabs.remove(tab);
		remove(tab.getPanel());
		if (tabs.isEmpty()) {
			newTab();
		}
		return true;
	}

	/**
	 * 遍历全部标签应用主题。
	 *
	 * @param themeId 主题标识
	 */
	public void applyTheme(String themeId) {
		for (EditorTab tab : tabs) {
			tab.getPanel().applyTheme(themeId);
		}
	}

	/**
	 * 设置全部标签的自动换行。
	 *
	 * @param enabled 启用则为 {@code true}
	 */
	public void setLineWrap(boolean enabled) {
		for (EditorTab tab : tabs) {
			tab.getPanel().setLineWrapEnabled(enabled);
		}
	}

	/**
	 * 设置全部标签的行号显示。
	 *
	 * @param enabled 显示则为 {@code true}
	 */
	public void setLineNumbers(boolean enabled) {
		for (EditorTab tab : tabs) {
			tab.getPanel().setLineNumbersEnabled(enabled);
		}
	}

	/**
	 * 设置全部标签的 AI 审查开关。
	 *
	 * @param enabled 启用则为 {@code true}
	 */
	public void setAiReviewEnabled(boolean enabled) {
		for (EditorTab tab : tabs) {
			tab.getPanel().setAiReviewEnabled(enabled);
		}
	}

	/**
	 * 设置全部标签的行内补全开关。
	 *
	 * @param enabled 启用则为 {@code true}
	 */
	public void setGhostTextEnabled(boolean enabled) {
		for (EditorTab tab : tabs) {
			tab.getPanel().setGhostTextEnabled(enabled);
		}
	}

	/**
	 * 对当前标签立即发起审查。
	 */
	public void reviewActive() {
		EditorTab tab = getActiveTab();
		if (tab != null) {
			tab.getPanel().reviewNow();
		}
	}

	/**
	 * 返回当前文档全文。
	 *
	 * @return 文本；无标签时返回空字符串
	 */
	public String getActiveText() {
		EditorTab tab = getActiveTab();
		return tab == null ? "" : tab.getPanel().getText();
	}

	/**
	 * 返回当前选中的文本。
	 *
	 * @return 选中内容；无选中时返回空字符串
	 */
	public String getSelectedText() {
		EditorTab tab = getActiveTab();
		return tab == null ? "" : tab.getPanel().getSelectedTextOrEmpty();
	}

	/**
	 * 设置当前标签变化的监听器。
	 *
	 * @param listener 监听器，不可为 {@code null}
	 */
	public void setActiveTabListener(Consumer<EditorTab> listener) {
		this.activeTabListener = listener == null ? tab -> { } : listener;
	}

	/**
	 * 标签切换时刷新状态栏。
	 */
	private void onTabChanged() {
		EditorTab tab = getActiveTab();
		if (tab != null) {
			statusBar.attachTo(tab.getPanel().getTextArea());
		}
		activeTabListener.accept(tab);
	}

	/**
	 * 弹出错误提示。
	 *
	 * @param message 说明
	 * @param error 异常
	 */
	private void showError(String message, Exception error) {
		statusBar.setMessage(message);
		JOptionPane.showMessageDialog(this, message + "\n" + error.getMessage(),
				"出错了", JOptionPane.ERROR_MESSAGE);
	}

	/**
	 * 返回底层 AI 门面。
	 *
	 * @return AI 门面
	 */
	public AiAssistant getAssistant() {
		return assistant;
	}
}
