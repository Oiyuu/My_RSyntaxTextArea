/*
 * This library is distributed under a modified BSD license.  See the included
 * LICENSE file for details.
 */
package org.fife.ui.aieditor.theme;

import org.fife.ui.rsyntaxtextarea.RSyntaxTextArea;
import org.fife.ui.rsyntaxtextarea.Theme;

import javax.swing.UIManager;
import java.awt.Color;
import java.io.IOException;
import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * 内置主题的加载与界面配色协调。
 *
 * <p>RSyntaxTextArea 自带 8 套主题，但它们只负责编辑区本身；
 * 文件树、标签页、菜单栏仍会保持浅色，深色主题下会呈现「黑框套白边」的割裂感。
 * 本类因此额外把主题的背景色与前景色映射到 Swing 的若干 UI 默认值上，
 * 让整个窗口保持同一色温。</p>
 *
 * @author Oiyuu
 * @version 0.3.0
 */
public final class ThemeManager {

	private static final Logger LOGGER = Logger.getLogger(ThemeManager.class.getName());

	private static final Map<String, String> DISPLAY_NAMES = new LinkedHashMap<>();

	static {
		DISPLAY_NAMES.put("default", "默认浅色");
		DISPLAY_NAMES.put("default-alt", "默认浅色（交替）");
		DISPLAY_NAMES.put("dark", "深色");
		DISPLAY_NAMES.put("druid", "Druid（深色）");
		DISPLAY_NAMES.put("eclipse", "Eclipse（浅色）");
		DISPLAY_NAMES.put("idea", "IntelliJ IDEA（深色）");
		DISPLAY_NAMES.put("monokai", "Monokai（深色）");
		DISPLAY_NAMES.put("vs", "Visual Studio（浅色）");
	}

	/**
	 * 工具类不允许被实例化。
	 */
	private ThemeManager() {
	}

	/**
	 * 返回全部主题标识，顺序即菜单顺序。
	 *
	 * @return 主题标识数组
	 */
	public static String[] themeIds() {
		return DISPLAY_NAMES.keySet().toArray(new String[0]);
	}

	/**
	 * 返回主题的显示名称。
	 *
	 * @param id 主题标识
	 * @return 中文显示名；未知标识原样返回
	 */
	public static String displayName(String id) {
		String name = DISPLAY_NAMES.get(id);
		return name == null ? id : name;
	}

	/**
	 * 判断主题是否为深色，用于决定图标与强调色。
	 *
	 * @param id 主题标识
	 * @return 深色主题返回 {@code true}
	 */
	public static boolean isDark(String id) {
		return "dark".equals(id) || "druid".equals(id) || "idea".equals(id) || "monokai".equals(id);
	}

	/**
	 * 加载指定主题。资源缺失或解析失败时回退到默认主题。
	 *
	 * @param id 主题标识
	 * @return 主题对象，永不为 {@code null}
	 */
	public static Theme load(String id) {
		String resource = "themes/" + (id == null ? "default" : id) + ".xml";
		try (InputStream in = Theme.class.getResourceAsStream(resource)) {
			if (in != null) {
				return Theme.load(in);
			}
			LOGGER.warning("主题资源不存在：" + resource + "，已回退为默认主题");
		}
		catch (IOException ex) {
			LOGGER.log(Level.WARNING, "主题加载失败：" + resource + "，已回退为默认主题", ex);
		}
		try (InputStream in = Theme.class.getResourceAsStream("themes/default.xml")) {
			if (in != null) {
				return Theme.load(in);
			}
		}
		catch (IOException ex) {
			LOGGER.log(Level.SEVERE, "默认主题也无法加载", ex);
		}
		return new Theme(new RSyntaxTextArea());
	}

