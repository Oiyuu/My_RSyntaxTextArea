/*
 * This library is distributed under a modified BSD license.  See the included
 * LICENSE file for details.
 */
package org.fife.ui.aieditor.workbench;

import org.fife.ui.aieditor.EditorPanel;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;

/**
 * 一个标签页的模型：编辑器面板 + 关联文件 + 脏标记。
 *
 * <p>把「文件状态」从 Swing 组件里抽出来，是为了让 {@link EditorTabs} 的
 * 保存、关闭、另存为逻辑可以独立测试，也避免把 {@code JTabbedPane} 的索引
 * 与文件对象混在一起。</p>
 *
 * @author Oiyuu
 * @version 0.3.0
 */
public final class EditorTab {

	private final EditorPanel panel;
	private final String untitledName;
	private File file;
	private boolean dirty;

	/**
	 * 创建一个未绑定文件的标签。
	 *
	 * @param panel 编辑器面板，不可为 {@code null}
	 * @param untitledName 未命名时的显示名
	 */
	public EditorTab(EditorPanel panel, String untitledName) {
		this.panel = panel;
		this.untitledName = untitledName;
	}

	/**
	 * 返回编辑器面板。
	 *
	 * @return 面板
	 */
	public EditorPanel getPanel() {
		return panel;
	}

	/**
	 * 返回关联文件。
	 *
	 * @return 文件；尚未保存时为 {@code null}
	 */
	public File getFile() {
		return file;
	}

	/**
	 * 返回是否存在未保存修改。
	 *
	 * @return 有修改时返回 {@code true}
	 */
	public boolean isDirty() {
		return dirty;
	}

	/**
	 * 设置脏标记。
	 *
	 * @param dirty 是否有未保存修改
	 */
	public void setDirty(boolean dirty) {
		this.dirty = dirty;
	}

	/**
	 * 绑定文件并载入内容。
	 *
	 * @param file 文件
	 * @param text 文件内容
	 */
	public void bind(File file, String text) {
		this.file = file;
		panel.getTextArea().setSyntaxEditingStyle(FileTypes.styleOf(file));
		panel.loadText(text);
		panel.clearExplainCache();
		this.dirty = false;
	}

	/**
	 * 保存到当前关联文件。
	 *
	 * @throws IOException 写入失败
	 */
	public void save() throws IOException {
		if (file == null) {
			throw new IOException("尚未指定保存位置");
		}
		saveAs(file);
	}

	/**
	 * 另存为指定文件，成功后关联文件随之更新。
	 *
	 * @param target 目标文件
	 * @throws IOException 写入失败
	 */
	public void saveAs(File target) throws IOException {
		try (Writer writer = new OutputStreamWriter(new FileOutputStream(target), StandardCharsets.UTF_8)) {
			panel.getTextArea().write(writer);
		}
		this.file = target;
		panel.getTextArea().setSyntaxEditingStyle(FileTypes.styleOf(target));
		this.dirty = false;
	}

	/**
	 * 返回标签标题，脏标记以星号表示。
	 *
	 * @return 标题
	 */
	public String getTitle() {
		String name = file == null ? untitledName : file.getName();
		return dirty ? name + " *" : name;
	}

	/**
	 * 返回标签的悬浮说明。
	 *
	 * @return 文件绝对路径；未保存时返回提示语
	 */
	public String getToolTipText() {
		return file == null ? "尚未保存" : file.getAbsolutePath();
	}

	/**
	 * 返回当前文档的字符数。
	 *
	 * @return 字符数
	 */
	public int getDocumentLength() {
		return panel.getTextArea().getDocument().getLength();
	}

	/**
	 * 返回光标所在行号。
	 *
	 * @return 行号，从 1 开始
	 */
	public int getCaretLine() {
		return panel.getTextArea().getCaretLineNumber() + 1;
	}
}
