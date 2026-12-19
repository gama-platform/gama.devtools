/*******************************************************************************************************
 *
 * JfrRecordingHandler.java, in gama.ui.devtools, is part of the source code of the GAMA modeling and simulation
 * platform (v.2025-03).
 *
 * (c) 2007-2026 UMI 209 UMMISCO IRD/SU & Partners (IRIT, MIAT, ESPACE-DEV, CTU)
 *
 * Visit https://github.com/gama-platform/gama for license information and contacts.
 *
 ********************************************************************************************************/
package gama.ui.devtools.handlers;

import org.eclipse.core.commands.AbstractHandler;
import org.eclipse.core.commands.ExecutionEvent;
import org.eclipse.ui.handlers.HandlerUtil;

import gama.ui.devtools.launch.JfrRecordingDialog;

/** Opens the dialog that installs or removes a JFR recording argument in a GAMA launch configuration. */
public final class JfrRecordingHandler extends AbstractHandler {

	@Override
	public Object execute(final ExecutionEvent event) {
		var window = HandlerUtil.getActiveWorkbenchWindow(event);
		if (window == null) { return null; }
		new JfrRecordingDialog(window.getShell()).open();
		return null;
	}
}