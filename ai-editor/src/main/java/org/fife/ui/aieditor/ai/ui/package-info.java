/*
 * This library is distributed under a modified BSD license.  See the included
 * LICENSE file for details.
 */

/**
 * AI 能力的界面装配：审查解析器、幽灵文本、悬浮解释与对话侧栏。
 *
 * <p>这里的类都以 Swing 组件或监听器的形式存在，因此全部要求运行在 EDT 上；
 * 后台结果统一通过 {@code SwingUtilities.invokeLater} 回到界面线程。
 * 纯逻辑部分委托给 {@code ai} 包，便于测试。</p>
 *
 * @author Oiyuu
 * @version 0.3.0
 */
package org.fife.ui.aieditor.ai.ui;
