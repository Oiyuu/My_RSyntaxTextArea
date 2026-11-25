/*
 * This library is distributed under a modified BSD license.  See the included
 * LICENSE file for details.
 */
package org.fife.ui.aieditor.prefs;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonSyntaxException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * 把 {@link EditorPreferences} 持久化到 {@code ~/.ai-editor/prefs.json}。
 *
 * <p>与 AI 配置一样遵循「损坏即降级」：解析失败时回到默认值并备份原文件，
 * 绝不因为一个偏好文件让应用起不来。</p>
 *
 * @author Oiyuu
 * @version 0.3.0
 */
public final class PreferencesStore {

	private static final Logger LOGGER = Logger.getLogger(PreferencesStore.class.getName());

	private static final String DIR_NAME = ".ai-editor";

	private static final String FILE_NAME = "prefs.json";

	private final Path path;
	private final Gson gson;

	/**
	 * 使用默认位置 {@code ~/.ai-editor/prefs.json} 创建读写器。
	 */
	public PreferencesStore() {
		this(defaultPath());
	}

	/**
	 * 创建指向指定文件的读写器，便于测试。
	 *
	 * @param path 文件路径，不可为 {@code null}
	 */
	public PreferencesStore(Path path) {
		this.path = java.util.Objects.requireNonNull(path, "path 不可为 null");
		this.gson = new GsonBuilder().setPrettyPrinting().create();
	}

	/**
	 * 返回默认文件路径。
	 *
	 * @return {@code ~/.ai-editor/prefs.json}
	 */
	public static Path defaultPath() {
		String home = System.getProperty("user.home");
		return Paths.get(home == null ? "." : home, DIR_NAME, FILE_NAME);
	}

	/**
	 * 读取偏好。
	 *
	 * @return 偏好对象；文件缺失或损坏时返回默认值
	 */
	public EditorPreferences load() {
		if (!Files.exists(path)) {
			return new EditorPreferences();
		}
		try {
			String json = new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
			if (json.trim().isEmpty()) {
				return new EditorPreferences();
			}
			EditorPreferences parsed = gson.fromJson(json, EditorPreferences.class);
			if (parsed == null) {
				return new EditorPreferences();
			}
			parsed.normalize();
			return parsed;
		}
		catch (JsonSyntaxException ex) {
			LOGGER.log(Level.WARNING, "偏好文件格式非法，已使用默认值：" + path, ex);
			backupBrokenFile();
			return new EditorPreferences();
		}
		catch (IOException ex) {
			LOGGER.log(Level.WARNING, "偏好文件读取失败，已使用默认值", ex);
			return new EditorPreferences();
		}
	}

	/**
	 * 写出偏好。失败仅记录日志，不影响正在进行的操作。
	 *
	 * @param preferences 待保存的偏好，不可为 {@code null}
	 */
	public void save(EditorPreferences preferences) {
		try {
			Path parent = path.getParent();
			if (parent != null) {
				Files.createDirectories(parent);
			}
			Files.write(path, gson.toJson(preferences).getBytes(StandardCharsets.UTF_8));
		}
		catch (IOException ex) {
			LOGGER.log(Level.WARNING, "偏好文件写入失败：" + path, ex);
		}
	}

	/**
	 * 把损坏的偏好文件改名备份。
	 */
	private void backupBrokenFile() {
		try {
			Files.move(path, Paths.get(path + ".broken"),
					java.nio.file.StandardCopyOption.REPLACE_EXISTING);
		}
		catch (IOException ex) {
			LOGGER.log(Level.FINE, "无法备份损坏的偏好文件", ex);
		}
	}

	/**
	 * 返回本读写器使用的文件路径。
	 *
	 * @return 文件路径
	 */
	public Path getPath() {
		return path;
	}
}
