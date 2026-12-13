/*******************************************************************************************************
 *
 * UpdatePrompt.java, in gama.ui.devtools, is part of the source code of the GAMA modeling and
 * simulation platform.
 *
 * (c) 2007-2026 UMI 209 UMMISCO IRD/SU & Partners (IRIT, MIAT, ESPACE-DEV, CTU)
 *
 * Visit https://github.com/gama-platform/gama for license information and contacts.
 *
 ********************************************************************************************************/
package gama.ui.devtools.install;

import java.util.concurrent.atomic.AtomicBoolean;

import org.eclipse.core.commands.ExecutionEvent;
import org.eclipse.core.commands.ExecutionException;
import org.eclipse.core.commands.IExecutionListener;
import org.eclipse.core.commands.NotEnabledException;
import org.eclipse.core.commands.NotHandledException;
import org.eclipse.core.commands.common.NotDefinedException;
import org.eclipse.jface.dialogs.MessageDialog;
import org.eclipse.ui.PlatformUI;
import org.eclipse.ui.commands.ICommandService;
import org.eclipse.ui.handlers.HandlerUtil;
import org.eclipse.ui.handlers.IHandlerService;

import gama.ui.devtools.GamaDevToolsActivator;

/** Proposes the available tools update, once per session, when one of the GAMA tools commands is invoked. */
final class UpdatePrompt implements IExecutionListener {

	private static final String PREFIX = "gama.ui.devtools.";
	private static final String UPDATE_COMMAND = "gama.ui.devtools.updateTools";
	private static final AtomicBoolean REGISTERED = new AtomicBoolean();
	private final AtomicBoolean proposed = new AtomicBoolean();

	private UpdatePrompt() {}

	static void register() {
		if (!PlatformUI.isWorkbenchRunning() || !REGISTERED.compareAndSet(false, true)) return;
		var workbench = PlatformUI.getWorkbench();
		var display = workbench.getDisplay();
		if (display.isDisposed()) return;
		display.asyncExec(() -> {
			if (display.isDisposed() || workbench.isClosing()) return;
			var commands = workbench.getService(ICommandService.class);
			if (commands != null) commands.addExecutionListener(new UpdatePrompt());
		});
	}

	@Override
	public void preExecute(String commandId, ExecutionEvent event) {
		if (!commandId.startsWith(PREFIX) || UPDATE_COMMAND.equals(commandId)
				|| !UpdateCheckStartup.isUpdateAvailable() || !proposed.compareAndSet(false, true)) return;
		var workbench = PlatformUI.getWorkbench();
		var shell = HandlerUtil.getActiveShell(event);
		if (shell == null && workbench.getActiveWorkbenchWindow() != null) {
			shell = workbench.getActiveWorkbenchWindow().getShell();
		}
		if (shell == null || shell.isDisposed()) return;
		var versions = UpdateCheckStartup.versions();
		if (!MessageDialog.openQuestion(shell, "Update GAMA tools",
				"A new version of GAMA Developer Tools is available."
						+ (versions.isEmpty() ? "" : "\n\n" + versions)
						+ "\n\nUpdate now? The current command continues either way. The update is also "
						+ "available in GAMA > Update GAMA tools...")) return;
		var handlers = workbench.getService(IHandlerService.class);
		if (handlers == null) return;
		try {
			handlers.executeCommand(UPDATE_COMMAND, null);
		} catch (ExecutionException | NotDefinedException | NotEnabledException
				| NotHandledException e) {
			var plugin = GamaDevToolsActivator.getInstance();
			if (plugin != null) plugin.getLog().error("Cannot start the GAMA tools update", e);
		}
	}

	@Override
	public void notHandled(String commandId, NotHandledException exception) {}

	@Override
	public void postExecuteFailure(String commandId, ExecutionException exception) {}

	@Override
	public void postExecuteSuccess(String commandId, Object returnValue) {}
}
