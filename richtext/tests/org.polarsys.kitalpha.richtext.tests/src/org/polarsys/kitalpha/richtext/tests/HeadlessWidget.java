/*******************************************************************************
 * Copyright (c) 2026 Obeo.
 * This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License 2.0 which is available at
 * https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 *******************************************************************************/
package org.polarsys.kitalpha.richtext.tests;

import java.util.ArrayList;
import java.util.List;

import org.eclipse.swt.events.FocusListener;
import org.eclipse.swt.events.KeyListener;
import org.eclipse.swt.events.ModifyListener;
import org.eclipse.swt.widgets.Composite;
import org.polarsys.kitalpha.richtext.common.impl.AbstractMDERichTextWidget;

/** Model a browser which cannot be queried synchronously during a callback. */
public final class HeadlessWidget extends AbstractMDERichTextWidget {

	public final List<Runnable> refreshes = new ArrayList<>();
	private boolean editable = true;
	private String html;

	public HeadlessWidget() {
		super(null);
	}

	@Override
	protected boolean isEditableForBrowserSave() {
		return editable;
	}

	@Override
	protected void refreshAfterBrowserSave(Runnable refresh) {
		refreshes.add(refresh);
	}

	@Override
	public boolean isEditable() {
		throw new AssertionError("Unexpected browser permission query");
	}

	@Override
	public String getText() {
		return html;
	}

	@Override
	public void setText(String text) {
		html = text;
	}

	@Override
	public boolean setBaseHrefPath(String path) { return false; }
	@Override
	public void setVisible(boolean visible) { }
	@Override
	public void insertText(String text) { }
	@Override
	public void insertRawText(String text) { }
	@Override
	public String getSelectedText() { return ""; }
	@Override
	public String getSelectedRawText() { return ""; }
	@Override
	public void setEditable(boolean editable) { this.editable = editable; }
	@Override
	public boolean isReady() { return true; }
	@Override
	public void updateToolbar() { }
	@Override
	public boolean setToolbarItemState(String command, String state) { return false; }
	@Override
	public void updateEditor() { }
	@Override
	public boolean setFocus() { return false; }
	@Override
	public boolean forceFocus() { return false; }
	@Override
	public boolean hasFocus() { return false; }
	@Override
	public void addFocusListener(FocusListener listener) { }
	@Override
	public void removeFocusListener(FocusListener listener) { }
	@Override
	public void addModifyListener(ModifyListener listener) { }
	@Override
	public void removeModifyListener(ModifyListener listener) { }
	@Override
	public void addKeyListener(KeyListener listener) { }
	@Override
	public void removeKeyListener(KeyListener listener) { }
	@Override
	public void setParent(Composite parent) { }
	@Override
	public Composite getParent() { return null; }
	@Override
	public void installListenersOnReadyInstance() { }
}
