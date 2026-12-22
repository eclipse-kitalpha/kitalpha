/*******************************************************************************
 * Copyright (c) 2017, 2026 Thales Global Services S.A.S.
 *  This program and the accompanying materials are made available under the
 *  terms of the Eclipse Public License 2.0 which is available at
 *  http://www.eclipse.org/legal/epl-2.0
 *  
 *  SPDX-License-Identifier: EPL-2.0
 * 
 * Contributors:
 *  Thales Global Services S.A.S - initial API and implementation
 ******************************************************************************/
package org.polarsys.kitalpha.richtext.nebula.widget;

import java.beans.PropertyChangeEvent;
import java.net.URL;
import java.util.Map;

import org.eclipse.core.runtime.Platform;
import org.eclipse.jface.layout.GridDataFactory;
import org.eclipse.jface.preference.IPreferenceStore;
import org.eclipse.nebula.widgets.richtext.RichTextEditor;
import org.eclipse.nebula.widgets.richtext.RichTextEditorConfiguration;
import org.eclipse.swt.SWT;
import org.eclipse.swt.browser.Browser;
import org.eclipse.swt.browser.ProgressEvent;
import org.eclipse.swt.browser.ProgressListener;
import org.eclipse.swt.events.FocusListener;
import org.eclipse.swt.events.KeyListener;
import org.eclipse.swt.events.ModifyListener;
import org.eclipse.swt.widgets.Composite;
import org.polarsys.kitalpha.richtext.common.impl.BrowserBasedMDERichTextWidgetImpl;
import org.polarsys.kitalpha.richtext.common.intf.MDERichTextWidget;
import org.polarsys.kitalpha.richtext.nebula.widget.internal.Activator;
import org.polarsys.kitalpha.richtext.nebula.widget.preferences.IRichTextPreferences;
import org.polarsys.kitalpha.richtext.nebula.widget.toolbar.MDERichTextToolbarItemHandler;
import org.polarsys.kitalpha.richtext.nebula.widget.toolbar.MDEToolbarItem;

/**
 * 
 * @author Faycal Abka
 *
 */
