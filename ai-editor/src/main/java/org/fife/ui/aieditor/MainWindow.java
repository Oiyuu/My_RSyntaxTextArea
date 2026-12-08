/*
 * This library is distributed under a modified BSD license.  See the included
 * LICENSE file for details.
 */
package org.fife.ui.aieditor;

import org.fife.ui.aieditor.ai.AiAssistant;
import org.fife.ui.aieditor.ai.ui.AiChatPanel;
import org.fife.ui.aieditor.config.AiConfig;
import org.fife.ui.aieditor.config.AiConfigStore;
import org.fife.ui.aieditor.prefs.EditorPreferences;
import org.fife.ui.aieditor.prefs.PreferencesStore;
import org.fife.ui.aieditor.theme.ThemeManager;
import org.fife.ui.aieditor.workbench.EditorTab;
import org.fife.ui.aieditor.workbench.EditorTabs;
import org.fife.ui.aieditor.workbench.FileTreePanel;
import org.fife.ui.rsyntaxtextarea.Theme;
import org.fife.ui.rtextarea.RTextAreaEditorKit;

import javax.swing.Action;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JRadioButtonMenuItem;
import javax.swing.JSplitPane;
import javax.swing.JToolBar;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;
import javax.swing.text.DefaultEditorKit;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.Toolkit;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.KeyEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * AI 编辑器的主窗口：装配菜单、工具栏、文件树、多标签编辑区、AI 侧栏与状态栏。
 *
 * <p>第三阶段把此前预留的三个挂载点全部接上：文件树与多标签（#12）、
 * 主题与偏好（#13）、AI 审查 / 补全 / 对话（#16—#18）。主窗口本身不实现业务，
 * 只负责把组件拼起来并把用户操作转发给对应的控制器。</p>
 *
 * @author Oiyuu
 * @version 0.3.0
 */
public class MainWindow extends JFrame {

	private static final long serialVersionUID = 1L;

	private final AiAssistant assistant;
	private final EditorPreferences preferences;
	private final PreferencesStore preferencesStore;
	private final EditorTabs editorTabs;
	private final FileTreePanel fileTree;
	private final AiChatPanel chatPanel;
	private final StatusBar statusBar;
	private final JSplitPane mainSplit;
	private final JSplitPane workSplit;
	private final JCheckBoxMenuItem wrapItem;
	private final JCheckBoxMenuItem lineNumbersItem;
	private final JCheckBoxMenuItem sidebarItem;
	private final JCheckBoxMenuItem reviewItem;
	private final JCheckBoxMenuItem completionItem;

	/**
	 * 创建主窗口。必须在 EDT 上调用。
	 *
	 * @param preferences 已加载的界面偏好，不可为 {@code null}
	 */
	public MainWindow(EditorPreferences preferences) {
		super("AI 编辑器");
		this.preferences = preferences;
		this.preferencesStore = new PreferencesStore();
		AiConfigStore configStore = new AiConfigStore();
		AiConfig config = configStore.load();
		this.assistant = new AiAssistant(config, configStore);
		this.statusBar = new StatusBar();
		this.editorTabs = new EditorTabs(assistant, preferences, statusBar);
		this.fileTree = new FileTreePanel();
		this.chatPanel = new AiChatPanel(assistant, statusBar::setMessage);

		this.wrapItem = new JCheckBoxMenuItem("自动换行", preferences.isLineWrap());
		this.lineNumbersItem = new JCheckBoxMenuItem("显示行号", preferences.isLineNumbers());
		this.sidebarItem = new JCheckBoxMenuItem("AI 助手侧栏", preferences.isAiSidebarVisible());
		this.reviewItem = new JCheckBoxMenuItem("启用代码审查", true);
		this.completionItem = new JCheckBoxMenuItem("启用行内补全", preferences.isGhostTextEnabled());

		this.workSplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, editorTabs, chatPanel);
		workSplit.setDividerSize(6);
		workSplit.setResizeWeight(0.75);
		workSplit.setOneTouchExpandable(false);

