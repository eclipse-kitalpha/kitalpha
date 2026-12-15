/*******************************************************************************
 * Copyright (c) 2026 Obeo.
 * This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License 2.0 which is available at
 * https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 *******************************************************************************/
package org.polarsys.kitalpha.richtext.widget.internal;

import org.eclipse.core.commands.Command;
import org.eclipse.core.commands.ExecutionEvent;
import org.eclipse.core.commands.ExecutionException;
import org.eclipse.core.commands.IExecutionListener;
import org.eclipse.core.commands.NotHandledException;
import org.eclipse.swt.browser.Browser;
import org.eclipse.ui.IWorkbenchCommandConstants;
import org.eclipse.ui.PlatformUI;
import org.eclipse.ui.commands.ICommandService;
import org.polarsys.kitalpha.richtext.common.impl.AbstractMDERichTextWidget;
import org.polarsys.kitalpha.richtext.common.intf.MDERichTextWidget;
import org.polarsys.kitalpha.richtext.nebula.widget.MDENebulaBasedRichTextWidget;

/** Commit RichText edits before the Eclipse command can persist the Sirius session. */
public final class RichTextSaveListener implements IExecutionListener {

	private final MDENebulaBasedRichTextWidget widget;

	private RichTextSaveListener(MDENebulaBasedRichTextWidget widget) {
		this.widget = widget;
	}

	public static void install(MDERichTextWidget widget) {
		if (!(widget instanceof MDENebulaBasedRichTextWidget nebula) || nebula.getBrowser() == null) {
			return;
		}
		ICommandService commands = PlatformUI.getWorkbench().getService(ICommandService.class);
		Command save = commands.getCommand(IWorkbenchCommandConstants.FILE_SAVE);
		Command saveAll = commands.getCommand(IWorkbenchCommandConstants.FILE_SAVE_ALL);
		RichTextSaveListener listener = new RichTextSaveListener(nebula);
		save.addExecutionListener(listener);
		saveAll.addExecutionListener(listener);
		nebula.getBrowser().addDisposeListener(event -> {
			save.removeExecutionListener(listener);
			saveAll.removeExecutionListener(listener);
		});
	}

	public static boolean usesEdge(MDERichTextWidget widget) {
		if (widget instanceof AbstractMDERichTextWidget && widget instanceof MDENebulaBasedRichTextWidget nebula) {
			Browser browser = nebula.getBrowser();
			return browser != null && !browser.isDisposed() && "edge".equals(browser.getBrowserType()); //$NON-NLS-1$
		}
		return false;
	}

	public static void saveBeforeSession(MDERichTextWidget widget) {
		// During an Edge accelerator callback, evaluate() returns null for both focus and HTML.
		if (usesEdge(widget)) {
			((AbstractMDERichTextWidget) widget).flushPendingContent();
		} else {
			widget.saveContent();
		}
	}

	@Override
	public void preExecute(String commandId, ExecutionEvent event) {
		if (widget.isEditorDisposed()) {
			return;
		}
		if (usesEdge(widget)) {
			((AbstractMDERichTextWidget) widget).flushPendingContent();
		} else if (widget.hasFocus()) {
			widget.saveContent();
		}
	}

	@Override
	public void postExecuteSuccess(String commandId, Object returnValue) {
		if (!widget.isEditorDisposed() && (usesEdge(widget) ? widget.isDirtyStateUpdated() : widget.hasFocus())) {
			widget.setDirtyStateUpdated(false);
		}
	}

	@Override
	public void postExecuteFailure(String commandId, ExecutionException exception) {
		// Only a successful save starts a new edit.
	}

	@Override
	public void notHandled(String commandId, NotHandledException exception) {
		// Keep the current edit.
	}
}
