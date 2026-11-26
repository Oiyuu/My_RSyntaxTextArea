/*
 * This library is distributed under a modified BSD license.  See the included
 * LICENSE file for details.
 */
package org.fife.ui.aieditor.theme;

import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.UIManager;
import javax.swing.plaf.basic.BasicScrollBarUI;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;

/**
 * 扁平滚动条外观。
 *
 * <p>选择自己实现而不是调 {@code MetalScrollBarUI} 的配色，是因为后者绘制滑块时
 * 会强制读取 {@code ScrollBar.gradient} 并断言其类型是 {@code List}。
 * 一旦按「颜色键」写入就会在 EDT 上抛 {@link ClassCastException}，
 * 而 Swing 的绘制异常会中断整个窗口的重绘，表现为大片空白——排查成本极高。</p>
 *
 * <p>本实现只做两件事：去掉两端的箭头按钮，按主题色画一个圆角滑块。
 * 颜色每次绘制时从 UIManager 读取，因此切换主题后无需重建组件。</p>
 *
 * @author Oiyuu
 * @version 0.3.0
 */
public class FlatScrollBarUI extends BasicScrollBarUI {

	/**
	 * 创建滚动条外观。Swing 通过反射调用此构造器。
	 */
	public FlatScrollBarUI() {
		super();
	}

	/**
	 * 去掉减少按钮。
	 *
	 * @param orientation 方向
	 * @return 尺寸为零的按钮
	 */
	@Override
	protected JButton createDecreaseButton(int orientation) {
		return zeroButton();
	}

	/**
	 * 去掉增加按钮。
	 *
	 * @param orientation 方向
	 * @return 尺寸为零的按钮
	 */
	@Override
	protected JButton createIncreaseButton(int orientation) {
		return zeroButton();
	}

	/**
	 * 创建一个不占空间的按钮。
	 *
	 * @return 零尺寸按钮
	 */
	private static JButton zeroButton() {
		JButton button = new JButton();
		Dimension zero = new Dimension(0, 0);
		button.setPreferredSize(zero);
		button.setMinimumSize(zero);
		button.setMaximumSize(zero);
		return button;
	}

	/**
	 * 绘制轨道。
	 *
	 * @param graphics 画笔
	 * @param component 组件
	 * @param bounds 轨道区域
	 */
	@Override
	protected void paintTrack(Graphics graphics, JComponent component, Rectangle bounds) {
		graphics.setColor(color("ScrollBar.track", component.getBackground()));
		graphics.fillRect(bounds.x, bounds.y, bounds.width, bounds.height);
	}

	/**
	 * 绘制滑块。
	 *
	 * @param graphics 画笔
	 * @param component 组件
	 * @param bounds 滑块区域
	 */
	@Override
	protected void paintThumb(Graphics graphics, JComponent component, Rectangle bounds) {
		if (bounds.isEmpty() || !scrollbar.isEnabled()) {
			return;
		}
		Graphics2D g2 = (Graphics2D) graphics.create();
		g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g2.setColor(color("ScrollBar.thumb", component.getForeground()));
		int inset = 2;
		int width = Math.max(4, bounds.width - inset * 2);
		int height = Math.max(4, bounds.height - inset * 2);
		g2.fillRoundRect(bounds.x + inset, bounds.y + inset, width, height, 8, 8);
		g2.dispose();
	}

	/**
	 * 从 UIManager 读取颜色，缺失时使用回退值。
	 *
	 * @param key 键名
	 * @param fallback 回退颜色
	 * @return 颜色
	 */
	private static Color color(String key, Color fallback) {
		Color color = UIManager.getColor(key);
		return color == null ? fallback : color;
	}
}
