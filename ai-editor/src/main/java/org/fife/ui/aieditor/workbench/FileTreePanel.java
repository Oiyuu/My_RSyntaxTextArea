/*
 * This library is distributed under a modified BSD license.  See the included
 * LICENSE file for details.
 */
package org.fife.ui.aieditor.workbench;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTree;
import javax.swing.event.TreeExpansionEvent;
import javax.swing.event.TreeWillExpandListener;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeCellRenderer;
import javax.swing.tree.DefaultTreeModel;
import javax.swing.tree.TreePath;
import javax.swing.tree.ExpandVetoException;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;

/**
 * 左侧文件树。
 *
 * <p>采用懒加载：只有用户展开某个目录时才去读它的子项。仓库根目录下有
 * 近千个文件，一次性全部读出来会让打开文件夹明显卡顿，而用户通常只会
 * 进入其中一两个包。</p>
 *
 * <p>过滤规则只保留目录与常见文本文件，并跳过构建产物与版本库目录：
 * 把 {@code build/} 里的 class 文件列出来除了干扰视线没有任何价值。</p>
 *
 * @author Oiyuu
 * @version 0.3.0
 */
public final class FileTreePanel extends JPanel {

	private static final long serialVersionUID = 1L;

	private static final Set<String> IGNORED_DIRECTORIES = Set.of(
			".git", ".gradle", ".idea", ".settings", "build", "out", "target", "node_modules", "bin");

	private final JTree tree;
	private final FileNode rootNode;
	private final JLabel rootLabel;
	private final DefaultTreeModel model;

	private Consumer<File> openHandler = file -> { };
	private File rootDirectory;

	/**
	 * 创建文件树面板。必须在 EDT 上调用。
	 */
	public FileTreePanel() {
		super(new BorderLayout());
		this.rootNode = new FileNode(null);
		this.model = new DefaultTreeModel(rootNode);
		this.tree = new JTree(model);
		this.rootLabel = new JLabel("未打开文件夹");

		tree.setRootVisible(true);
		tree.setShowsRootHandles(true);
		tree.setCellRenderer(new Renderer());
		tree.setRowHeight(22);
		tree.addTreeWillExpandListener(new TreeWillExpandListener() {
			@Override
			public void treeWillExpand(TreeExpansionEvent event) throws ExpandVetoException {
				Object node = event.getPath().getLastPathComponent();
				if (node instanceof FileNode) {
					ensureChildren((FileNode) node);
				}
			}

			@Override
			public void treeWillCollapse(TreeExpansionEvent event) throws ExpandVetoException {
				// 折叠不需要处理
			}
		});
		tree.addMouseListener(new MouseAdapter() {
			@Override
			public void mouseClicked(MouseEvent event) {
				if (event.getClickCount() == 2) {
					openNodeAt(event);
				}
			}
		});

		add(createHeader(), BorderLayout.NORTH);
		add(new JScrollPane(tree), BorderLayout.CENTER);
		setBorder(BorderFactory.createEmptyBorder());
	}

	/**
	 * 创建顶部标题栏。
	 *
	 * @return 标题栏
	 */
	private JPanel createHeader() {
		rootLabel.setFont(rootLabel.getFont().deriveFont(Font.BOLD, 12f));
		rootLabel.setBorder(BorderFactory.createEmptyBorder(6, 8, 4, 4));
		JPanel header = new JPanel(new BorderLayout());
		header.add(rootLabel, BorderLayout.CENTER);
		JPanel filler = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
		header.add(filler, BorderLayout.EAST);
		return header;
	}

	/**
	 * 设置根目录。
	 *
	 * @param directory 目录；传 {@code null} 表示清空
	 */
	public void setRoot(File directory) {
		this.rootDirectory = directory;
		rootNode.removeAllChildren();
		rootNode.setFile(directory);
		rootNode.setLoaded(false);
		if (directory != null) {
			rootLabel.setText(directory.getName().isEmpty() ? directory.getAbsolutePath() : directory.getName());
			rootLabel.setToolTipText(directory.getAbsolutePath());
			ensureChildren(rootNode);
			tree.expandPath(new TreePath(rootNode.getPath()));
		}
		else {
			rootLabel.setText("未打开文件夹");
			rootLabel.setToolTipText(null);
		}
		model.reload();
	}

	/**
	 * 刷新根目录。
	 */
	public void refresh() {
		setRoot(rootDirectory);
	}