public class MDENebulaBasedRichTextWidgetImpl extends BrowserBasedMDERichTextWidgetImpl
		implements MDENebulaBasedRichTextWidget {

	private static final String SLASH_CHARACTER = "/"; //$NON-NLS-1$
	private static final String FILE_PROTOCOL = "file://"; //$NON-NLS-1$

	private final RichTextEditor editor;
	private final RichTextEditorConfiguration configuration;

	public static final String WIDGET_DIRTY_STATE_UPDATED = "dirtyStateUpdated";

	private boolean editorReady = false;

	private Boolean requestedEditable;

	private String baseHrefPath = null;

	// As a performance improvement, the widget should NOT listen to all change
	// events and update its dirty state. This
	// flag is used to indicate whether the dirty status has been updated
	private boolean dirtyStateUpdated;

	public MDENebulaBasedRichTextWidgetImpl(Composite parent) {
		super(parent);
		int style = getBrowserStyle();
		this.editor = createRichTextEditor(parent, null, style); // default configuration
		this.configuration = getEditorConfiguration();
		GridDataFactory.fillDefaults().grab(true, true).applyTo(this.editor);

		addPropertyChangeListener(this);

		installListeners();

		dirtyStateUpdated = false;

		customizeRichTextConfiguration(this.configuration);
	}

	public MDENebulaBasedRichTextWidgetImpl(Composite parent, MDENebulaRichTextConfiguration configuration) {
		super(parent);
		this.configuration = configuration;
		((MDENebulaRichTextConfiguration) this.configuration).createToolbar();
		int style = getBrowserStyle();
		this.editor = createRichTextEditor(parent, configuration, style); // default
																		// configuration
		GridDataFactory.fillDefaults().grab(true, true).applyTo(this.editor);

		addPropertyChangeListener(this);

		installListeners();

		dirtyStateUpdated = false;

		customizeRichTextConfiguration(this.configuration);
	}

	public MDENebulaBasedRichTextWidgetImpl(Composite parent, int style) {
		super(parent);
		int browserStyle = getBrowserStyle();
		if(browserStyle != -1) {
			style = style & browserStyle;
		}
		this.editor = createRichTextEditor(parent, null, style); // default
		// configuration
		this.configuration = getEditorConfiguration();
		GridDataFactory.fillDefaults().grab(true, true).applyTo(this.editor);

		addPropertyChangeListener(this);

		installListeners();

		dirtyStateUpdated = false;

		customizeRichTextConfiguration(this.configuration);
	}

	public MDENebulaBasedRichTextWidgetImpl(Composite parent, MDENebulaRichTextConfiguration configuration, int style) {
		super(parent);
		this.configuration = configuration;
		((MDENebulaRichTextConfiguration) this.configuration).createToolbar();
		int browserStyle = getBrowserStyle();
		if(browserStyle != -1) {
			style = style & browserStyle;
		}
		this.editor = createRichTextEditor(parent, null, style); // default
		// configuration
		GridDataFactory.fillDefaults().grab(true, true).applyTo(this.editor);

		addPropertyChangeListener(this);

		installListeners();

		dirtyStateUpdated = false;

		customizeRichTextConfiguration(this.configuration);
	}

	protected RichTextEditor createRichTextEditor(Composite parent, RichTextEditorConfiguration editorConfig,
			int style) {
		if (editorConfig == null && style == -1) {
			return new RichTextEditor(parent);
		} else if (editorConfig == null) {
			return new RichTextEditor(parent, style);
		} else if (style == -1) {
			return new RichTextEditor(parent, editorConfig);
		}
		return new RichTextEditor(parent, editorConfig, style);
	}

	protected RichTextEditorConfiguration getEditorConfiguration() {
		return editor.getEditorConfiguration();
	}

	@Override
	public void setDirtyStateUpdated(boolean dirtyStateUpdated) {
		this.dirtyStateUpdated = dirtyStateUpdated;
		// Inform the editor that the dirty state has been updated
		PropertyChangeEvent event = new PropertyChangeEvent(this, WIDGET_DIRTY_STATE_UPDATED, null, null);
		firePropertyChangeEvent(event);
	}

	@Override
	public boolean isDirtyStateUpdated() {
		return dirtyStateUpdated;
	}

	protected void installListeners() {
		if (getBrowser() != null) {
			getBrowser().addProgressListener(new ProgressListener() {

				@Override
				public void completed(ProgressEvent event) {
					editorReady = true;
					installListenersOnReadyInstance();
				}

				@Override
				public void changed(ProgressEvent event) {
					// Do nothing
				}
			});
		}
	}

	/**
	 * Install listener on ready instance event fired by ckEditor
	 */
	public void installListenersOnReadyInstance() {
		// This method is intended to be overriden by sub-classes to add
		// listeners to CKEditor
		// or adding generic listener here.
	}

	@Override
	public Browser getBrowser() {
		return getEditorConfiguration().getBrowser();
	}

	@Override
	public boolean setBaseHrefPath(String baseHref) {
		boolean forceEditorUpdate = false;
		baseHref = getBaseHref(baseHref);
		if (this.baseHrefPath == null || this.baseHrefPath.isEmpty()) {
			this.baseHrefPath = baseHref;
		}

		if (baseHref != null) {
			forceEditorUpdate = setBaseHref(baseHref);
		}

		if (forceEditorUpdate) {
			updateEditor();
		}

		return forceEditorUpdate;
	}

	@Override
	public boolean isReady() {
		return editorReady;
	}

	private String getBaseHref(String baseHref) {
		if (baseHref != null) {
			if (!baseHref.endsWith(SLASH_CHARACTER)) {
				baseHref = baseHref + SLASH_CHARACTER;
			}
			baseHref = FILE_PROTOCOL + baseHref;
		}
		return baseHref;
	}

	private boolean setBaseHref(String baseHref) {
		boolean result = false;
		Map<String, Object> conf = configuration.getAllOptions();
		if (conf.containsKey(MDERichTextConstants.BASE_HREF)) {
			Object oldValue = conf.get(MDERichTextConstants.BASE_HREF);
			result = oldValue == null || !oldValue.equals(this.baseHrefPath) || !this.baseHrefPath.equals(baseHref);
		}
		configuration.setOption(MDERichTextConstants.BASE_HREF, baseHref);
		this.baseHrefPath = baseHref; // update with latest path
		return result;
	}

	@Override
	public void setVisible(boolean visible) {
		if (isReady()) {
			this.setVisible(visible);
		}
	}

	@Override
	public String getText() {
		if (isReady()) {
			return editor.getText();
		}
		return ""; //$NON-NLS-1$
	}

	@Override
	public void setText(String text) {
		if (text != null) {
			text = escapeSpecialCharacters(text);
			int safetyCounter = 0;
			// We ensure a bit that getText has been properly updated
			while (safetyCounter++ < 5) {
				if (editor.isDisposed()) {
					break;
				}
				try {
					String currentValue = getText();
					// We avoid to set several time the same text.
					// With old descriptions, the text getText will be different to the given
					// parameter as browser will refactor the HTML string
          if (currentValue != null && !currentValue.equals(text)) {
						editor.setText(text);
					} else {
						break;
					}
				} catch (Exception e) {
					e.printStackTrace();
					break;
				}
			}
		}
	}

	@Override
	public void insertText(String text) {
		if (text != null && isReady()) {
			text = escapeSpecialCharacters(text);
			editor.insertText(text);
		}
	}

	@Override
	public void insertRawText(String html) {
		if (html != null && isReady()) {
			html = escapeSpecialCharacters(html);
			editor.insertHTML(html);
		}
	}

	@Override
	public String getSelectedText() {
		if (isReady()) {
			return editor.getSelectedText();
		}
		return ""; //$NON-NLS-1$
	}

	@Override
	public String getSelectedRawText() {
		if (isReady()) {
			return editor.getSelectedHTML();
		}
		return "";
	}

	@Override
	public boolean isEditable() {
		if (isReady()) {
			return editor.isEditable();
		}
		return false;
	}

	@Override
	public void setEditable(boolean editable) {
		// Do not accept changes after a revocation, even while the editor is loading.
		requestedEditable = false;
		if (isReady() && !editor.isDisposed()) {
			editor.setEditable(editable);
		}
		requestedEditable = editable;
	}

	@Override
	protected boolean isEditableForBrowserSave() {
		if (!isReady() || editor.isDisposed()) {
			return false;
		}
		if (!"edge".equals(getBrowser().getBrowserType())) { //$NON-NLS-1$
			return isEditable();
		}
		// Edge returns null for nested evaluations, which Nebula treats as editable.
		return requestedEditable != null ? requestedEditable
				: !Boolean.TRUE.equals(configuration.getAllOptions().get(MDERichTextConstants.READ_ONLY_MODE));
	}

	@Override
	protected void refreshAfterBrowserSave(Runnable refresh) {
		Browser browser = getBrowser();
		if (browser != null && !browser.isDisposed()) {
			browser.getDisplay().asyncExec(() -> {
				if (!browser.isDisposed() && !editor.isDisposed()) {
					refresh.run();
				}
			});
		}
	}

	@Override
	public void updateToolbar() {
		if (isReady()) {
			editor.updateToolbar();
		}
	}

	@Override
	public boolean setToolbarItemState(String command, String state) {
		if (isReady()) {
			StringBuilder updateStateScript = getCommand(command).append(".setState(").append(state).append(");"); //$NON-NLS-1$ //$NON-NLS-2$
			return executeScript(updateStateScript.toString());
		}
		return false;
	}

	protected final StringBuilder getCommand(String command) {
		return (new StringBuilder("CKEDITOR.instances.editor.getCommand('")).append(command).append("')"); //$NON-NLS-1$ //$NON-NLS-2$
	}

	@Override
	public void updateEditor() {
		if (isReady() && !editor.isDisposed()) {
			Browser browser = getBrowser();
			if (browser == null || browser.isDisposed()) {
				return;
			}
			// Edge is the default Windows backend in the Eclipse 2025-09 target.
			// Avoid nested toolbar evaluation there while retaining the existing
			// Linux WebKitGTK compatibility path.
			if (Platform.OS_WIN32.equals(Platform.getOS()) && configuration instanceof MDENebulaRichTextConfiguration) {
				((MDENebulaRichTextConfiguration) configuration).updateEditorWithCustomToolbar();
			} else {
				editor.updateEditor();
			}
		}
	}

	@Override
	public boolean setFocus() {
		return editor.setFocus();
	}

	@Override
	public boolean forceFocus() {
		return editor.forceFocus();
	}

	@Override
	public boolean hasFocus() {
		Browser browser = editor.getEditorConfiguration().getBrowser();
		return !browser.isDisposed() && editor.isFocusControl();
	}

	@Override
	public void addFocusListener(FocusListener listener) {
		editor.addFocusListener(listener);
	}

	@Override
	public void removeFocusListener(FocusListener listener) {
		editor.removeFocusListener(listener);
	}

	@Override
	public void addModifyListener(ModifyListener listener) {
		editor.addModifyListener(listener);
	}

	@Override
	public void removeModifyListener(ModifyListener listener) {
		editor.removeModifyListener(listener);
	}

	@Override
	public void addKeyListener(KeyListener listener) {
		editor.addKeyListener(listener);
	}

	@Override
	public void removeKeyListener(KeyListener listener) {
		editor.removeKeyListener(listener);
	}

	@Override
	public void dispose() {
		super.dispose();
		if (!editor.isDisposed()) {
			editor.dispose();
		}
	}

	@Override
	public void addToolbarItem(String name, String command, String label, String toolbar, URL iconPath,
			MDERichTextToolbarItemHandler handler) {
		MDEToolbarItem item = new MDEToolbarItem(this, name, command, escapeToolbarLabel(label), toolbar, iconPath,
				handler);
		configuration.addToolbarButton(item);
	}

	private static String escapeToolbarLabel(String label) {
		// Nebula inserts the label verbatim into a single-quoted JavaScript string.
		if (label == null) {
			return null;
		}
		return label.replace("\\", "\\\\")
				.replace("'", "\\'")
				.replace("\r", "\\r")
				.replace("\n", "\\n")
				.replace("\u2028", "\\u2028")
				.replace("\u2029", "\\u2029");
	}

	@Override
	public void addToolbarItem(MDERichTextWidget richtext, String name, String command, String label, String toolbar,
			URL iconPath, MDERichTextToolbarItemHandler handler) {
		addToolbarItem(name, name, label, toolbar, iconPath, handler);
	}

	@Override
	public void addToolbarItem(MDERichTextWidget richtext, String name, String command, String label, String toolbar,
			URL iconPath) {
		addToolbarItem(name, command, label, toolbar, iconPath, null);
	}

	protected void customizeRichTextConfiguration(RichTextEditorConfiguration configuration) {
		// Do not take the focus on editor startup
		configuration.setOption("startupFocus", false);
	}

	@Override
	public boolean isEditorDisposed() {
		return editor.isDisposed();
	}

	@Override
	public void setParent(Composite parent) {
		editor.setParent(parent);
	}

	@Override
	public Composite getParent() {
		return editor.getParent();
	}
	
	protected int getBrowserStyle() {
		int style = -1;
		if(SWT.getPlatform().equals("win32")) {
			IPreferenceStore preferenceStore = Activator.getDefault().getPreferenceStore();
			boolean forceIE = preferenceStore.getBoolean(IRichTextPreferences.PREFERENCE_FORCE_IE_WIN32);
			if(forceIE) {
				style = SWT.WEBKIT;
			}
		}
		return style;
	}
}
