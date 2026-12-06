/*
 * This library is distributed under a modified BSD license.  See the included
 * LICENSE file for details.
 */
package org.fife.ui.aieditor.ai.ui;

import org.fife.ui.rsyntaxtextarea.RSyntaxTextArea;

import javax.swing.text.BadLocationException;
import java.awt.Color;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.geom.Rectangle2D;

/**
 * 支持绘制幽灵文本的编辑区。
 *
 * <p>RSyntaxTextArea 本身不提供行内补全，官方 AutoComplete 是独立库且只做弹窗。
 * 这里选择自绘：重写 {@code paintComponent}，在光标位置之后用半透明颜色画出建议文本。
 * 相比弹窗，幽灵文本不遮挡代码、不需要管理窗口层级，也不会在滚动时与编辑器错位。</p>
 *
 * <p>只绘制第一行：多行补全在单行幽灵文本里无法表达边界，
 * 硬画出来会让用户误以为那些行已经是文档内容。</p>
 *
 * @author Oiyuu
 * @version 0.3.0
 */
public class GhostTextArea extends RSyntaxTextArea {

	private static final long serialVersionUID = 1L;

	/** 幽灵文本相对正常前景色的透明度，太低会看不清，太高会被误认为真实代码。 */
	private static final int GHOST_ALPHA = 120;

	private String ghostText;
	private int ghostOffset = -1;

	/**
	 * 创建一个空的编辑区。
	 */
	public GhostTextArea() {
		super();
	}

	/**
	 * 设置要显示的幽灵文本。
	 *
	 * @param text 建议文本，只取第一行；传 {@code null} 或空串表示清除
	 * @param offset 建议插入的位置
	 */
	public void setGhostText(String text, int offset) {
		this.ghostText = text == null ? null : firstLine(text);
		this.ghostOffset = offset;
		repaint();
	}

	/**
	 * 清除幽灵文本。
	 */
	public void clearGhostText() {
		if (ghostText != null) {
			ghostText = null;
			ghostOffset = -1;
			repaint();
		}
	}

	/**
	 * 返回当前幽灵文本。
	 *
	 * @return 幽灵文本，可能为 {@code null}
	 */
	public String getGhostText() {
		return ghostText;
	}

	/**
	 * 返回幽灵文本的插入位置。
	 *
	 * @return 文档偏移，无幽灵文本时为 {@code -1}
	 */
	public int getGhostOffset() {
		return ghostOffset;
	}

	/**
	 * 绘制组件：先让父类画完代码，再叠加幽灵文本。
	 *
	 * @param graphics 画笔
	 */
	@Override
	protected void paintComponent(Graphics graphics) {
		super.paintComponent(graphics);
		if (ghostText == null || ghostText.isEmpty() || ghostOffset < 0 ||
				ghostOffset > getDocument().getLength()) {
			return;
		}
		try {
			Rectangle2D bounds = modelToView2D(ghostOffset);
			if (bounds == null) {
				return;
			}
			Rectangle clip = graphics.getClipBounds();
			Rectangle lineBounds = new Rectangle((int) bounds.getX(), (int) bounds.getY(),
					Math.max(1, (int) bounds.getWidth()), Math.max(1, (int) bounds.getHeight()));
			if (clip != null && !clip.intersects(lineBounds)) {
				return;
			}
			Graphics2D g2 = (Graphics2D) graphics.create();
			g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
					RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
			g2.setFont(getFont());
			FontMetrics metrics = g2.getFontMetrics();
			Color base = getForeground();
			g2.setColor(new Color(base.getRed(), base.getGreen(), base.getBlue(), GHOST_ALPHA));
			int x = (int) Math.round(bounds.getX());
			int y = (int) Math.round(bounds.getY()) + metrics.getAscent();
			g2.drawString(ghostText, x, y);
			g2.dispose();
		}
		catch (BadLocationException ex) {
			// 文档在绘制期间被修改，偏移失效，跳过本帧即可。
			ghostText = null;
			ghostOffset = -1;
		}
	}

	/**
	 * 取文本的第一行。
	 *
	 * @param text 原始文本
	 * @return 第一行内容
	 */
	private static String firstLine(String text) {
		int newline = text.indexOf('\n');
		return newline < 0 ? text : text.substring(0, newline);
	}
}