	/**
	 * 把主题配色同步到 Swing 的 UI 默认值。
	 *
	 * <p>调用方在切换主题后需要再执行一次 {@code updateComponentTreeUI}，
	 * 已创建的组件才会读取到新的默认值。</p>
	 *
	 * @param id 主题标识
	 */
	public static void installUiTheme(String id) {
		Theme theme = load(id);
		Color background = theme.bgColor == null ? new Color(0x1e1f22) : theme.bgColor;
		Color foreground = resolveForeground(theme, background);
		Color panel = adjust(background, isDark(id) ? 0.08 : -0.04);
		Color border = adjust(background, isDark(id) ? 0.18 : -0.18);
		Color selection = blend(background, foreground, 0.25);

		set("Panel.background", panel);
		set("Viewport.background", background);
		set("ScrollPane.background", panel);
		set("SplitPane.background", panel);
		set("TabbedPane.background", panel);
		set("TabbedPane.foreground", foreground);
		set("TabbedPane.selected", adjust(background, isDark(id) ? 0.14 : -0.08));
		set("TabbedPane.contentAreaColor", background);
		set("Tree.background", background);
		set("Tree.foreground", foreground);
		set("Tree.selectionBackground", selection);
		set("Tree.selectionForeground", foreground);
		set("List.background", background);
		set("List.foreground", foreground);
		set("Label.foreground", foreground);
		set("Label.disabledForeground", blend(foreground, background, 0.45));
		set("MenuBar.background", panel);
		set("MenuBar.foreground", foreground);
		set("Menu.background", panel);
		set("Menu.foreground", foreground);
		set("MenuItem.background", panel);
		set("MenuItem.foreground", foreground);
		set("CheckBoxMenuItem.background", panel);
		set("CheckBoxMenuItem.foreground", foreground);
		set("RadioButtonMenuItem.background", panel);
		set("RadioButtonMenuItem.foreground", foreground);
		set("PopupMenu.background", panel);
		set("PopupMenu.foreground", foreground);
		set("ToolBar.background", panel);
		set("ToolBar.foreground", foreground);
		set("Button.background", adjust(background, isDark(id) ? 0.16 : -0.06));
		set("Button.foreground", foreground);
		set("ToggleButton.background", panel);
		set("ToggleButton.foreground", foreground);
		set("TextField.background", adjust(background, isDark(id) ? 0.12 : 0.6));
		set("TextField.foreground", foreground);
		set("TextField.caretForeground", foreground);
		set("TextArea.background", adjust(background, isDark(id) ? 0.12 : 0.6));
		set("TextArea.foreground", foreground);
		set("TextArea.caretForeground", foreground);
		set("TextPane.background", background);
		set("TextPane.foreground", foreground);
		set("EditorPane.background", background);
		set("EditorPane.foreground", foreground);
		set("OptionPane.background", panel);
		set("OptionPane.messageForeground", foreground);
		set("Separator.foreground", border);
		set("Separator.background", panel);
		UIManager.put("ScrollBarUI", FlatScrollBarUI.class.getName());
		set("ScrollBar.thumb", adjust(background, isDark(id) ? 0.28 : -0.25));
		set("ScrollBar.track", background);
		set("ScrollBar.background", background);
		set("ScrollBar.thumbHighlight", adjust(background, isDark(id) ? 0.4 : -0.3));
		set("ScrollBar.thumbShadow", adjust(background, isDark(id) ? 0.18 : -0.35));
		set("ScrollBar.thumbDarkShadow", adjust(background, isDark(id) ? 0.1 : -0.45));
		set("FileChooser.listViewBackground", background);
		set("FileChooser.foreground", foreground);
		set("Table.background", background);
		set("Table.foreground", foreground);
		set("TableHeader.background", panel);
		set("TableHeader.foreground", foreground);
		set("CheckBox.background", panel);
		set("CheckBox.foreground", foreground);
		set("RadioButton.background", panel);
		set("RadioButton.foreground", foreground);
	}

	/**
	 * 从主题的默认样式里取前景色，取不到时按背景亮度推断。
	 *
	 * @param theme 主题
	 * @param background 主题背景色
	 * @return 前景色
	 */
	private static Color resolveForeground(Theme theme, Color background) {
		try {
			if (theme.scheme != null && theme.scheme.getStyle(0) != null &&
					theme.scheme.getStyle(0).foreground != null) {
				return theme.scheme.getStyle(0).foreground;
			}
		}
		catch (RuntimeException ex) {
			LOGGER.log(Level.FINE, "无法从主题读取前景色，按背景亮度推断", ex);
		}
		int luminance = (background.getRed() * 299 + background.getGreen() * 587 + background.getBlue() * 114) / 1000;
		return luminance < 128 ? new Color(0xdfe1e5) : new Color(0x1f1f1f);
	}

	/**
	 * 按比例调亮或调暗一个颜色。
	 *
	 * @param color 原色
	 * @param ratio 正数调亮，负数调暗
	 * @return 新颜色
	 */
	private static Color adjust(Color color, double ratio) {
		if (ratio >= 0) {
			return blend(color, Color.WHITE, ratio);
		}
		return blend(color, Color.BLACK, -ratio);
	}

	/**
	 * 按比例混合两个颜色。
	 *
	 * @param base 基色
	 * @param other 目标色
	 * @param ratio 目标色占比，0 到 1
	 * @return 混合结果
	 */
	private static Color blend(Color base, Color other, double ratio) {
		double r = Math.min(1, Math.max(0, ratio));
		int red = (int) Math.round(base.getRed() * (1 - r) + other.getRed() * r);
		int green = (int) Math.round(base.getGreen() * (1 - r) + other.getGreen() * r);
		int blue = (int) Math.round(base.getBlue() * (1 - r) + other.getBlue() * r);
		return new Color(red, green, blue);
	}

	/**
	 * 写入一个 UI 默认值。
	 *
	 * @param key 键名
	 * @param value 颜色
	 */
	private static void set(String key, Color value) {
		UIManager.put(key, value);
	}
}
