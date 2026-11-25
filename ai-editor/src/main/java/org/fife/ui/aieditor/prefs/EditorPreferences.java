/*
 * This library is distributed under a modified BSD license.  See the included
 * LICENSE file for details.
 */
package org.fife.ui.aieditor.prefs;

import java.util.Objects;

/**
 * 编辑器的全部界面偏好。
 *
 * <p>与 {@code AiConfig} 分开存放是有意为之：AI 配置里含密钥，需要收紧文件权限，
 * 而界面偏好是纯展示信息，两者的敏感级别与损坏代价完全不同。分开后，
 * 即使偏好文件被手工改坏，也不会影响 AI 功能是否可用。</p>
 *
 * <p>所有字段都给了保守的默认值，因此新建对象即可直接使用。</p>
 *
 * @author Oiyuu
 * @version 0.3.0
 */
public final class EditorPreferences {

	/** 默认主题标识。 */
	public static final String DEFAULT_THEME = "dark";

	/** 默认编辑器字号。 */
	public static final int DEFAULT_FONT_SIZE = 14;

	/** 字号下限，再小中文注释会糊成一片。 */
	public static final int MIN_FONT_SIZE = 10;

	/** 字号上限。 */
	public static final int MAX_FONT_SIZE = 32;

	private String themeName = DEFAULT_THEME;
	private int fontSize = DEFAULT_FONT_SIZE;
	private int tabSize = 4;
	private boolean lineWrap;
	private boolean lineNumbers = true;
	private boolean aiSidebarVisible = true;
	private boolean ghostTextEnabled = true;
	private boolean markdownPreviewVisible;
	private String lastDirectory = "";
	private int windowWidth = 1280;
	private int windowHeight = 820;
	private int windowX = -1;
	private int windowY = -1;

	/**
	 * 创建一个使用默认值的偏好对象。
	 */
	public EditorPreferences() {
		// 字段已在声明处初始化
	}

	/**
	 * 把明显越界的取值拉回合法范围。
	 *
	 * 用户很可能手工编辑这个 JSON，一个负数窗口宽度会让窗口直接不可见，
	 * 因此在读取时做一次兜底比事后排查便宜得多。
	 */
	public void normalize() {
		if (themeName == null || themeName.trim().isEmpty()) {
			themeName = DEFAULT_THEME;
		}
		fontSize = clamp(fontSize, MIN_FONT_SIZE, MAX_FONT_SIZE);
		tabSize = clamp(tabSize, 2, 12);
		windowWidth = clamp(windowWidth, 900, 4000);
		windowHeight = clamp(windowHeight, 600, 3000);
		if (lastDirectory == null) {
			lastDirectory = "";
		}
	}

	/**
	 * 把数值限制在闭区间内。
	 *
	 * @param value 原值
	 * @param min 下限
	 * @param max 上限
	 * @return 修正后的值
	 */
	private static int clamp(int value, int min, int max) {
		if (value < min) {
			return min;
		}
		return Math.min(value, max);
	}

	/**
	 * 返回主题标识。
	 *
	 * @return 主题标识，例如 {@code dark}
	 */
	public String getThemeName() {
		return themeName;
	}

	/**
	 * 设置主题标识。
	 *
	 * @param themeName 主题标识，传 {@code null} 表示恢复默认
	 */
	public void setThemeName(String themeName) {
		this.themeName = themeName;
	}

	/**
	 * 返回编辑器字号。
	 *
	 * @return 字号（磅）
	 */
	public int getFontSize() {
		return fontSize;
	}

	/**
	 * 设置编辑器字号。
	 *
	 * @param fontSize 字号（磅）
	 */
	public void setFontSize(int fontSize) {
		this.fontSize = fontSize;
	}

	/**
	 * 返回制表宽度。
	 *
	 * @return 一个制表符等于的空格数
	 */
	public int getTabSize() {
		return tabSize;
	}

	/**
	 * 设置制表宽度。
	 *
	 * @param tabSize 一个制表符等于的空格数
	 */
	public void setTabSize(int tabSize) {
		this.tabSize = tabSize;
	}

	/**
	 * 返回是否启用自动换行。
	 *
	 * @return 启用时返回 {@code true}
	 */
	public boolean isLineWrap() {
		return lineWrap;
	}

