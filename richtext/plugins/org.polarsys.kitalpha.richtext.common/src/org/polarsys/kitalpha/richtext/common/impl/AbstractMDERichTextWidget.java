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
package org.polarsys.kitalpha.richtext.common.impl;

import java.beans.PropertyChangeEvent;
import java.beans.PropertyChangeListener;
import java.util.Objects;

import org.eclipse.core.runtime.Assert;
import org.eclipse.emf.ecore.EObject;
import org.eclipse.emf.ecore.EStructuralFeature;
import org.eclipse.emf.ecore.resource.Resource;
import org.eclipse.sirius.business.api.image.ImageManagerProvider;
import org.eclipse.sirius.business.api.session.Session;
import org.eclipse.sirius.business.api.session.SessionManager;
import org.eclipse.swt.widgets.Composite;
import org.polarsys.kitalpha.richtext.common.intf.MDERichTextWidget;
import org.polarsys.kitalpha.richtext.common.intf.SaveStrategy;
import org.polarsys.kitalpha.richtext.common.messages.Messages;
import org.polarsys.kitalpha.richtext.common.util.MDERichTextHelper;

/**
 * 
 * @author Faycal Abka
 * @author Minh Tu Ton That
 *
 */
public abstract class AbstractMDERichTextWidget implements MDERichTextWidget {

	private final static MDERichTextPropertyChangeListenerSupport listenersSupports = new MDERichTextPropertyChangeListenerSupport();

	private EObject owner;

	private EStructuralFeature feature;

	private SaveStrategy saveStrategy;

	private long bindingGeneration;

	// Only the latest edit is needed. A binding or strategy change ends its lifetime.
	private PendingEdit pendingContent;

	private Object lastKnownModelValue;

	private record PendingEdit(String html, Object originalValue, Resource resource) {
	}

	private boolean saving;

	public static final String WIDGET_SAVED_PROP = "widgetSaved";

	// Whether the browser is loading its content
	private boolean isLoading = false;

	private final SaveStrategy DEFAULT_SAVE_STRATEGY = new SaveStrategy() {
		@Override
		public void save(String editorText, EObject objectOwner, EStructuralFeature objectFeature) {
			objectOwner.eSet(objectFeature, editorText);
		}
	};

	public AbstractMDERichTextWidget(Composite parent) {
		setSaveStrategy(DEFAULT_SAVE_STRATEGY);
	}

	public AbstractMDERichTextWidget(Composite parent, int style) {
		this(parent);
	}

	@Override
	public EObject getElement() {
		return this.owner;
	}

	@Override
	public EStructuralFeature getFeature() {
		return this.feature;
	}

	@Override
	public void bind(EObject owner, EStructuralFeature feature) {
		// Capella reuses this widget. Commit the previous description while its
		// save strategy is still installed, even when Edge cannot report focus.
		if (pendingContent != null) {
			flushPendingContent();
			pendingContent = null;
		} else if (!saving && this.owner != null && this.feature != null && this.owner != owner && hasFocus()) {
			Session session = SessionManager.INSTANCE.getSession(this.owner);
			if (session != null) {
				saveContent();
			}
		}

		bindingGeneration++;
		this.owner = owner;
		this.feature = feature;

		setBaseHrefPath(MDERichTextHelper.getProjectPath(owner));

		loadContent();
	}

	@Override
	public void loadContent() {
		pendingContent = null;
		setIsLoading(true);
		areNotNull(getElement(), getFeature());
		lastKnownModelValue = getElement().eGet(getFeature());
		String text = lastKnownModelValue instanceof String value ? value : ""; //$NON-NLS-1$

		text = ImageManagerProvider.getImageManager().computeAndConvertPathsToHtmlFromOriginal(getElement(), text);

		setText(text);
		setIsLoading(false);
	}

	public final void loadContentIfChanged() {
		if (!Objects.equals(lastKnownModelValue, getElement().eGet(getFeature()))) {
			loadContent();
		}
	}

	@Override
	public final void saveContent() {
		// Loading and model notifications can trigger another change before the save returns.
		if (!isLoading() && !saving) {
			areNotNull(getElement(), getFeature());
			if (pendingContent != null) {
				flushPendingContent();
			} else {
				captureSave(getText(), false).run();
			}
		}
	}

	/** Remember a subsequent change without opening another model transaction. */
	public final void recordPendingContent(String html) {
		if (html != null && !saving && !isLoading() && owner != null && feature != null && isEditableForBrowserSave()) {
			if (pendingContent == null) {
				pendingContent = new PendingEdit(html, owner.eGet(feature), owner.eResource());
			} else {
				pendingContent = new PendingEdit(html, pendingContent.originalValue(), pendingContent.resource());
			}
		}
	}

	/** Apply the latest change before the workbench saves the session, without reading the browser. */
	public final void flushPendingContent() {
		if (pendingContent == null || saving) {
			return;
		}
		if (owner.eResource() != pendingContent.resource() || owner.eIsProxy()
				|| !Objects.equals(pendingContent.originalValue(), owner.eGet(feature))) {
			// Detachment, a model refresh or undo superseded the buffered edit.
			pendingContent = null;
			return;
		}
		createSaveOperation(pendingContent.html()).run();
	}

	@Override
	public final Runnable createSaveOperation(String editorText) {
		return captureSave(editorText, true);
	}

