/*
 * This library is distributed under a modified BSD license.  See the included
 * LICENSE file for details.
 */
package org.fife.ui.aieditor;

import org.fife.ui.aieditor.prefs.EditorPreferences;
import org.fife.ui.aieditor.prefs.PreferencesStore;
import org.fife.ui.aieditor.theme.ThemeManager;

import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.UnsupportedLookAndFeelException;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * ai-editor 应用的启动入口。
 *
 * <p>启动顺序是有讲究的：必须先读取偏好、安装界面配色，再创建窗口。
 * 反过来的话，窗口会先用一套颜色完成布局，切换主题时整棵树都要重绘，
 * 轻则闪烁，重则把用户调整过的分隔条位置冲掉。</p>
 *
 * @author Oiyuu
 * @version 0.3.0
 */
public final class App {

	private static final Logger LOGGER = Logger.getLogger(App.class.getName());

	/**
	 * 工具类不允许被实例化。
	 */
	private App() {
	}

	/**
	 * 应用主入口。此处仅做线程切换，真正的初始化在 EDT 上完成。
	 *
	 * @param args 命令行参数，当前版本忽略
	 */
	public static void main(String[] args) {
		SwingUtilities.invokeLater(App::createAndShowWindow);
	}

	/**
	 * 安装外观并显示主窗口。本方法应在 EDT 上调用。
	 */
	private static void createAndShowWindow() {
		installLookAndFeel();
		EditorPreferences preferences = new PreferencesStore().load();
		ThemeManager.installUiTheme(preferences.getThemeName());
		MainWindow window = new MainWindow(preferences);
		window.setVisible(true);
		window.finalizeLayout();
	}

	/**
	 * 安装跨平台外观。
	 *
	 * <p>刻意不使用系统外观：Windows 原生外观会忽略 Swing 的背景色设置，
	 * 深色主题下菜单栏与文件选择器仍是浅色，形成刺眼的割裂。
	 * 跨平台外观虽然朴素，但配色完全可控。</p>
	 */
	private static void installLookAndFeel() {
		try {
			UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
		}
		catch (ReflectiveOperationException | UnsupportedLookAndFeelException ex) {
			LOGGER.log(Level.WARNING, "无法安装跨平台外观，已回退为默认外观", ex);
		}
	}
}