		this.mainSplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, fileTree, workSplit);
		mainSplit.setDividerSize(4);
		mainSplit.setResizeWeight(0.0);
		mainSplit.setOneTouchExpandable(false);

		setJMenuBar(createMenuBar());
		add(createToolBar(), BorderLayout.NORTH);
		add(mainSplit, BorderLayout.CENTER);
		add(statusBar, BorderLayout.SOUTH);

		wireComponents();
		restoreWindowBounds();
		setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
		addWindowListener(new WindowAdapter() {
			@Override
			public void windowClosing(WindowEvent event) {
				shutdown();
			}
		});

		mainSplit.setDividerLocation(240);
		openInitialTab();
		applyTheme(preferences.getThemeName(), false);
		setSidebarVisible(preferences.isAiSidebarVisible());
		if (preferences.isAiSidebarVisible()) {
			workSplit.setDividerLocation(Math.max(520, preferences.getWindowWidth() - 360));
		}
		statusBar.setMessage(assistant.isConfigured() ?
				"就绪 · 已连接 " + config.getModel() :
				"就绪 · 离线演示模式（未配置 API Key）");
	}

	/**
	 * 连接各组件之间的回调。
	 */
	private void wireComponents() {
		fileTree.setOpenHandler(file -> {
			editorTabs.openFile(file);
			preferences.setLastDirectory(file.getParent());
		});
		editorTabs.setActiveTabListener(this::onActiveTabChanged);
		chatPanel.setContextSupplier(editorTabs::getActiveText);
	}

	/**
	 * 恢复窗口位置与尺寸。
	 */
	private void restoreWindowBounds() {
		setMinimumSize(new Dimension(1000, 640));
		if (preferences.getWindowX() >= 0 && preferences.getWindowY() >= 0) {
			setBounds(preferences.getWindowX(), preferences.getWindowY(),
					preferences.getWindowWidth(), preferences.getWindowHeight());
		}
		else {
			setSize(preferences.getWindowWidth(), preferences.getWindowHeight());
			setLocationRelativeTo(null);
		}
	}

	/**
	 * 打开初始标签：优先展示示例代码，随后把文件树的根指向工作目录。
	 */
	private void openInitialTab() {
		editorTabs.newTab();
		String welcome = readResource("/org/fife/ui/aieditor/welcome.java.txt");
		if (!welcome.isEmpty()) {
			editorTabs.setActiveText(welcome);
		}
		File root = resolveInitialDirectory();
		if (root != null) {
			fileTree.setRoot(root);
		}
	}

	/**
	 * 解析文件树的初始根目录。
	 *
	 * @return 目录；都不存在时返回 {@code null}
	 */
	private File resolveInitialDirectory() {
		String last = preferences.getLastDirectory();
		if (last != null && !last.isEmpty()) {
			File directory = new File(last);
			if (directory.isDirectory()) {
				return directory;
			}
		}
		File working = new File(System.getProperty("user.dir", "."));
		return working.isDirectory() ? working : null;
	}

	/**
	 * 读取类路径上的文本资源。
	 *
	 * @param path 资源路径
	 * @return 文本内容；读取失败时返回空字符串
	 */
	private String readResource(String path) {
		try (InputStream in = MainWindow.class.getResourceAsStream(path)) {
			if (in == null) {
				return "";
			}
			ByteArrayOutputStream buffer = new ByteArrayOutputStream();
			byte[] chunk = new byte[4096];
			int read;
			while ((read = in.read(chunk)) > 0) {
				buffer.write(chunk, 0, read);
			}
			return new String(buffer.toByteArray(), StandardCharsets.UTF_8);
		}
		catch (IOException ex) {
			return "";
		}
	}

	/**
	 * 创建菜单栏。
	 *
	 * @return 菜单栏
	 */
	private JMenuBar createMenuBar() {
		JMenuBar menuBar = new JMenuBar();
		menuBar.add(createFileMenu());
		menuBar.add(createEditMenu());
		menuBar.add(createViewMenu());
		menuBar.add(createAiMenu());
		menuBar.add(createHelpMenu());
		return menuBar;
	}

	/**
	 * 创建「文件」菜单。
	 *
	 * @return 菜单
	 */
	private JMenu createFileMenu() {
		JMenu menu = new JMenu("文件");
		menu.setMnemonic(KeyEvent.VK_F);
		menu.add(item("新建", KeyEvent.VK_N, event -> editorTabs.newTab()));
		menu.add(item("打开文件…", KeyEvent.VK_O, event -> openFile()));
		menu.add(item("打开文件夹…", KeyEvent.VK_O, menuShortcutMask() | KeyEvent.SHIFT_DOWN_MASK,
				event -> openFolder()));
		menu.addSeparator();
		menu.add(item("保存", KeyEvent.VK_S, event -> editorTabs.saveActive()));
		menu.add(item("另存为…", KeyEvent.VK_S, menuShortcutMask() | KeyEvent.SHIFT_DOWN_MASK,
				event -> editorTabs.saveActiveAs()));
		menu.add(item("关闭标签", KeyEvent.VK_W, event -> editorTabs.closeActive()));
		menu.addSeparator();
		menu.add(item("退出", KeyEvent.VK_Q, event -> shutdown()));
		return menu;
	}

	/**
	 * 创建「编辑」菜单。
	 *
	 * @return 菜单
	 */
	private JMenu createEditMenu() {
		JMenu menu = new JMenu("编辑");
		menu.setMnemonic(KeyEvent.VK_E);
		menu.add(item("撤销", KeyEvent.VK_Z, event -> delegateEdit(RTextAreaEditorKit.rtaUndoAction)));
		menu.add(item("重做", KeyEvent.VK_Y, event -> delegateEdit(RTextAreaEditorKit.rtaRedoAction)));
		menu.addSeparator();
		menu.add(item("剪切", KeyEvent.VK_X, event -> delegateEdit(DefaultEditorKit.cutAction)));
		menu.add(item("复制", KeyEvent.VK_C, event -> delegateEdit(DefaultEditorKit.copyAction)));
		menu.add(item("粘贴", KeyEvent.VK_V, event -> delegateEdit(DefaultEditorKit.pasteAction)));
		return menu;
	}

	/**
	 * 创建「视图」菜单。
	 *
	 * @return 菜单
	 */
	private JMenu createViewMenu() {
		JMenu menu = new JMenu("视图");
		menu.setMnemonic(KeyEvent.VK_V);

		wrapItem.addActionListener(event -> {
			preferences.setLineWrap(wrapItem.isSelected());
			editorTabs.setLineWrap(wrapItem.isSelected());
			statusBar.setMessage(wrapItem.isSelected() ? "已开启自动换行，行内补全暂时停用" : "已关闭自动换行");
		});
		menu.add(wrapItem);

		lineNumbersItem.addActionListener(event -> {
			preferences.setLineNumbers(lineNumbersItem.isSelected());
			editorTabs.setLineNumbers(lineNumbersItem.isSelected());
		});
		menu.add(lineNumbersItem);

		sidebarItem.addActionListener(event -> setSidebarVisible(sidebarItem.isSelected()));
		menu.add(sidebarItem);
		menu.addSeparator();

		JMenu themeMenu = new JMenu("主题");
		ButtonGroup group = new ButtonGroup();
		for (String id : ThemeManager.themeIds()) {
			JRadioButtonMenuItem themeItem = new JRadioButtonMenuItem(ThemeManager.displayName(id),
					id.equals(preferences.getThemeName()));
			themeItem.addActionListener(event -> applyTheme(id, true));
			group.add(themeItem);
			themeMenu.add(themeItem);
		}
		menu.add(themeMenu);
		return menu;
	}

	/**
	 * 创建「AI」菜单。
	 *
	 * @return 菜单
	 */
	private JMenu createAiMenu() {
		JMenu menu = new JMenu("AI");
		menu.setMnemonic(KeyEvent.VK_A);
		menu.add(item("审查当前文件", KeyEvent.VK_R,
				menuShortcutMask() | KeyEvent.SHIFT_DOWN_MASK, event -> {
					editorTabs.reviewActive();
				}));
		menu.add(item("解释选中代码", KeyEvent.VK_E,
				menuShortcutMask() | KeyEvent.SHIFT_DOWN_MASK, event -> explainSelection()));
		menu.add(item("触发补全", KeyEvent.VK_SPACE,
				menuShortcutMask() | KeyEvent.SHIFT_DOWN_MASK, event -> triggerCompletion()));
		menu.addSeparator();

		reviewItem.addActionListener(event -> {
			editorTabs.setAiReviewEnabled(reviewItem.isSelected());
			statusBar.setMessage(reviewItem.isSelected() ? "已启用 AI 代码审查" : "已停用 AI 代码审查");
		});
		menu.add(reviewItem);

		completionItem.addActionListener(event -> {
			preferences.setGhostTextEnabled(completionItem.isSelected());
			editorTabs.setGhostTextEnabled(completionItem.isSelected());
			statusBar.setMessage(completionItem.isSelected() ? "已启用行内补全" : "已停用行内补全");
		});
		menu.add(completionItem);
		menu.addSeparator();
		menu.add(item("AI 设置…", KeyEvent.VK_COMMA, event ->
				AiSettingsDialog.showDialog(this, assistant, statusBar::setMessage)));
		return menu;
	}

	/**
	 * 创建「帮助」菜单。
	 *
	 * @return 菜单
	 */
	private JMenu createHelpMenu() {
		JMenu menu = new JMenu("帮助");
		menu.setMnemonic(KeyEvent.VK_H);
		menu.add(item("关于", KeyEvent.VK_A, event -> showAbout()));
		return menu;
	}

	/**
	 * 创建工具栏。
	 *
	 * @return 工具栏
	 */
	private JToolBar createToolBar() {
		JToolBar toolBar = new JToolBar();
		toolBar.setFloatable(false);
		toolBar.setBorderPainted(false);
		toolBar.add(button("新建", event -> editorTabs.newTab()));
		toolBar.add(button("打开", event -> openFile()));
		toolBar.add(button("保存", event -> editorTabs.saveActive()));
		toolBar.addSeparator();
		toolBar.add(button("AI 审查", event -> editorTabs.reviewActive()));
		toolBar.add(button("解释", event -> explainSelection()));
		toolBar.addSeparator();
		toolBar.add(button("AI 设置", event ->
				AiSettingsDialog.showDialog(this, assistant, statusBar::setMessage)));
		return toolBar;
	}

	/**
	 * 创建一个菜单项。
	 *
	 * @param text 文本
	 * @param key 按键
	 * @param listener 动作
	 * @return 菜单项
	 */
	private JMenuItem item(String text, int key, ActionListener listener) {
		return item(text, key, menuShortcutMask(), listener);
	}

	/**
	 * 创建一个带自定义修饰键的菜单项。
	 *
	 * @param text 文本
	 * @param key 按键
	 * @param modifiers 修饰键掩码
	 * @param listener 动作
	 * @return 菜单项
	 */
	private JMenuItem item(String text, int key, int modifiers, ActionListener listener) {
		JMenuItem menuItem = new JMenuItem(text);
		menuItem.setAccelerator(KeyStroke.getKeyStroke(key, modifiers));
		menuItem.addActionListener(listener);
		return menuItem;
	}

	/**
	 * 创建一个工具栏按钮。
	 *
	 * @param text 文本
	 * @param listener 动作
	 * @return 按钮
	 */
	private JButton button(String text, ActionListener listener) {
		JButton button = new JButton(text);
		button.setFocusable(false);
		button.addActionListener(listener);
		return button;
	}

	/**
	 * 打开文件选择器并打开文件。
	 */
	private void openFile() {
		JFileChooser chooser = new JFileChooser();
		chooser.setDialogTitle("打开文件");
		File directory = resolveInitialDirectory();
		if (directory != null) {
			chooser.setCurrentDirectory(directory);
		}
		if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
			File file = chooser.getSelectedFile();
			editorTabs.openFile(file);
			preferences.setLastDirectory(file.getParent());
		}
	}

	/**
	 * 打开目录作为文件树根。
	 */
	private void openFolder() {
		JFileChooser chooser = new JFileChooser();
		chooser.setDialogTitle("打开文件夹");
		chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
		File directory = resolveInitialDirectory();
		if (directory != null) {
			chooser.setCurrentDirectory(directory);
		}
		if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
			File selected = chooser.getSelectedFile();
			fileTree.setRoot(selected);
			preferences.setLastDirectory(selected.getAbsolutePath());
			statusBar.setMessage("已打开文件夹：" + selected.getAbsolutePath());
		}
	}

	/**
	 * 把编辑类操作转发给当前编辑区。
	 *
	 * @param actionName 标准动作名
	 */
	private void delegateEdit(String actionName) {
		EditorTab tab = editorTabs.getActiveTab();
		if (tab == null) {
			return;
		}
		Action action = tab.getPanel().getTextArea().getActionMap().get(actionName);
		if (action != null) {
			action.actionPerformed(new ActionEvent(tab.getPanel().getTextArea(),
					ActionEvent.ACTION_PERFORMED, actionName));
		}
	}

	/**
	 * 解释选中的代码。
	 */
	private void explainSelection() {
		String selected = editorTabs.getSelectedText();
		if (selected.trim().isEmpty()) {
			statusBar.setMessage("请先选中要解释的代码");
			return;
		}
		setSidebarVisible(true);
		chatPanel.explainSelection(selected);
	}

	/**
	 * 触发一次行内补全。
	 */
	private void triggerCompletion() {
		EditorTab tab = editorTabs.getActiveTab();
		if (tab == null) {
			return;
		}
		tab.getPanel().focusEditor();
		tab.getPanel().triggerCompletion();
	}

	/**
	 * 应用主题。
	 *
	 * @param themeId 主题标识
	 * @param announce 是否在状态栏提示
	 */
	private void applyTheme(String themeId, boolean announce) {
		preferences.setThemeName(themeId);
		ThemeManager.installUiTheme(themeId);
		SwingUtilities.updateComponentTreeUI(this);
		editorTabs.applyTheme(themeId);
		Theme theme = ThemeManager.load(themeId);
		chatPanel.applyTheme(theme);
		statusBar.setMessage(announce ? "已切换主题：" + ThemeManager.displayName(themeId) : "就绪");
		repaint();
	}

	/**
	 * 显示或隐藏 AI 侧栏。
	 *
	 * @param visible 可见则为 {@code true}
	 */
	private void setSidebarVisible(boolean visible) {
		preferences.setAiSidebarVisible(visible);
		sidebarItem.setSelected(visible);
		workSplit.setRightComponent(visible ? chatPanel : null);
		workSplit.setDividerSize(visible ? 6 : 0);
		workSplit.setResizeWeight(visible ? 0.75 : 1.0);
		if (visible) {
			int available = workSplit.getWidth() > 0 ? workSplit.getWidth() : Math.max(0, getWidth() - 240);
			workSplit.setDividerLocation(Math.max(320, available - 360));
		}
		revalidate();
	}

	/**
	 * 当前标签变化时刷新标题与状态。
	 *
	 * @param tab 当前标签
	 */
	private void onActiveTabChanged(EditorTab tab) {
		if (tab == null) {
			setTitle("AI 编辑器");
			return;
		}
		setTitle("AI 编辑器 — " + tab.getTitle());
		reviewItem.setSelected(tab.getPanel().isAiReviewEnabled());
		completionItem.setSelected(tab.getPanel().isGhostTextEnabled());
	}

	/**
	 * 显示关于信息。
	 */
	private void showAbout() {
		String message = "My_RSyntaxTextArea · AI 编辑器\n\n" +
				"基线：RSyntaxTextArea 4.0.1\n" +
				"版本：0.3.0\n" +
				"模型配置：" + assistant.describe() + "\n\n" +
				"第三阶段完成：文件树与多标签、主题与偏好、AI 审查、行内补全、对话侧栏。";
		JOptionPane.showMessageDialog(this, message, "关于", JOptionPane.INFORMATION_MESSAGE);
	}

	/**
	 * 退出前的收尾：确认未保存修改并写出偏好。
	 */
	private void shutdown() {
		List<EditorTab> tabs = editorTabs.getTabs();
		for (EditorTab tab : tabs) {
			if (tab.isDirty()) {
				editorTabs.setSelectedComponent(tab.getPanel());
				if (!editorTabs.closeActive()) {
					return;
				}
			}
		}
		savePreferences();
		dispose();
		System.exit(0);
	}

	/**
	 * 把窗口位置与偏好写回磁盘。
	 */
	private void savePreferences() {
		preferences.setWindowWidth(getWidth());
		preferences.setWindowHeight(getHeight());
		preferences.setWindowX(getX());
		preferences.setWindowY(getY());
		preferences.setAiSidebarVisible(sidebarItem.isSelected());
		preferencesStore.save(preferences);
	}

	/**
	 * 返回当前平台的菜单快捷键掩码。
	 *
	 * @return Windows/Linux 为 {@code Ctrl}，macOS 为 {@code Command}
	 */
	private static int menuShortcutMask() {
		return Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();
	}

	/**
	 * 在窗口显示之后确定分隔条位置。
	 *
	 * 构造阶段框架尚未完成布局，getWidth() 仍是 0，
	 * 此时按像素设置分隔条会被后续的 validate() 覆盖掉。
	 */
	public void finalizeLayout() {
		mainSplit.setDividerLocation(240);
		if (preferences.isAiSidebarVisible()) {
			workSplit.setDividerLocation(Math.max(320, workSplit.getWidth() - 360));
		}
	}

	/**
	 * 返回状态栏，供后续扩展使用。
	 *
	 * @return 状态栏
	 */
	public final StatusBar getStatusBar() {
		return statusBar;
	}
}
