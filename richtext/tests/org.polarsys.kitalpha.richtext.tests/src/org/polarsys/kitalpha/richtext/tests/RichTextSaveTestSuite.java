/*******************************************************************************
 * Copyright (c) 2026 Obeo.
 * This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License 2.0 which is available at
 * https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 *******************************************************************************/
package org.polarsys.kitalpha.richtext.tests;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.eclipse.emf.ecore.EClass;
import org.eclipse.emf.ecore.EcoreFactory;
import org.eclipse.emf.ecore.EcorePackage;
import org.eclipse.emf.ecore.resource.Resource;
import org.eclipse.emf.ecore.resource.impl.ResourceImpl;
import org.junit.Before;
import org.junit.Test;

/** Exercise the model side of the Edge callbacks without an SWT event loop. */
public class RichTextSaveTestSuite {

	private final EClass element = EcoreFactory.eINSTANCE.createEClass();
	private final HeadlessWidget widget = new HeadlessWidget();
	private final List<String> writes = new ArrayList<>();

	@Before
	public void bindDescription() {
		widget.bind(element, EcorePackage.Literals.ENAMED_ELEMENT__NAME);
		widget.setSaveStrategy((text, owner, feature) -> {
			writes.add(text);
			owner.eSet(feature, text);
		});
	}

	@Test
	public void firstEditIsImmediateAndSaveFlushesOnlyLastEdit() {
		widget.createSaveOperation("a").run();
		widget.recordPendingContent("ab");
		widget.recordPendingContent("abc");
		assertEquals(List.of("a"), writes);

		widget.flushPendingContent();
		assertEquals("abc", element.getName());
		widget.flushPendingContent();
		widget.createSaveOperation("abc").run(); // blur after Ctrl+S
		assertEquals(List.of("a", "abc"), writes);
		assertTrue(widget.refreshes.isEmpty());
	}

	@Test
	public void emptyDescriptionIsAnEdit() {
		widget.createSaveOperation("a").run();
		widget.recordPendingContent("");
		widget.saveContent();
		assertEquals("", element.getName());
	}

	@Test
	public void blurSupersedesPendingChange() {
		widget.recordPendingContent("ab");
		widget.createSaveOperation("abc").run();
		widget.flushPendingContent();
		assertEquals(List.of("abc"), writes);
	}

	@Test
	public void rebindSavesOldOwnerEvenWithoutBrowserFocus() {
		EClass other = EcoreFactory.eINSTANCE.createEClass();
		widget.recordPendingContent("previous");
		widget.bind(other, EcorePackage.Literals.ENAMED_ELEMENT__NAME);
		widget.flushPendingContent();
		assertEquals("previous", element.getName());
		assertNull(other.getName());
	}

	@Test
	public void replacementStrategyNeverReceivesOldEdits() {
		widget.recordPendingContent("old");
		widget.setSaveStrategy((text, owner, feature) -> owner.eSet(feature, "wrong"));
		widget.flushPendingContent();
		assertNull(element.getName());
	}

	@Test
	public void loadingAndReadOnlyCallbacksAreIgnored() {
		widget.setIsLoading(true);
		widget.recordPendingContent("loading");
		widget.setIsLoading(false);
		widget.setEditable(false);
		widget.recordPendingContent("read-only");
		widget.setEditable(true);
		widget.flushPendingContent();
		assertTrue(writes.isEmpty());
	}

	@Test
	public void permissionIsCheckedAgainAtSave() {
		widget.recordPendingContent("edit");
		widget.setEditable(false);
		widget.flushPendingContent();
		assertTrue(writes.isEmpty());
	}

	@Test
	public void modelChangeSupersedesPendingEdit() {
		widget.recordPendingContent("obsolete");
		element.setName("external");
		widget.flushPendingContent();
		assertEquals("external", element.getName());
		assertTrue(writes.isEmpty());
	}

	@Test
	public void externalModelChangeRefreshesDisplayedContent() {
		widget.setText("obsolete");
		widget.recordPendingContent("obsolete");
		element.setName("external");
		widget.loadContentIfChanged();
		assertEquals("external", widget.getText());
		widget.flushPendingContent();
		assertTrue(writes.isEmpty());

		element.setName(null);
		widget.loadContentIfChanged();
		assertEquals("", widget.getText());
	}

	@Test
	public void refreshAfterOwnCommitPreservesNewerTyping() {
		widget.setText("first");
		widget.createSaveOperation("first").run();
		widget.setText("second");
		widget.recordPendingContent("second");

		widget.loadContentIfChanged();
		assertEquals("second", widget.getText());
		widget.flushPendingContent();
		assertEquals(List.of("first", "second"), writes);
	}

	@Test
	public void detachedElementIsNotModifiedBySaveAll() {
		Resource resource = new ResourceImpl();
		resource.getContents().add(element);
		widget.recordPendingContent("obsolete");
		resource.getContents().remove(element);
		widget.flushPendingContent();
		assertTrue(writes.isEmpty());
	}

	@Test
	public void notificationCannotFlushTheSameEditTwice() {
		widget.setSaveStrategy((text, owner, feature) -> {
			writes.add(text);
			widget.flushPendingContent();
			owner.eSet(feature, text);
		});
		widget.recordPendingContent("edit");
		widget.flushPendingContent();
		assertEquals(List.of("edit"), writes);
	}

	@Test
	public void declinedWriteCanBeRetried() {
		widget.setSaveStrategy((text, owner, feature) -> {
			if (!writes.isEmpty()) {
				owner.eSet(feature, text);
			}
			writes.add(text);
		});
		widget.recordPendingContent("edit");
		widget.flushPendingContent();
		assertNull(element.getName());
		widget.flushPendingContent();
		assertEquals("edit", element.getName());
	}

	@Test
	public void newerTypingSurvivesImageReconciliation() {
		widget.setSaveStrategy((text, owner, feature) -> owner.eSet(feature, "stored"));
		widget.createSaveOperation("base64").run();
		assertEquals(1, widget.refreshes.size());
		widget.setText("newer");
		widget.refreshes.get(0).run();
		assertEquals("newer", widget.getText());
	}

	@Test
	public void rewrittenImageIsRefreshedAfterCallback() {
		widget.setSaveStrategy((text, owner, feature) -> owner.eSet(feature, "stored"));
		widget.setText("base64");
		widget.createSaveOperation("base64").run();
		assertEquals("base64", widget.getText());
		widget.refreshes.get(0).run();
		assertEquals("stored", widget.getText());
	}
}