	/**
	 * 返回当前根目录。
	 *
	 * @return 目录；未打开时返回 {@code null}
	 */
	public File getRootDirectory() {
		return rootDirectory;
	}

	/**
	 * 设置文件打开回调。
	 *
	 * @param handler 回调，不可为 {@code null}
	 */
	public void setOpenHandler(Consumer<File> handler) {
		this.openHandler = handler == null ? file -> { } : handler;
	}

	/**
	 * 确保节点已加载子项。
	 *
	 * @param node 节点
	 */
	private void ensureChildren(FileNode node) {
		if (node.isLoaded() || node.getFile() == null || !node.getFile().isDirectory()) {
			return;
		}
		node.removeAllChildren();
		File[] children = node.getFile().listFiles();
		if (children != null) {
			List<File> visible = new ArrayList<>();
			for (File child : children) {
				if (isVisible(child)) {
					visible.add(child);
				}
			}
			visible.sort(Comparator.comparing(File::isFile).thenComparing(
					file -> file.getName().toLowerCase(Locale.ROOT)));
			for (File child : visible) {
				FileNode childNode = new FileNode(child);
				if (child.isDirectory()) {
					childNode.add(new DefaultMutableTreeNode("…"));
				}
				node.add(childNode);
			}
		}
		node.setLoaded(true);
		model.reload(node);
	}

	/**
	 * 判断文件是否应出现在树中。
	 *
	 * @param file 文件
	 * @return 可见时返回 {@code true}
	 */
	private static boolean isVisible(File file) {
		String name = file.getName();
		if (name.startsWith(".")) {
			return false;
		}
		if (file.isDirectory()) {
			return !IGNORED_DIRECTORIES.contains(name);
		}
		return FileTypes.isTextFile(file);
	}

	/**
	 * 双击打开文件。
	 *
	 * @param event 鼠标事件
	 */
	private void openNodeAt(MouseEvent event) {
		TreePath path = tree.getPathForLocation(event.getX(), event.getY());
		if (path == null) {
			return;
		}
		Object last = path.getLastPathComponent();
		if (last instanceof FileNode) {
			File file = ((FileNode) last).getFile();
			if (file != null && file.isFile()) {
				openHandler.accept(file);
			}
		}
	}

	/**
	 * 文件树节点。
	 */
	private static final class FileNode extends DefaultMutableTreeNode {

		private static final long serialVersionUID = 1L;

		private boolean loaded;

		/**
		 * 创建节点。
		 *
		 * @param file 关联文件，根节点可为 {@code null}
		 */
		FileNode(File file) {
			super(file);
		}

		/**
		 * 返回关联文件。
		 *
		 * @return 文件
		 */
		File getFile() {
			return (File) getUserObject();
		}

		/**
		 * 设置关联文件。
		 *
		 * @param file 文件
		 */
		void setFile(File file) {
			setUserObject(file);
		}

		/**
		 * 返回子项是否已加载。
		 *
		 * @return 已加载返回 {@code true}
		 */
		boolean isLoaded() {
			return loaded;
		}

		/**
		 * 设置子项加载状态。
		 *
		 * @param loaded 已加载则为 {@code true}
		 */
		void setLoaded(boolean loaded) {
			this.loaded = loaded;
		}
	}

	/**
	 * 文件树渲染器：目录与文件使用不同图标，并根据扩展名做轻微着色。
	 */
	private static final class Renderer extends DefaultTreeCellRenderer {

		private static final long serialVersionUID = 1L;

		@Override
		public Component getTreeCellRendererComponent(JTree tree, Object value, boolean selected,
				boolean expanded, boolean leaf, int row, boolean hasFocus) {
			super.getTreeCellRendererComponent(tree, value, selected, expanded, leaf, row, hasFocus);
			if (value instanceof FileNode) {
				File file = ((FileNode) value).getFile();
				if (file == null) {
					setText("（未打开）");
				}
				else {
					setText(file.getName().isEmpty() ? file.getAbsolutePath() : file.getName());
					setToolTipText(file.getAbsolutePath());
					setIcon(null);
				}
			}
			return this;
		}
	}

	/**
	 * 返回受支持的文件数，便于状态展示与测试。
	 *
	 * @param directory 目录
	 * @return 直接子项中可见的文件数
	 */
	public static int countVisibleFiles(File directory) {
		File[] files = directory == null ? null : directory.listFiles();
		if (files == null) {
			return 0;
		}
		return (int) Arrays.stream(files).filter(FileTreePanel::isVisible).count();
	}
}
