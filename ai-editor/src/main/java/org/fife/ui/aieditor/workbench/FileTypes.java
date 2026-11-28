/*
 * This library is distributed under a modified BSD license.  See the included
 * LICENSE file for details.
 */
package org.fife.ui.aieditor.workbench;

import org.fife.ui.rsyntaxtextarea.SyntaxConstants;

import java.io.File;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 文件扩展名与语法高亮风格的映射。
 *
 * <p>只覆盖常见文本格式：二进制文件不进编辑器，列进来反而会让用户在
 * 文件树里误点后看到满屏乱码。</p>
 *
 * @author Oiyuu
 * @version 0.3.0
 */
public final class FileTypes {

	private static final Map<String, String> EXTENSION_TO_STYLE = new LinkedHashMap<>();

	static {
		map(SyntaxConstants.SYNTAX_STYLE_JAVA, "java");
		map(SyntaxConstants.SYNTAX_STYLE_C, "c", "h");
		map(SyntaxConstants.SYNTAX_STYLE_CPLUSPLUS, "cpp", "cc", "cxx", "hpp");
		map(SyntaxConstants.SYNTAX_STYLE_CSHARP, "cs");
		map(SyntaxConstants.SYNTAX_STYLE_PYTHON, "py");
		map(SyntaxConstants.SYNTAX_STYLE_GROOVY, "gradle", "groovy");
		map(SyntaxConstants.SYNTAX_STYLE_KOTLIN, "kt", "kts");
		map(SyntaxConstants.SYNTAX_STYLE_JAVASCRIPT, "js", "mjs");
		map(SyntaxConstants.SYNTAX_STYLE_TYPESCRIPT, "ts");
		map(SyntaxConstants.SYNTAX_STYLE_HTML, "html", "htm");
		map(SyntaxConstants.SYNTAX_STYLE_CSS, "css");
		map(SyntaxConstants.SYNTAX_STYLE_XML, "xml", "xsd", "fxml");
		map(SyntaxConstants.SYNTAX_STYLE_JSON, "json");
		map(SyntaxConstants.SYNTAX_STYLE_YAML, "yml", "yaml");
		map(SyntaxConstants.SYNTAX_STYLE_MARKDOWN, "md", "markdown");
		map(SyntaxConstants.SYNTAX_STYLE_PROPERTIES_FILE, "properties", "ini", "cfg", "conf");
		map(SyntaxConstants.SYNTAX_STYLE_SQL, "sql");
		map(SyntaxConstants.SYNTAX_STYLE_UNIX_SHELL, "sh", "bash");
		map(SyntaxConstants.SYNTAX_STYLE_WINDOWS_BATCH, "bat", "cmd");
		map(SyntaxConstants.SYNTAX_STYLE_PHP, "php");
		map(SyntaxConstants.SYNTAX_STYLE_RUBY, "rb");
		map(SyntaxConstants.SYNTAX_STYLE_LUA, "lua");
		map(SyntaxConstants.SYNTAX_STYLE_DOCKERFILE, "dockerfile");
		map(SyntaxConstants.SYNTAX_STYLE_NONE, "txt", "log", "csv", "text");
	}

	/**
	 * 工具类不允许被实例化。
	 */
	private FileTypes() {
	}

	/**
	 * 注册一类扩展名。
	 *
	 * @param style 语法风格键
	 * @param extensions 扩展名（小写，不含点）
	 */
	private static void map(String style, String... extensions) {
		for (String extension : extensions) {
			EXTENSION_TO_STYLE.put(extension, style);
		}
	}

	/**
	 * 判断文件是否适合在编辑器中打开。
	 *
	 * @param file 文件
	 * @return 文本文件返回 {@code true}
	 */
	public static boolean isTextFile(File file) {
		if (file == null || file.isDirectory()) {
			return false;
		}
		String name = file.getName();
		if ("Dockerfile".equalsIgnoreCase(name) || "Makefile".equalsIgnoreCase(name)) {
			return true;
		}
		return EXTENSION_TO_STYLE.containsKey(extensionOf(name));
	}

	/**
	 * 返回文件对应的语法风格。
	 *
	 * @param file 文件，可为 {@code null}
	 * @return 语法风格键；未知类型返回纯文本
	 */
	public static String styleOf(File file) {
		if (file == null) {
			return SyntaxConstants.SYNTAX_STYLE_NONE;
		}
		return styleOf(file.getName());
	}

	/**
	 * 返回文件名对应的语法风格。
	 *
	 * @param fileName 文件名
	 * @return 语法风格键；未知类型返回纯文本
	 */
	public static String styleOf(String fileName) {
		if (fileName == null) {
			return SyntaxConstants.SYNTAX_STYLE_NONE;
		}
		if ("Dockerfile".equalsIgnoreCase(fileName)) {
			return SyntaxConstants.SYNTAX_STYLE_DOCKERFILE;
		}
		if ("Makefile".equalsIgnoreCase(fileName)) {
			return SyntaxConstants.SYNTAX_STYLE_MAKEFILE;
		}
		String style = EXTENSION_TO_STYLE.get(extensionOf(fileName));
		return style == null ? SyntaxConstants.SYNTAX_STYLE_NONE : style;
	}

	/**
	 * 返回全部受支持的扩展名。
	 *
	 * @return 不可变集合
	 */
	public static Set<String> supportedExtensions() {
		return Collections.unmodifiableSet(EXTENSION_TO_STYLE.keySet());
	}

	/**
	 * 取小写扩展名。
	 *
	 * @param fileName 文件名
	 * @return 不含点的扩展名；无扩展名时返回空字符串
	 */
	private static String extensionOf(String fileName) {
		int dot = fileName.lastIndexOf('.');
		if (dot < 0 || dot == fileName.length() - 1) {
			return "";
		}
		return fileName.substring(dot + 1).toLowerCase(Locale.ROOT);
	}
}