	/**
	 * 设置是否启用自动换行。
	 *
	 * @param lineWrap 启用则为 {@code true}
	 */
	public void setLineWrap(boolean lineWrap) {
		this.lineWrap = lineWrap;
	}

	/**
	 * 返回是否显示行号。
	 *
	 * @return 显示时返回 {@code true}
	 */
	public boolean isLineNumbers() {
		return lineNumbers;
	}

	/**
	 * 设置是否显示行号。
	 *
	 * @param lineNumbers 显示则为 {@code true}
	 */
	public void setLineNumbers(boolean lineNumbers) {
		this.lineNumbers = lineNumbers;
	}

	/**
	 * 返回 AI 侧栏是否可见。
	 *
	 * @return 可见时返回 {@code true}
	 */
	public boolean isAiSidebarVisible() {
		return aiSidebarVisible;
	}

	/**
	 * 设置 AI 侧栏是否可见。
	 *
	 * @param aiSidebarVisible 可见则为 {@code true}
	 */
	public void setAiSidebarVisible(boolean aiSidebarVisible) {
		this.aiSidebarVisible = aiSidebarVisible;
	}

	/**
	 * 返回是否启用行内补全。
	 *
	 * @return 启用时返回 {@code true}
	 */
	public boolean isGhostTextEnabled() {
		return ghostTextEnabled;
	}

	/**
	 * 设置是否启用行内补全。
	 *
	 * @param ghostTextEnabled 启用则为 {@code true}
	 */
	public void setGhostTextEnabled(boolean ghostTextEnabled) {
		this.ghostTextEnabled = ghostTextEnabled;
	}

	/**
	 * 返回是否显示 Markdown 预览。
	 *
	 * @return 显示时返回 {@code true}
	 */
	public boolean isMarkdownPreviewVisible() {
		return markdownPreviewVisible;
	}

	/**
	 * 设置是否显示 Markdown 预览。
	 *
	 * @param markdownPreviewVisible 显示则为 {@code true}
	 */
	public void setMarkdownPreviewVisible(boolean markdownPreviewVisible) {
		this.markdownPreviewVisible = markdownPreviewVisible;
	}

	/**
	 * 返回上次打开文件时所在的目录。
	 *
	 * @return 目录绝对路径，未记录时为空字符串
	 */
	public String getLastDirectory() {
		return lastDirectory;
	}

	/**
	 * 设置上次打开文件时所在的目录。
	 *
	 * @param lastDirectory 目录绝对路径
	 */
	public void setLastDirectory(String lastDirectory) {
		this.lastDirectory = Objects.requireNonNullElse(lastDirectory, "");
	}

	/**
	 * 返回窗口宽度。
	 *
	 * @return 像素宽度
	 */
	public int getWindowWidth() {
		return windowWidth;
	}

	/**
	 * 设置窗口宽度。
	 *
	 * @param windowWidth 像素宽度
	 */
	public void setWindowWidth(int windowWidth) {
		this.windowWidth = windowWidth;
	}

	/**
	 * 返回窗口高度。
	 *
	 * @return 像素高度
	 */
	public int getWindowHeight() {
		return windowHeight;
	}

	/**
	 * 设置窗口高度。
	 *
	 * @param windowHeight 像素高度
	 */
	public void setWindowHeight(int windowHeight) {
		this.windowHeight = windowHeight;
	}

	/**
	 * 返回窗口左上角横坐标。
	 *
	 * @return 横坐标，{@code -1} 表示使用居中
	 */
	public int getWindowX() {
		return windowX;
	}

	/**
	 * 设置窗口左上角横坐标。
	 *
	 * @param windowX 横坐标
	 */
	public void setWindowX(int windowX) {
		this.windowX = windowX;
	}

	/**
	 * 返回窗口左上角纵坐标。
	 *
	 * @return 纵坐标，{@code -1} 表示使用居中
	 */
	public int getWindowY() {
		return windowY;
	}

	/**
	 * 设置窗口左上角纵坐标。
	 *
	 * @param windowY 纵坐标
	 */
	public void setWindowY(int windowY) {
		this.windowY = windowY;
	}
}
