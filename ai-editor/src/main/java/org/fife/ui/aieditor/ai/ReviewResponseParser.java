/*
 * This library is distributed under a modified BSD license.  See the included
 * LICENSE file for details.
 */
package org.fife.ui.aieditor.ai;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonSyntaxException;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * 把模型返回的 JSON 文本解析为 {@link ReviewFinding} 列表。
 *
 * <p>大模型的输出从来不是严格可靠的：常见的偏差包括包一层 ```json 代码块、
 * 在 JSON 前后补一句「好的，以下是审查结果」、把行号写成字符串、
 * 甚至返回一个裸数组。解析器因此按「容错优先」实现：先截取最外层的大括号，
 * 再逐字段宽松取值，任何一条解析失败都只丢弃该条，不影响其余结果。</p>
 *
 * @author Oiyuu
 * @version 0.3.0
 */
public final class ReviewResponseParser {

	private static final Logger LOGGER = Logger.getLogger(ReviewResponseParser.class.getName());

	/**
	 * 工具类不允许被实例化。
	 */
	private ReviewResponseParser() {
	}

	/**
	 * 解析审查结果。
	 *
	 * @param raw 模型原始输出
	 * @param lineCount 当前文档总行数，用于过滤越界行号
	 * @return 审查意见列表，永不为 {@code null}
	 */
	public static List<ReviewFinding> parse(String raw, int lineCount) {
		if (raw == null) {
			return Collections.emptyList();
		}
		String json = extractJsonObject(raw);
		if (json.isEmpty()) {
			return Collections.emptyList();
		}
		try {
			JsonElement root = JsonParser.parseString(json);
			if (!root.isJsonObject()) {
				return Collections.emptyList();
			}
			JsonObject object = root.getAsJsonObject();
			JsonArray array = object.has("findings") && object.get("findings").isJsonArray() ?
					object.getAsJsonArray("findings") :
					new JsonArray();
			List<ReviewFinding> findings = new ArrayList<>();
			for (JsonElement element : array) {
				ReviewFinding finding = toFinding(element, lineCount);
				if (finding != null) {
					findings.add(finding);
				}
			}
			return findings;
		}
		catch (JsonSyntaxException | IllegalStateException ex) {
			LOGGER.log(Level.FINE, "模型返回的审查结果不是合法 JSON，已忽略", ex);
			return Collections.emptyList();
		}
	}

	/**
	 * 截取文本中第一个左大括号到最后一个右大括号之间的内容。
	 *
	 * @param raw 原始文本
	 * @return JSON 片段；不存在大括号时返回空字符串
	 */
	static String extractJsonObject(String raw) {
		int start = raw.indexOf('{');
		int end = raw.lastIndexOf('}');
		if (start < 0 || end <= start) {
			return "";
		}
		return raw.substring(start, end + 1);
	}

	/**
	 * 把单个 JSON 元素转换为审查意见。
	 *
	 * @param element JSON 元素
	 * @param lineCount 文档总行数
	 * @return 审查意见；字段非法或行号越界时返回 {@code null}
	 */
	private static ReviewFinding toFinding(JsonElement element, int lineCount) {
		if (!element.isJsonObject()) {
			return null;
		}
		JsonObject object = element.getAsJsonObject();
		int line = readInt(object, "line", -1);
		String message = readString(object, "message");
		if (line <= 0 || message.isEmpty()) {
			return null;
		}
		if (lineCount > 0 && line > lineCount) {
			return null;
		}
		String severity = readString(object, "severity");
		String suggestion = readString(object, "suggestion");
		return new ReviewFinding(line, ReviewFinding.Severity.fromString(severity), message, suggestion);
	}

	/**
	 * 宽松地读取一个整数字段，兼容数字与数字字符串两种写法。
	 *
	 * @param object 对象
	 * @param key 字段名
	 * @param fallback 缺省值
	 * @return 整数值
	 */
	private static int readInt(JsonObject object, String key, int fallback) {
		if (!object.has(key) || object.get(key).isJsonNull()) {
			return fallback;
		}
		try {
			return object.get(key).getAsInt();
		}
		catch (NumberFormatException | UnsupportedOperationException ex) {
			return fallback;
		}
	}

	/**
	 * 宽松地读取一个字符串字段。
	 *
	 * @param object 对象
	 * @param key 字段名
	 * @return 字符串值，缺失时返回空字符串
	 */
	private static String readString(JsonObject object, String key) {
		if (!object.has(key) || object.get(key).isJsonNull()) {
			return "";
		}
		try {
			return object.get(key).getAsString().trim();
		}
		catch (UnsupportedOperationException ex) {
			return "";
		}
	}
}
