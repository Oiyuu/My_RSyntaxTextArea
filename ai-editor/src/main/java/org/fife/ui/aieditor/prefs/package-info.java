/*
 * This library is distributed under a modified BSD license.  See the included
 * LICENSE file for details.
 */

/**
 * 界面偏好的模型与持久化。
 *
 * <p>与 AI 配置分开存放：偏好不含敏感信息，损坏的代价也低，
 * 因此采用「读不到就用默认值」的简单策略即可。</p>
 *
 * @author Oiyuu
 * @version 0.3.0
 */
package org.fife.ui.aieditor.prefs;
