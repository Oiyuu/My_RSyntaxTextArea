/*
 * This library is distributed under a modified BSD license.  See the included
 * LICENSE file for details.
 */
package org.fife.ui.aieditor;

import org.fife.ui.aieditor.ai.AiAssistant;
import org.fife.ui.aieditor.config.AiConfig;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dialog;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.Window;
import java.util.function.Consumer;

/**
 * AI 配置对话框。
 *
 * <p>只暴露四个真正需要用户填写的字段：服务地址、模型名、密钥与温度。
 * 超时、最大 token 这类参数留在配置文件里，避免把对话框做成参数面板。</p>
 *
 * <p>密钥输入框使用 {@link JPasswordField}，并在说明中明确「留空即使用离线演示」，
 * 防止用户误以为必须配置才能用。</p>
 *
 * @author Oiyuu
 * @version 0.3.0
 */
public final class AiSettingsDialog extends JDialog {

	private static final long serialVersionUID = 1L;

	private final AiAssistant assistant;
	private final Consumer<String> statusConsumer;
	private final JTextField baseUrlField;
	private final JTextField modelField;
	private final JPasswordField apiKeyField;
	private final JTextField temperatureField;

	/**
	 * 以模态方式打开对话框。
	 *
	 * @param owner 父窗口，可为 {@code null}
	 * @param assistant AI 门面，不可为 {@code null}
	 * @param statusConsumer 状态提示回调，可为 {@code null}
	 */
	public static void showDialog(Window owner, AiAssistant assistant, Consumer<String> statusConsumer) {
		AiSettingsDialog dialog = new AiSettingsDialog(owner, assistant, statusConsumer);
		dialog.setVisible(true);
	}

	/**
	 * 创建对话框。
	 *
	 * @param owner 父窗口
	 * @param assistant AI 门面
	 * @param statusConsumer 状态提示回调
	 */
	private AiSettingsDialog(Window owner, AiAssistant assistant, Consumer<String> statusConsumer) {
		super(owner, "AI 设置", Dialog.ModalityType.APPLICATION_MODAL);
		this.assistant = assistant;
		this.statusConsumer = statusConsumer;
		AiConfig config = assistant.getConfig();
		this.baseUrlField = new JTextField(config.getBaseUrl(), 28);
		this.modelField = new JTextField(config.getModel(), 28);
		this.apiKeyField = new JPasswordField(config.getApiKey(), 28);
		this.temperatureField = new JTextField(String.valueOf(config.getTemperature()), 8);

		setLayout(new BorderLayout(0, 8));
		add(createForm(), BorderLayout.CENTER);
		add(createButtons(), BorderLayout.SOUTH);
		setDefaultCloseOperation(DISPOSE_ON_CLOSE);
		pack();
		setLocationRelativeTo(owner);
	}

	/**
	 * 创建表单区。
	 *
	 * @return 表单面板
	 */
	private JPanel createForm() {
		JPanel form = new JPanel(new GridLayout(0, 2, 10, 8));
		form.setBorder(BorderFactory.createEmptyBorder(14, 16, 6, 16));
		form.add(new JLabel("服务地址"));
		form.add(baseUrlField);
		form.add(new JLabel("模型名"));
		form.add(modelField);
		form.add(new JLabel("API Key"));
		form.add(apiKeyField);
		form.add(new JLabel("温度"));
		form.add(temperatureField);

		JPanel hint = new JPanel();
		hint.setLayout(new BoxLayout(hint, BoxLayout.Y_AXIS));
		hint.setBorder(BorderFactory.createEmptyBorder(0, 16, 8, 16));
		JLabel line1 = new JLabel("留空 API Key 时使用离线演示引擎，不会发起任何网络请求。");
		JLabel line2 = new JLabel("服务地址需兼容 OpenAI 的 /chat/completions 接口。");
		line1.setAlignmentX(Component.LEFT_ALIGNMENT);
		line2.setAlignmentX(Component.LEFT_ALIGNMENT);
		hint.add(line1);
		hint.add(Box.createVerticalStrut(4));
		hint.add(line2);

		JPanel wrapper = new JPanel(new BorderLayout());
		wrapper.add(form, BorderLayout.CENTER);
		wrapper.add(hint, BorderLayout.SOUTH);
		return wrapper;
	}

	/**
	 * 创建底部按钮。
	 *
	 * @return 按钮面板
	 */
	private JPanel createButtons() {
		JButton cancel = new JButton("取消");
		cancel.addActionListener(event -> dispose());
		JButton save = new JButton("保存");
		save.addActionListener(event -> save());
		JPanel panel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 8));
		panel.add(cancel);
		panel.add(save);
		getRootPane().setDefaultButton(save);
		return panel;
	}

	/**
	 * 保存配置并关闭。
	 */
	private void save() {
		AiConfig config = assistant.getConfig();
		String baseUrl = baseUrlField.getText().trim();
		String model = modelField.getText().trim();
		if (baseUrl.isEmpty() || model.isEmpty()) {
			JOptionPane.showMessageDialog(this, "服务地址与模型名不能为空。", "参数不完整",
					JOptionPane.WARNING_MESSAGE);
			return;
		}
		double temperature;
		try {
			temperature = Double.parseDouble(temperatureField.getText().trim());
		}
		catch (NumberFormatException ex) {
			JOptionPane.showMessageDialog(this, "温度需要填写数字，例如 0.2。", "参数不合法",
					JOptionPane.WARNING_MESSAGE);
			return;
		}
		config.setBaseUrl(baseUrl);
		config.setModel(model);
		config.setApiKey(new String(apiKeyField.getPassword()));
		config.setTemperature(Math.max(0, Math.min(2, temperature)));
		assistant.saveConfig();
		if (statusConsumer != null) {
			statusConsumer.accept("AI 配置已保存：" + config.describeSafe());
		}
		dispose();
	}
}