	private Runnable captureSave(String editorText, boolean fromBrowserCallback) {
		if (saving || isLoading() || editorText == null || owner == null || feature == null
				|| !(fromBrowserCallback ? isEditableForBrowserSave() : isEditable())) {
			return () -> { };
		}
		final EObject savedOwner = owner;
		final EStructuralFeature savedFeature = feature;
		final SaveStrategy savedStrategy = getSaveStrategy();
		final long savedBinding = bindingGeneration;
		final PendingEdit pendingAtCapture = pendingContent;
		return () -> {
			String text = ImageManagerProvider.getImageManager()
					.convertToOriginalPathFromPathUsedForHtml(savedOwner, editorText);
			Object currentValue = savedOwner.eGet(savedFeature);
			if (text == null) {
				return;
			}
			boolean changed = !text.equals(currentValue);
			if (changed) {
				saving = true;
				try {
					savedStrategy.save(text, savedOwner, savedFeature);
				} finally {
					saving = false;
				}
			}
			if (bindingGeneration != savedBinding || getSaveStrategy() != savedStrategy) {
				return;
			}
			Object newValue = savedOwner.eGet(savedFeature);
			if (changed && Objects.equals(currentValue, newValue)) {
				// The strategy declined the write. Keep the edit available for a retry.
				return;
			}
			if (pendingContent == pendingAtCapture) {
				pendingContent = null;
			}
			if (!changed) {
				return;
			}
			lastKnownModelValue = newValue;
			// A precommit listener can replace an embedded image with a resource path.
			if (!Objects.equals(text, newValue)) {
				if (fromBrowserCallback) {
					refreshAfterBrowserSave(() -> {
						if (pendingContent == null && bindingGeneration == savedBinding && getSaveStrategy() == savedStrategy
								&& Objects.equals(newValue, savedOwner.eGet(savedFeature))
								&& editorText.equals(getText())) {
							loadContent();
						}
					});
				} else {
					loadContent();
				}
			}
			firePropertyChangeEvent(new PropertyChangeEvent(this, WIDGET_SAVED_PROP, null, null));
		};
	}

	/** Browser widgets can override this to check permissions without evaluating JavaScript. */
	protected boolean isEditableForBrowserSave() {
		return isEditable();
	}

	/** Schedule browser reconciliation after the current browser callback. */
	protected void refreshAfterBrowserSave(Runnable refresh) {
		refresh.run();
	}

	@Override
	public final void setSaveStrategy(SaveStrategy strategy) {
		Assert.isLegal(strategy != null, Messages.RichTextWidget_Common_NullableStrategy_Error);
		if (this.saveStrategy != strategy) {
			pendingContent = null;
			this.saveStrategy = strategy;
		}
	}

	@Override
	public SaveStrategy getSaveStrategy() {
		return this.saveStrategy;
	}

	/**
	 * 
	 * Escape special characters in the HTML code displayed by the editor.
	 * 
	 * @param value
	 * @return
	 */
	protected String escapeSpecialCharacters(String value) {
		value = value.replace("'", "&#39;"); //$NON-NLS-1$ //$NON-NLS-2$
		// If there is backslash in the HTML code, we do not want the editor to
		// translate it as an escape character.
		value = value.replace("\\", "&#92;"); //$NON-NLS-1$ //$NON-NLS-2$
		return value;
	}

	protected final void areNotNull(Object... objects) {
		if (objects != null) {
			int index = 0;
			for (Object object : objects) {
				index++;
				Assert.isNotNull(object, Messages.bind(Messages.RichTextWidget_Common_Nullable_Value_Error, index));
			}
		}
	}

	@Override
	public void propertyChange(PropertyChangeEvent evt) {
		// Save and dirty-state notifications carry no HTML. Reading a sibling browser
		// here would re-enter WebView2 while the originating callback is running.
		if (!(evt.getNewValue() instanceof String newValue)) {
			return;
		}
		MDERichTextWidget source = (MDERichTextWidget) evt.getSource();
		if (source != this && source.getElement() != null && source.getFeature() != null
				&& source.getElement().equals(getElement()) && source.getFeature().equals(getFeature())) {
			String currentText = getText();
			if (currentText != null && !currentText.equals(newValue)) {
				setText(newValue);
			}
		}
	}

	@Override
	public void addPropertyChangeListener(PropertyChangeListener listener) {
		listenersSupports.addPropertyChangeListener(listener);
	}

	@Override
	public void dispose() {
		// The save should be done here in case of the widget being disposed since the
		// focus lost event is not fired
		saveContent();

		PropertyChangeListener[] propertyChangeListeners = listenersSupports.getPropertyChangeListeners();
		if (propertyChangeListeners != null && propertyChangeListeners.length > 0) {
			for (PropertyChangeListener propertyChangeListener : propertyChangeListeners) {
				listenersSupports.removePropertyChangeListener(propertyChangeListener);
			}
		}
	}

	@Override
	public void firePropertyChangeEvent(PropertyChangeEvent event) {
		if (event.getSource() == this) {
			listenersSupports.fire(event);
		}
	}

	@Override
	public void setIsLoading(boolean isLoading) {
		this.isLoading = isLoading;
	}

	@Override
	public boolean isLoading() {
		return this.isLoading;
	}

}
